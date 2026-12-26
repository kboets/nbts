package boets.be.nbts.leagues.domain;

import boets.be.nbts.leagues.domain.models.LeagueDeletedEvent;
import boets.be.nbts.leagues.domain.models.LeagueSavedEvent;
import boets.be.nbts.leagues.web.League;
import boets.be.nbts.leagues.web.LeagueClientService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class LeagueService {

    private final LeagueClientService leagueClientService;
    private final LeagueRepository leagueRepository;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * Retrieves the leagues that are not selected: never persisted, or removed (inactive). A call to the API is made to retrieve the leagues.
     * @param countryCode - country code
     * @return - list of leagues
     */
    @Cacheable(value = "leagues", key = "#countryCode")
    public List<League> getCurrentLeaguesForCountry(String countryCode) {
        List<League> leagues = leagueClientService.getLeaguesByCountry(countryCode);
        List<LeagueEntity> selectedLeagues = leagueRepository.findByCountryCodeAndActive(countryCode, true);
        Set<Integer> selectedLeagueIds = selectedLeagues.stream()
                .map(LeagueEntity::getLeagueId)
                .collect(java.util.stream.Collectors.toSet());
        return leagues.stream()
                .filter(league -> !selectedLeagueIds.contains(league.leagueId()))
                .toList();
    }

    /**
     * Retrieves the active leagues that are already persisted
     * @param countryCode - country code
     * @return - list of leagues
     */
    public List<League> getCurrentSelectedLeaguesForCountry(String countryCode) {
        List<LeagueEntity> selectedLeagues = leagueRepository.findByCountryCodeAndActive(countryCode, true);
        return selectedLeagues.stream()
                .map(this::mapToLeague)
                .toList();
    }

    public List<League> getSelectedLeagues() {
        List<LeagueEntity> leagueEntityList = leagueRepository.findByCurrentAndActive(true, true);
        if (leagueEntityList.isEmpty()) {
            return List.of();
        }
        //check if current season is still active, otherwise set to false
        boolean needRefresh = false;
        for (LeagueEntity leagueEntity : leagueEntityList) {
            if (leagueEntity.getEndSeason().isBefore(LocalDate.now())) {
                leagueEntity.setCurrent(false);
                needRefresh = true;
            }
        }
        if (needRefresh) {
            leagueRepository.saveAll(leagueEntityList);
            leagueEntityList = leagueRepository.findByCurrentAndActive(true, true);
        }

        return leagueEntityList.stream()
                .map(this::mapToLeague)
                .toList();
    }

    @Cacheable(value = "selectedLeagues", key = "'countryCode'")
    public List<String> getSelectedLeaguesCountryCodes() {
        return leagueRepository.findByCurrentAndActive(true, true).stream()
                .map(LeagueEntity::getCountryCode)
                .toList();
    }

    /**
     * Saves the league in the database as an active league.
     * A league that was removed before is activated again, with the data of the given league.
     * Removes the cached leagues for the country code.
     * Will trigger an event.
     * @param league - league to save
     * @return - the saved league
     */
    @Caching(evict = {
            @CacheEvict(value = "leagues", key = "#league.countryCode"),
            @CacheEvict(value = "selectedLeagues", key = "'countryCode'")
    })

    public League save(League league) {
        LeagueEntity leagueEntity = mapToEntity(league);
        leagueEntity.setActive(true);
        leagueRepository.findByLeagueId(league.leagueId())
                .ifPresent(existing -> leagueEntity.setId(existing.getId()));
        LeagueEntity savedLeague = leagueRepository.save(leagueEntity);
        League persistedLeague = mapToLeague(savedLeague);
        log.info("League {} persisted as active, trigger an event", persistedLeague.name());
        LeagueSavedEvent leagueSavedEvent = new LeagueSavedEvent(persistedLeague.countryCode(), persistedLeague.leagueId(), persistedLeague.season());
        eventPublisher.publishEvent(leagueSavedEvent);
        return persistedLeague;
    }

    /**
     * Removes the league from the selected leagues. It stays in the database as an inactive league.
     * Removes the cached leagues for the country code.
     * Will trigger an event.
     * @param league - league to remove
     * @return - true if the league was set inactive, false if there is no such active league
     */
    @Caching(evict = {
            @CacheEvict(value = "leagues", key = "#league.countryCode"),
            @CacheEvict(value = "selectedLeagues", key = "'countryCode'")
    })
    public boolean delete(League league) {
        Optional<LeagueEntity> leagueEntity = leagueRepository.findByLeagueId(league.leagueId())
                .filter(LeagueEntity::isActive);
        if (leagueEntity.isEmpty()) {
            log.warn("No active league with id {} found, cannot remove", league.leagueId());
            return false;
        }
        log.info("League with id {} set inactive, trigger an event", league.leagueId());
        LeagueDeletedEvent leagueDeletedEvent = new LeagueDeletedEvent(league.countryCode(), league.leagueId(), league.season());
        leagueEntity.get().setActive(false);
        leagueRepository.save(leagueEntity.get());
        eventPublisher.publishEvent(leagueDeletedEvent);
        return true;
    }

    protected LeagueEntity mapToEntity(League league) {
        LeagueEntity entity = new LeagueEntity();
        entity.setLeagueId(league.leagueId());
        entity.setName(league.name());
        entity.setLogo(league.logo());
        entity.setCountryCode(league.countryCode());
        entity.setSeason(league.season());
        entity.setStartSeason(league.start());
        entity.setEndSeason(league.end());
        entity.setCurrent(league.current());
        return entity;
    }

    protected League mapToLeague(LeagueEntity leagueEntity) {
        return new League(leagueEntity.getLeagueId(),
                leagueEntity.getName(), leagueEntity.getLogo(),
                leagueEntity.getCountryCode(), leagueEntity.getSeason(),
                leagueEntity.getStartSeason(), leagueEntity.getEndSeason(), leagueEntity.isCurrent());
    }
}

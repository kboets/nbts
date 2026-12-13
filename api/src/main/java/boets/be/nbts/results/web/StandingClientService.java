package boets.be.nbts.results.web;

import boets.be.nbts.common.RapidApiGatekeeper;
import boets.be.nbts.common.RapidApiClient;
import boets.be.nbts.results.domain.models.Standing;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

@Service
@Profile("!test")
public class StandingClientService extends RapidApiClient implements StandingClient{

    public StandingClientService(RestClient.Builder restClientBuilder,
                                 @Value("${nbts.rapidApi.key}") String apiKey, RapidApiGatekeeper gatekeeper) {
        super(restClientBuilder, apiKey, gatekeeper);
    }

    @Override
    public List<Standing> getStandingsByLeagueAndSeason(int leagueId, int season) {
        StandingApiResponse apiResponse = get("/v3/standings", StandingApiResponse.class, Map.of(
                "league", leagueId,
                "season", season
        ));

        return apiResponse.response()
                .stream()
                .flatMap(responseItem -> responseItem.league()
                        .standings()
                        .stream()
                        .flatMap(List::stream)
                        .map(standingEntry -> mapToStanding(responseItem.league(), standingEntry)))
                .toList();
    }

}

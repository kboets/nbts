package boets.be.nbts.results.web;

public interface RoundClient {

    int getRoundByLeagueAndSeason(int leagueId, int season);

    /**
     * The round number of a round name such as "Regular Season - 11".
     */
    static int extractRoundNumber(String round) {
        return Integer.parseInt(round.substring(round.lastIndexOf('-') + 1).trim());
    }
}

package boets.be.nbts.forecasts.review;

/**
 * The outcome of a forecasted match for the forecasted team.
 */
public enum MatchOutcome {
    WIN,
    DRAW,
    LOSS,
    /** The match was cancelled or abandoned: it counts as neither a success nor a fail. */
    NOT_PLAYED
}

package boets.be.nbts.common;

import java.time.LocalDate;

/**
 * The daily number of calls to the football API is used up: the call was not made.
 */
public class ApiQuotaExceededException extends RuntimeException {

    public ApiQuotaExceededException(LocalDate date, int dailyLimit) {
        super("Daily limit of " + dailyLimit + " calls to the football API reached for " + date);
    }
}

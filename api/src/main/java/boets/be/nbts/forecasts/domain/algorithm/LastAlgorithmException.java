package boets.be.nbts.forecasts.domain.algorithm;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * The only algorithm cannot be deleted: nothing would be forecasted anymore.
 */
@ResponseStatus(HttpStatus.CONFLICT)
public class LastAlgorithmException extends RuntimeException {

    public LastAlgorithmException(String name) {
        super("Algorithm " + name + " is the only one and cannot be deleted");
    }
}

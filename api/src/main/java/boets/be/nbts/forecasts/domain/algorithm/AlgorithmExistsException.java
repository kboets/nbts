package boets.be.nbts.forecasts.domain.algorithm;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * There is already an algorithm with the name of a new one.
 */
@ResponseStatus(HttpStatus.CONFLICT)
public class AlgorithmExistsException extends RuntimeException {

    public AlgorithmExistsException(String name) {
        super("There is already an algorithm with the name " + name);
    }
}

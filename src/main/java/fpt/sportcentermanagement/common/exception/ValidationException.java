package fpt.sportcentermanagement.common.exception;

import fpt.sportcentermanagement.common.response.FieldErrorDetail;
import org.springframework.http.HttpStatus;

import java.util.List;

/**
 * Thrown when programmatic validation fails outside controller binding.
 */
public class ValidationException extends BaseException {

    public ValidationException(String message) {
        super(HttpStatus.BAD_REQUEST, message);
    }

    public ValidationException(String message, List<FieldErrorDetail> errors) {
        super(HttpStatus.BAD_REQUEST, message, errors);
    }
}

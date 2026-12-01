package fpt.sportcentermanagement.common.exception;

import fpt.sportcentermanagement.common.response.FieldErrorDetail;
import lombok.Getter;
import org.springframework.http.HttpStatus;

import java.util.List;

/**
 * Base runtime exception carrying HTTP status and optional field error details.
 */
@Getter
public abstract class BaseException extends RuntimeException {

    private final HttpStatus status;
    private final List<FieldErrorDetail> errors;

    protected BaseException(HttpStatus status, String message) {
        this(status, message, null);
    }

    protected BaseException(HttpStatus status, String message, List<FieldErrorDetail> errors) {
        super(message);
        this.status = status;
        this.errors = errors;
    }
}

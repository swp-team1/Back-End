package fpt.sportcentermanagement.common.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown when a domain or business rule is violated.
 */
public class BusinessException extends BaseException {

    public BusinessException(String message) {
        super(HttpStatus.BAD_REQUEST, message);
    }

    public BusinessException(HttpStatus status, String message) {
        super(status, message);
    }
}

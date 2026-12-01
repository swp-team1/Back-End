package fpt.sportcentermanagement.common.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown when a client sends a malformed or invalid request.
 */
public class BadRequestException extends BaseException {

    public BadRequestException(String message) {
        super(HttpStatus.BAD_REQUEST, message);
    }
}

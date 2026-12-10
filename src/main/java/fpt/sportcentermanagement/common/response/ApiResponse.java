package fpt.sportcentermanagement.common.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Getter;

import java.util.List;

/**
 * Standard envelope for all REST API responses.
 *
 * @param <T> payload type
 */
@Getter
public class ApiResponse<T> {

    private final int code;
    private final String message;
    private final T data;

    @JsonInclude(JsonInclude.Include.NON_NULL)
    private final List<FieldErrorDetail> errors;

    private ApiResponse(int code, String message, T data, List<FieldErrorDetail> errors) {
        this.code = code;
        this.message = message;
        this.data = data;
        this.errors = errors;
    }

    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>(200, "Success", data, null);
    }

    public static <T> ApiResponse<T> success(String message, T data) {
        return new ApiResponse<>(200, message, data, null);
    }

    public static <T> ApiResponse<T> created(T data) {
        return new ApiResponse<>(201, "Created", data, null);
    }

    public static <T> ApiResponse<T> created(String message, T data) {
        return new ApiResponse<>(201, message, data, null);
    }

    public static <T> ApiResponse<T> accepted(String message, T data) {
        return new ApiResponse<>(202, message, data, null);
    }

    public static <T> ApiResponse<T> error(int code, String message) {
        return new ApiResponse<>(code, message, null, null);
    }

    public static <T> ApiResponse<T> error(int code, String message, List<FieldErrorDetail> errors) {
        return new ApiResponse<>(code, message, null, errors);
    }

    public static <T> ApiResponse<T> validationError(String message, List<FieldErrorDetail> errors) {
        return new ApiResponse<>(400, message, null, errors);
    }
}

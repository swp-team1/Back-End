package fpt.sportcentermanagement.common.response;

/**
 * Represents a single field-level validation error in API error responses.
 */
public record FieldErrorDetail(String field, String message) {
}

package fpt.sportcentermanagement.common.response;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ApiResponseTest {

    private final ObjectMapper objectMapper = JsonMapper.builder().build();

    @Test
    void successResponseOmitsErrorsFieldAndContainsData() throws Exception {
        ApiResponse<Map<String, String>> response = ApiResponse.success(Map.of("status", "ok"));

        assertThat(response.getCode()).isEqualTo(200);
        assertThat(response.getMessage()).isEqualTo("Success");
        assertThat(response.getData()).containsEntry("status", "ok");
        assertThat(response.getErrors()).isNull();

        JsonNode json = objectMapper.readTree(objectMapper.writeValueAsString(response));
        assertThat(json.get("code").asInt()).isEqualTo(200);
        assertThat(json.get("message").asString()).isEqualTo("Success");
        assertThat(json.get("data").get("status").asString()).isEqualTo("ok");
        assertThat(json.has("errors")).isFalse();
    }

    @Test
    void validationErrorResponseIncludesNullDataAndErrorsArray() throws Exception {
        List<FieldErrorDetail> errors = List.of(new FieldErrorDetail("email", "Email is invalid"));
        ApiResponse<Void> response = ApiResponse.validationError("Validation failed", errors);

        JsonNode json = objectMapper.readTree(objectMapper.writeValueAsString(response));
        assertThat(json.get("code").asInt()).isEqualTo(400);
        assertThat(json.get("message").asString()).isEqualTo("Validation failed");
        assertThat(json.has("data")).isTrue();
        assertThat(json.get("data").isNull()).isTrue();
        assertThat(json.get("errors")).hasSize(1);
        assertThat(json.get("errors").get(0).get("field").asString()).isEqualTo("email");
        assertThat(json.get("errors").get(0).get("message").asString()).isEqualTo("Email is invalid");
    }
}

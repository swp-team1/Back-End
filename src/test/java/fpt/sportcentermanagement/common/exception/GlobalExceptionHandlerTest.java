package fpt.sportcentermanagement.common.exception;

import fpt.sportcentermanagement.config.CorsConfig;
import fpt.sportcentermanagement.security.SecurityConfig;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.core.PropertyReferenceException;
import org.springframework.data.core.TypeInformation;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = GlobalExceptionHandlerTest.TestStubController.class)
@Import({
        GlobalExceptionHandlerTest.TestStubController.class,
        GlobalExceptionHandler.class,
        SecurityConfig.class,
        CorsConfig.class
})
@ActiveProfiles({"dev", "test"})
class GlobalExceptionHandlerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @WithMockUser
    void returns400WithFieldErrorsWhenBeanValidationFails() throws Exception {
        String invalidPayload = """
                {
                  "email": "not-an-email",
                  "name": ""
                }
                """;

        mockMvc.perform(post("/test/foundation/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.data").isEmpty())
                .andExpect(jsonPath("$.errors.length()").value(2));
    }

    @Test
    @WithMockUser
    void returns404WhenResourceNotFoundExceptionIsThrown() throws Exception {
        mockMvc.perform(get("/test/foundation/not-found"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404))
                .andExpect(jsonPath("$.message").value("Sample not found with identifier: 42"));
    }

    @Test
    @WithMockUser
    void returns400WhenBadRequestExceptionIsThrown() throws Exception {
        mockMvc.perform(get("/test/foundation/bad-request"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("Invalid input parameter"));
    }

    @Test
    @WithMockUser
    void returns400WhenMalformedJsonIsSent() throws Exception {
        mockMvc.perform(post("/test/foundation/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("Malformed JSON request"));
    }

    @Test
    @WithMockUser
    void returns500WithoutLeakingInternalExceptionDetails() throws Exception {
        mockMvc.perform(get("/test/foundation/internal-error"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.message").value("Internal server error"));
    }

    @Test
    @WithMockUser
    void returns409WhenDataIntegrityViolationOccurs() throws Exception {
        mockMvc.perform(get("/test/foundation/conflict"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(409))
                .andExpect(jsonPath("$.message").value("Data integrity conflict"));
    }

    @Test
    @WithMockUser
    void returns400WhenSortPropertyIsInvalid() throws Exception {
        mockMvc.perform(get("/test/foundation/invalid-sort"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("Invalid sort property 'nonExistent'"));
    }

    @RestController
    @RequestMapping("/test/foundation")
    static class TestStubController {

        @PostMapping("/validate")
        public String validate(@Valid @RequestBody ValidationPayload payload) {
            return payload.email();
        }

        @GetMapping("/not-found")
        public String notFound() {
            throw new ResourceNotFoundException("Sample", 42);
        }

        @GetMapping("/bad-request")
        public String badRequest() {
            throw new BadRequestException("Invalid input parameter");
        }

        @GetMapping("/internal-error")
        public String internalError() {
            throw new IllegalStateException("Sensitive database connection string leak");
        }

        @GetMapping("/conflict")
        public String conflict() {
            throw new DataIntegrityViolationException("duplicate key value violates unique constraint");
        }

        @GetMapping("/invalid-sort")
        public String invalidSort() {
            throw new PropertyReferenceException(
                    "nonExistent",
                    TypeInformation.of(ValidationPayload.class),
                    java.util.List.of()
            );
        }
    }

    record ValidationPayload(
            @NotBlank(message = "Email is required")
            @Email(message = "Email is invalid")
            String email,
            @NotBlank(message = "Name is required")
            String name
    ) {
    }
}

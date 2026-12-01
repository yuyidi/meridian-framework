package com.meridian.platform.web;

import com.meridian.platform.core.error.StandardErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.web.config.WebCorsConfig;
import com.meridian.platform.web.config.WebCorsProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
    "meridian.web.cors.allowed-origins=http://localhost:5173",
    "meridian.web.cors.allow-credentials=true"
})
@AutoConfigureMockMvc
@Import(WebIntegrationTest.TestApplication.class)
class WebIntegrationTest {
    @Autowired
    private MockMvc mockMvc;

    @Nested
    class ErrorContract {
        @Test
        void businessExceptionUsesExplicitHttpStatusAndUnifiedBody() throws Exception {
            mockMvc.perform(post("/test/errors/forbidden"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("AUTH_1003"))
                .andExpect(jsonPath("$.message").value("No permission"))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.traceId").doesNotExist());
        }

        @Test
        void validationFailureReturnsBadRequest() throws Exception {
            mockMvc.perform(post("/test/errors/validation")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_0002"))
                .andExpect(jsonPath("$.message").value("Request validation failed"));
        }

        @Test
        void invalidDataScopeEnumReturnsUnifiedValidationError() throws Exception {
            mockMvc.perform(post("/test/errors/data-scope")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"dataScope\":\"INVALID\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_0002"))
                .andExpect(jsonPath("$.message").value("Request body is not readable"))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(jsonPath("$.traceId").doesNotExist());
        }

        @Test
        void unreadableJsonReturnsUnifiedValidationError() throws Exception {
            mockMvc.perform(post("/test/errors/validation")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON_0002"))
                .andExpect(jsonPath("$.message").value("Request body is not readable"));
        }

        @Test
        void missingRouteReturnsUnifiedNotFoundResponse() throws Exception {
            mockMvc.perform(post("/test/errors/not-present"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMON_0404"))
                .andExpect(jsonPath("$.message").value("Resource not found"));
        }

        @Test
        void unsupportedMethodReturnsMethodNotAllowed() throws Exception {
            mockMvc.perform(get("/test/errors/forbidden"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("COMMON_0405"))
                .andExpect(jsonPath("$.message").value("Request method not allowed"));
        }

        @Test
        void unsupportedMediaTypeReturns415() throws Exception {
            mockMvc.perform(post("/test/errors/validation")
                    .contentType(MediaType.TEXT_PLAIN)
                    .content("not json"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("COMMON_0415"))
                .andExpect(jsonPath("$.message").value("Unsupported media type"));
        }

        @Test
        void unexpectedErrorReturnsSanitizedSystemResponse() throws Exception {
            mockMvc.perform(post("/test/errors/unexpected"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("COMMON_0001"))
                .andExpect(jsonPath("$.message").value("System error"))
                .andExpect(jsonPath("$.data").doesNotExist())
                .andExpect(content -> assertThat(
                    content.getResponse().getContentAsString()
                ).doesNotContain("java.lang.IllegalStateException"))
                .andExpect(content -> assertThat(
                    content.getResponse().getContentAsString()
                ).doesNotContain("at com.meridian"));
        }
    }

    @Nested
    class CorsContract {
        @Test
        void allowedOriginReceivesCorsHeaders() throws Exception {
            mockMvc.perform(options("/test/errors/forbidden")
                    .header("Origin", "http://localhost:5173")
                    .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
        }

        @Test
        void rejectedOriginDoesNotReceiveCorsApproval() throws Exception {
            mockMvc.perform(options("/test/errors/forbidden")
                    .header("Origin", "https://untrusted.example")
                    .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"))
                .andExpect(header().doesNotExist("Access-Control-Allow-Credentials"));
        }
    }

    @Nested
    class CorsValidation {
        @Test
        void wildcardWithCredentialsIsRejected() {
            WebCorsProperties properties = new WebCorsProperties(
                new String[] {"*"},
                true
            );

            assertThatThrownBy(() -> WebCorsConfig.validate(properties))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("CORS credentials require explicit allowed origins");
        }
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    @Import({
        com.meridian.platform.web.config.WebCorsConfig.class,
        com.meridian.platform.web.exception.GlobalExceptionHandler.class,
        com.meridian.platform.web.exception.MeridianErrorController.class,
        TestErrorController.class
    })
    static class TestApplication {
    }

    @RestController
    static class TestErrorController {
        @PostMapping("/test/errors/forbidden")
        String forbidden() {
            throw new BusinessException(StandardErrorCode.AUTH_FORBIDDEN, "No permission", 403);
        }

        @PostMapping(path = "/test/errors/validation", consumes = MediaType.APPLICATION_JSON_VALUE)
        String validation(@Valid @RequestBody SampleRequest request) {
            return request.name();
        }

        @PostMapping(path = "/test/errors/data-scope", consumes = MediaType.APPLICATION_JSON_VALUE)
        String dataScope(@Valid @RequestBody DataScopeRequest request) {
            return request.dataScope().name();
        }

        @PostMapping("/test/errors/unexpected")
        String unexpected() {
            throw new IllegalStateException("internal stack trace must not be exposed");
        }

        record SampleRequest(@NotBlank String name) {
        }

        record DataScopeRequest(DataScope dataScope) {
        }

        enum DataScope {
            ALL,
            ORG_AND_CHILDREN,
            ORG_ONLY,
            SELF
        }
    }
}

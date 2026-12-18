package com.moneytracker;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.SerializationFeature;

/**
 * Checks the OpenAPI document and, with {@code -Dopenapi.write=true}, saves it to docs/openapi.json for the Android
 * team (for example to generate a client): {@code ./mvnw test -Dtest=OpenApiDocTests -Dopenapi.write=true}.
 */
class OpenApiDocTests extends IntegrationTest {

    @Test
    void documentsTheWholeApi() throws Exception {
        String body = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        JsonNode doc = json.readTree(body);
        JsonNode paths = doc.get("paths");
        for (String p : new String[] {"/api/v1/auth/login", "/api/v1/transactions", "/api/v1/dashboard",
                "/api/v1/reports/{type}", "/api/v1/reports/{type}/export", "/api/v1/me/export", "/api/v1/budgets"}) {
            assertThat(paths.has(p)).as(p).isTrue();
        }
        assertThat(doc.get("components").get("securitySchemes").has("bearer")).isTrue();
        if (Boolean.getBoolean("openapi.write")) {
            Path out = Path.of("docs", "openapi.json");
            Files.createDirectories(out.getParent());
            Files.writeString(out, json.copy().enable(SerializationFeature.INDENT_OUTPUT)
                    .writeValueAsString(doc) + "\n");
        }
    }
}

package com.moneytracker;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;

import com.moneytracker.auth.GoogleIdTokenVerifier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Base for tests that run the whole app against a real Postgres. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
public abstract class IntegrationTest {

    @Autowired
    protected MockMvc mvc;

    @Autowired
    protected JdbcTemplate jdbc;

    @Autowired
    protected JsonMapper json;

    @MockitoBean
    protected JavaMailSender mailSender;

    @MockitoBean
    protected GoogleIdTokenVerifier googleVerifier;

    protected JsonNode postJson(String url, Object body, int expectedStatus) throws Exception {
        String response = mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(body)))
                .andExpect(status().is(expectedStatus))
                .andReturn().getResponse().getContentAsString();
        return response.isBlank() ? null : json.readTree(response);
    }

    /** Signs up a fresh user and returns the auth response. */
    protected JsonNode signup(String email, String password) throws Exception {
        return postJson("/api/v1/auth/signup",
                Map.of("email", email, "password", password, "fullName", "Test User", "deviceName", "test"), 201);
    }

    protected static String bearer(JsonNode auth) {
        return "Bearer " + auth.get("accessToken").asString();
    }
}

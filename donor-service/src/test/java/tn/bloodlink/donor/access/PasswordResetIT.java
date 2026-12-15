package tn.bloodlink.donor.access;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ActiveProfiles("test")
@SpringBootTest(properties = "bloodlink.access.reset-frontend-url=https://pages.example.test/BloodLink/")
@AutoConfigureMockMvc
class PasswordResetIT {
    static final String LOGIN = "/api/v1/access/login";
    static final String FORGOT = "/api/v1/access/password/forgot";
    static final String RESET = "/api/v1/access/password/reset";
    static final String OLD = "FixtureOld123";
    static final String NEXT = "FixtureNew456";
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired CredentialRepository credentials;
    @Autowired TransactionTemplate transaction;
    @MockBean NotificationService notices;
    String email;
    String code;

    @BeforeEach void registerFixture() throws Exception {
        when(notices.canSendEmail()).thenReturn(true);
        email = UUID.randomUUID() + "@example.test";
        var result = postJson("/api/v1/donors", Map.of("email", email, "fullName", "Synthetic Fixture", "bloodType", "A+", "city", "Tunis", "password", OLD))
                .andExpect(status().isCreated()).andReturn();
        code = json.readTree(result.getResponse().getContentAsString()).get("code").asText();
    }

    @Test void request_keeps_current_password_and_token_can_be_redeemed_only_once() throws Exception {
        String before = credentials.findByRoleAndCodeIgnoreCase("DONOR", code).orElseThrow().getPasswordHash();
        String oldToken = login(OLD);
        String token = requestLink();
        assertEquals(before, credentials.findByRoleAndCodeIgnoreCase("DONOR", code).orElseThrow().getPasswordHash());
        login(OLD);
        postJson(FORGOT, Map.of("role", "DONOR", "email", email)).andExpect(status().isAccepted());
        verify(notices, times(1)).passwordReset(eq(email), anyString());
        postJson(RESET, Map.of("token", token, "next", NEXT)).andExpect(status().isNoContent());
        postJson(RESET, Map.of("token", token, "next", OLD)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/access/me").header("Authorization", "Bearer " + oldToken)).andExpect(status().isUnauthorized());
        login(NEXT);
    }

    @Test void expired_token_does_not_change_credentials() throws Exception {
        String token = requestLink();
        transaction.executeWithoutResult(status -> credentials.findLockedByRoleAndCodeIgnoreCase("DONOR", code).orElseThrow()
                .issueReset(PasswordResetService.digest(token), Instant.now().minusSeconds(1), email));
        postJson(RESET, Map.of("token", token, "next", NEXT)).andExpect(status().isBadRequest());
        login(OLD);
    }

    @Test void missing_and_existing_email_receive_the_same_response() throws Exception {
        String response = postJson(FORGOT, Map.of("role", "DONOR", "email", email)).andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        postJson(FORGOT, Map.of("role", "DONOR", "email", "missing@example.test")).andExpect(status().isAccepted())
                .andExpect(content().string(response));
    }

    @Test void login_delays_repeated_failures_but_valid_credentials_still_work() throws Exception {
        for (int i = 0; i < 3; i++) {
            postJson(LOGIN, Map.of("role", "DONOR", "email", email, "password", "wrong-fixture-password"))
                    .andExpect(status().isUnauthorized());
        }
        String mixedCaseEmail = email.toUpperCase(java.util.Locale.ROOT);
        var deferred = postJson(LOGIN, Map.of("role", "DONOR", "email", mixedCaseEmail, "password", "wrong-fixture-password"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.request().asyncStarted()).andReturn();
        postJson(LOGIN, Map.of("role", "DONOR", "email", mixedCaseEmail, "password", OLD))
                .andExpect(status().isOk());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch(deferred))
                .andExpect(status().isUnauthorized());
    }

    private String requestLink() throws Exception {
        postJson(FORGOT, Map.of("role", "DONOR", "email", email)).andExpect(status().isAccepted());
        ArgumentCaptor<String> link = ArgumentCaptor.forClass(String.class);
        verify(notices).passwordReset(eq(email), link.capture());
        String prefix = "https://pages.example.test/BloodLink/#/reinitialiser?token=";
        assertTrue(link.getValue().startsWith(prefix));
        return link.getValue().substring(prefix.length());
    }

    private String login(String password) throws Exception {
        var result = postJson(LOGIN, Map.of("role", "DONOR", "email", email, "password", password))
                .andExpect(status().isOk()).andReturn();
        return json.readTree(result.getResponse().getContentAsString()).get("token").asText();
    }

    private ResultActions postJson(String path, Object body) throws Exception {
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }
}

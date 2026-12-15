package tn.bloodlink.donor.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.MediaType;
import tn.bloodlink.donor.access.AccessToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DonorControllerIT {

    @Autowired
    MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired AccessToken tokens;

    private final String base = "/api/v1/donors";
    private String admin() { return "Bearer " + tokens.issue("ADMIN", "ADMIN", "Test admin", ""); }


    private static String donorJson(String email, String bloodType, LocalDate lastDonation) {
        String last = lastDonation == null ? "null" : "\"" + lastDonation + "\"";
        return """
                {"fullName":"Awa Diallo","email":"%s","phone":"22912345678","bloodType":"%s","lastDonation":%s,"password":"TestPassword123","city":"Tunis"}
                """.formatted(email, bloodType, last);
    }

    private static String uniqueEmail() {
        return UUID.randomUUID() + "@example.test";
    }

    /** Crée un donneur et renvoie son id. */
    private record SignedDonor(long id, String code, String authorization) { }
    private SignedDonor createDonor(String email, LocalDate lastDonation) throws Exception {
        MvcResult r = mvc.perform(post("/api/v1/donors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(donorJson(email, "O+", lastDonation)))
                .andExpect(status().isCreated())
                .andReturn();
        var registered = json.readTree(r.getResponse().getContentAsString());
        MvcResult login = mvc.perform(post("/api/v1/access/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","role":"DONOR","password":"TestPassword123"}
                                """.formatted(email)))
                .andExpect(status().isOk()).andReturn();
        String token = json.readTree(login.getResponse().getContentAsString()).get("token").asText();
        return new SignedDonor(registered.get("id").asLong(), registered.get("code").asText(), "Bearer " + token);
    }

    @Test
    void creating_a_donor_returns_201_with_location() throws Exception {
        String email = uniqueEmail();
        mvc.perform(post("/api/v1/donors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(donorJson(email, "A-", null)))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/v1/donors/")))
                .andExpect(jsonPath("$.email").doesNotExist())
                .andExpect(jsonPath("$.code").isString());
    }

    @Test
    void invalid_blood_type_returns_400_with_details() throws Exception {
        mvc.perform(post("/api/v1/donors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(donorJson(uniqueEmail(), "Z+", null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details", not(empty())));
    }

    @Test
    void malformed_json_returns_400() throws Exception {
        mvc.perform(post("/api/v1/donors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Malformed JSON request"));
    }

    @Test
    void unknown_donor_returns_404() throws Exception {
        mvc.perform(get(base + "/9999").header("Authorization", admin()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void unknown_route_returns_404_not_500() throws Exception {
        mvc.perform(get("/api/v1/unknown")).andExpect(status().isNotFound());
    }

    @Test
    void wrong_http_method_returns_405() throws Exception {
        mvc.perform(patch(base + "/1").header("Authorization", admin())).andExpect(status().isMethodNotAllowed());
    }

    @Test
    void same_email_twice_returns_409() throws Exception {
        String email = uniqueEmail();
        createDonor(email, null);
        mvc.perform(post("/api/v1/donors")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(donorJson(email, "O+", null)))
                .andExpect(status().isConflict());
    }

    @Test
    void owner_can_update_the_record_without_changing_the_login_address() throws Exception {
        String email = uniqueEmail();
        SignedDonor owner = createDonor(email, null);
        mvc.perform(put(base + "/" + owner.id()).header("Authorization", owner.authorization())
                        .contentType(MediaType.APPLICATION_JSON).content(donorJson(email, "B+", null)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.bloodType").value("B+"));
    }

    @Test
    void account_email_change_requires_current_password() throws Exception {
        SignedDonor owner = createDonor(uniqueEmail(), null);
        String replacement = uniqueEmail();
        String path = "/api/v1/access/me";
        String input = """
                {"name":"Test Donor","email":"%s","city":"Tunis"}
                """.formatted(replacement).strip();
        mvc.perform(put(path).header("Authorization", owner.authorization()).contentType(MediaType.APPLICATION_JSON).content(input))
                .andExpect(status().isUnauthorized());
        mvc.perform(put(path).header("Authorization", owner.authorization()).contentType(MediaType.APPLICATION_JSON)
                        .content(input.substring(0, input.length() - 1) + ",\"currentPassword\":\"TestPassword123\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.email").value(replacement));
    }

    @Test
    void admin_only_list_and_delete() throws Exception {
        SignedDonor owner = createDonor(uniqueEmail(), null);
        mvc.perform(get(base).header("Authorization", owner.authorization())).andExpect(status().isForbidden());
        mvc.perform(get(base).header("Authorization", admin()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content", not(empty())));
        mvc.perform(delete(base + "/" + owner.id()).header("Authorization", owner.authorization())).andExpect(status().isForbidden());
        mvc.perform(delete(base + "/" + owner.id()).header("Authorization", admin())).andExpect(status().isNoContent());
        mvc.perform(get(base + "/" + owner.id()).header("Authorization", admin())).andExpect(status().isNotFound());
    }

    @Test
    void donor_records_and_appointments_require_an_authenticated_owner() throws Exception {
        SignedDonor owner = createDonor(uniqueEmail(), null);
        SignedDonor other = createDonor(uniqueEmail(), null);
        String path = base + "/" + owner.id();
        mvc.perform(get(base)).andExpect(status().isUnauthorized());
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get(path + "/appointments")).andExpect(status().isUnauthorized());
        mvc.perform(get(path).header("Authorization", other.authorization())).andExpect(status().isForbidden());
        mvc.perform(get(path + "/appointments").header("Authorization", other.authorization())).andExpect(status().isForbidden());
        mvc.perform(head(path).header("Authorization", owner.authorization())).andExpect(status().isOk());
        mvc.perform(get(path).header("Authorization", owner.authorization())).andExpect(status().isOk());
        mvc.perform(post("/api/v1/access/donor-profiles").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isNotFound());
    }

    // ---- Scénario 5 : rendez-vous et règle R3

    @Test
    void appointment_too_close_to_last_donation_returns_422() throws Exception {
        SignedDonor owner = createDonor(uniqueEmail(), LocalDate.now().minusDays(10));
        mvc.perform(post(base + "/" + owner.id() + "/appointments").header("Authorization", owner.authorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"bankName":"CNTS Niamey","scheduledAt":"%s"}
                                """.formatted(LocalDateTime.now().plusDays(5).withNano(0))))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void appointment_after_56_days_returns_201_then_list_returns_200() throws Exception {
        SignedDonor owner = createDonor(uniqueEmail(), LocalDate.now().minusDays(10));
        mvc.perform(post(base + "/" + owner.id() + "/appointments").header("Authorization", owner.authorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"bankName":"CNTS Niamey","scheduledAt":"%s"}
                                """.formatted(LocalDateTime.now().plusDays(60).withNano(0))))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("BOOKED"));

        mvc.perform(get(base + "/" + owner.id() + "/appointments").header("Authorization", owner.authorization()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void appointments_without_a_matching_profile_return_403() throws Exception {
        SignedDonor owner = createDonor(uniqueEmail(), null);
        mvc.perform(get(base + "/9999/appointments").header("Authorization", owner.authorization())).andExpect(status().isForbidden());
    }

    @Test
    void appointment_in_the_past_returns_400() throws Exception {
        SignedDonor owner = createDonor(uniqueEmail(), null);
        mvc.perform(post(base + "/" + owner.id() + "/appointments").header("Authorization", owner.authorization())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"bankName":"CNTS Niamey","scheduledAt":"2020-01-01T10:00:00"}
                                """))
                .andExpect(status().isBadRequest());
    }
}
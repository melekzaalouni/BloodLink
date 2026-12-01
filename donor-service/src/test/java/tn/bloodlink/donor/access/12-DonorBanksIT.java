package tn.bloodlink.donor.access;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Donor space v7: banks with their needs (stock per bank, urgent = under threshold),
 * appointment cancel/reschedule, and the stock cap (a bank with 50+ units of the donor's
 * type refuses new bookings for that type; other banks stay available).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DonorBanksIT {
    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) throws Exception {
        Path f = Files.createTempFile("places-db", ".csv");
        Files.writeString(f, String.join("\n", "kind;code;name;city;email;initialPassword",
                "HOSPITAL;HD-1;Hopital DB Sousse;Sousse;h@db.tn;Passe12345",
                "BANK;BD-1;Banque DB Sousse;Sousse;b1@db.tn;Passe12345",
                "BANK;BD-2;Banque DB Tunis;Tunis;b2@db.tn;Passe12345"));
        r.add("bloodlink.access.places-file", () -> f.toString());
    }

    @Autowired MockMvc mvc;
    final ObjectMapper om = new ObjectMapper();

    String P(String method, String url, String tok, String body, int st) throws Exception {
        var rb = "PUT".equals(method) ? put(url) : post(url);
        rb = rb.contentType(MediaType.APPLICATION_JSON).content(body);
        if (tok != null) rb.header("Authorization", "Bearer " + tok);
        return mvc.perform(rb).andExpect(status().is(st)).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    }

    /** Returns donorId|email|token for a new donor. */
    String donor(String bloodType, String lastDonation) throws Exception {
        String email = UUID.randomUUID() + "@db.tn";
        String created = P("POST", "/api/v1/donors", null,
                "{\"fullName\":\"Donneur V7\",\"email\":\"" + email + "\",\"bloodType\":\"" + bloodType + "\""
                        + (lastDonation != null ? ",\"lastDonation\":\"" + lastDonation + "\"" : "") + "}", 201);
        long id = om.readTree(created).get("id").asLong();
        P("POST", "/api/v1/access/donor-profiles", null, "{\"donorId\":" + id + ",\"city\":\"Sousse\",\"password\":\"Motdepasse1\"}", 201);
        String login = P("POST", "/api/v1/access/login", null,
                "{\"role\":\"DONOR\",\"email\":\"" + email + "\",\"password\":\"Motdepasse1\"}", 200);
        return id + "|" + email + "|" + om.readTree(login).get("token").asText();
    }

    String login(String role, String email) throws Exception {
        String r = P("POST", "/api/v1/access/login", null, "{\"role\":\"" + role + "\",\"email\":\"" + email + "\",\"password\":\"Passe12345\"}", 200);
        return om.readTree(r).get("token").asText();
    }

    @Test
    void donor_sees_banks_with_needs() throws Exception {
        String[] d = donor("O+", null).split("\\|");
        String tok = d[2];

        // no token -> 401 ; a hospital -> 403 ; a donor -> 200 with both banks, 8 rows each
        mvc.perform(get("/api/v1/donor-banks")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/donor-banks").header("Authorization", "Bearer " + login("HOSPITAL", "h@db.tn")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/donor-banks").header("Authorization", "Bearer " + tok))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].stock", hasSize(8)))
                .andExpect(jsonPath("$[?(@.code=='BD-1')].city", hasItem("Sousse")))
                // O- starts at 4 units under the threshold of 10 : urgent ; A+ at 30 : not urgent
                .andExpect(jsonPath("$[?(@.code=='BD-1')].stock[?(@.bloodType=='O-')].urgent", hasItem(true)))
                .andExpect(jsonPath("$[?(@.code=='BD-1')].stock[?(@.bloodType=='A+')].urgent", hasItem(false)));
    }

    @Test
    void book_then_cancel_frees_the_slot() throws Exception {
        String[] d = donor("B+", null).split("\\|");
        long donorId = Long.parseLong(d[0]);
        String body = "{\"bankName\":\"Banque DB Sousse\",\"scheduledAt\":\"2031-03-10T09:00:00\"}";
        String created = P("POST", "/api/v1/donors/" + donorId + "/appointments", null, body, 201);
        long appt = om.readTree(created).get("id").asLong();

        // the same slot is taken, until the donor cancels
        P("POST", "/api/v1/donors/" + donorId + "/appointments", null, body, 409);
        P("POST", "/api/v1/donors/" + donorId + "/appointments/" + appt + "/cancel", null, "{}", 200);
        P("POST", "/api/v1/donors/" + donorId + "/appointments", null, body, 201);

        // cancelling an unknown or foreign appointment -> 404
        P("POST", "/api/v1/donors/" + donorId + "/appointments/999999/cancel", null, "{}", 404);
    }

    @Test
    void reschedule_moves_the_appointment() throws Exception {
        String[] d = donor("A-", null).split("\\|");
        long donorId = Long.parseLong(d[0]);
        String created = P("POST", "/api/v1/donors/" + donorId + "/appointments", null,
                "{\"bankName\":\"Banque DB Sousse\",\"scheduledAt\":\"2031-04-12T10:00:00\"}", 201);
        long appt = om.readTree(created).get("id").asLong();

        // move to another bank and another time
        String moved = P("PUT", "/api/v1/donors/" + donorId + "/appointments/" + appt, null,
                "{\"bankName\":\"Banque DB Tunis\",\"scheduledAt\":\"2031-04-13T15:30:00\"}", 200);
        JsonNode m = om.readTree(moved);
        org.junit.jupiter.api.Assertions.assertEquals("Banque DB Tunis", m.get("bankName").asText());
        org.junit.jupiter.api.Assertions.assertTrue(m.get("scheduledAt").asText().startsWith("2031-04-13T15:30"));

        // keeping the same slot for oneself is allowed (no false conflict)
        P("PUT", "/api/v1/donors/" + donorId + "/appointments/" + appt, null,
                "{\"bankName\":\"Banque DB Tunis\",\"scheduledAt\":\"2031-04-13T15:30:00\"}", 200);

        // but a cancelled appointment cannot be moved
        P("POST", "/api/v1/donors/" + donorId + "/appointments/" + appt + "/cancel", null, "{}", 200);
        P("PUT", "/api/v1/donors/" + donorId + "/appointments/" + appt, null,
                "{\"bankName\":\"Banque DB Tunis\",\"scheduledAt\":\"2031-04-14T09:00:00\"}", 422);
    }

    @Test
    void stock_cap_blocks_a_full_bank_only() throws Exception {
        // the bank raises its A+ stock to 55 (>= cap of 50)
        String bank = login("BANK", "b1@db.tn");
        P("POST", "/api/v1/bank-stock/A+", bank, "{\"delta\":25}", 200);

        // an A+ donor cannot book at that bank (422), but still can at the other one (201)
        String[] d = donor("A+", null).split("\\|");
        long donorId = Long.parseLong(d[0]);
        P("POST", "/api/v1/donors/" + donorId + "/appointments", null,
                "{\"bankName\":\"Banque DB Sousse\",\"scheduledAt\":\"2031-05-10T09:00:00\"}", 422);
        P("POST", "/api/v1/donors/" + donorId + "/appointments", null,
                "{\"bankName\":\"Banque DB Tunis\",\"scheduledAt\":\"2031-05-10T09:00:00\"}", 201);

        // a B+ donor (another type) is not affected by the A+ cap
        String[] d2 = donor("B+", null).split("\\|");
        P("POST", "/api/v1/donors/" + d2[0] + "/appointments", null,
                "{\"bankName\":\"Banque DB Sousse\",\"scheduledAt\":\"2031-05-11T09:00:00\"}", 201);
    }
}

package tn.bloodlink.donor.access;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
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

import com.fasterxml.jackson.databind.ObjectMapper;

import tn.bloodlink.donor.domain.Appointment;

/** Bank manager lists its appointments and validates them (present: +1 stock and 56-day rule; absent: nothing changes). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BankAppointmentsIT {
    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) throws Exception {
        Path f = Files.createTempFile("places-ba", ".csv");
        Files.writeString(f, String.join("\n", "kind;code;name;city;email;initialPassword",
                "BANK;BA-1;Banque BA Sousse;Sousse;b1@ba.tn;Passe12345",
                "BANK;BA-2;Banque BA Tunis;Tunis;b2@ba.tn;Passe12345",
                "HOSPITAL;HA-1;Hopital BA;Sousse;h@ba.tn;Passe12345"));
        r.add("bloodlink.access.places-file", () -> f.toString());
    }

    @Autowired MockMvc mvc;
    @Autowired BankAppointmentRepository appts;
    final ObjectMapper om = new ObjectMapper();

    String call(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder rb, String tok, String body, int st) throws Exception {
        if (body != null) rb = rb.contentType(MediaType.APPLICATION_JSON).content(body);
        if (tok != null) rb = rb.header("Authorization", "Bearer " + tok);
        return mvc.perform(rb).andExpect(status().is(st)).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    }

    record DonorAccount(long id, String token) { }

    DonorAccount donor(String name, String bt) throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        String c = call(post("/api/v1/donors"), null, om.writeValueAsString(java.util.Map.of("fullName", name, "email", email,
                "bloodType", bt, "city", "Sousse", "password", "Passe12345")), 201);
        String login = call(post("/api/v1/access/login"), null, om.writeValueAsString(java.util.Map.of("role", "DONOR",
                "email", email, "password", "Passe12345")), 200);
        return new DonorAccount(om.readTree(c).get("id").asLong(), om.readTree(login).get("token").asText());
    }

    String login(String email) throws Exception {
        String r = call(post("/api/v1/access/login"), null, "{\"role\":\"BANK\",\"email\":\"" + email + "\",\"password\":\"Passe12345\"}", 200);
        return om.readTree(r).get("token").asText();
    }

    int units(String tok, String bt) throws Exception {
        for (var n : om.readTree(call(get("/api/v1/bank-stock"), tok, null, 200))) if (bt.equals(n.get("bloodType").asText())) return n.get("units").asInt();
        throw new IllegalStateException();
    }

    @Test
    void validate_reject_only_on_the_day_of_the_reservation() throws Exception {
        String tb = login("b1@ba.tn"), tb2 = login("b2@ba.tn");
        DonorAccount d1 = donor("Amine Ben Salah", "A+"), d2 = donor("Sarra Trabelsi", "O+"), d3 = donor("Yassine Jlassi", "B+"), d4 = donor("Hela Mejri", "AB+");
        java.time.LocalDate today = java.time.LocalDate.now(java.time.ZoneId.of("Africa/Tunis"));
        long a1 = appts.save(new Appointment(d1.id(), "Banque BA Sousse", today.atTime(9, 0))).getId();
        long a2 = appts.save(new Appointment(d2.id(), "Banque BA Sousse", today.atTime(10, 0))).getId();
        long a3 = appts.save(new Appointment(d3.id(), "Banque BA Sousse", today.plusDays(3).atTime(9, 0))).getId();
        long a4 = appts.save(new Appointment(d4.id(), "Banque BA Sousse", today.minusDays(1).atTime(9, 0))).getId();

        // access: no token 401, hospital 403
        mvc.perform(get("/api/v1/bank-appointments")).andExpect(status().isUnauthorized());
        String th = om.readTree(call(post("/api/v1/access/login"), null,
                "{\"role\":\"HOSPITAL\",\"email\":\"h@ba.tn\",\"password\":\"Passe12345\"}", 200)).get("token").asText();
        mvc.perform(get("/api/v1/bank-appointments").header("Authorization", "Bearer " + th)).andExpect(status().isForbidden());

        // list: own bank only; only today's appointments can be clicked
        String list = call(get("/api/v1/bank-appointments"), tb, null, 200);
        var rows = om.readTree(list);
        assertEquals(4, rows.size());
        assertEquals(0, om.readTree(call(get("/api/v1/bank-appointments"), tb2, null, 200)).size());
        for (var r : rows) {
            long id = r.get("id").asLong();
            assertEquals(id == a1 || id == a2, r.get("canValidate").asBoolean());
            assertEquals(id == a3 ? "UPCOMING" : id == a4 ? "MISSED" : "TO_VALIDATE", r.get("state").asText());
        }

        // not today: before (422), after (422); other bank 404
        call(post("/api/v1/bank-appointments/" + a3 + "/validate"), tb, "{\"present\":true}", 422);
        call(post("/api/v1/bank-appointments/" + a4 + "/validate"), tb, "{\"present\":true}", 422);
        call(post("/api/v1/bank-appointments/" + a4 + "/validate"), tb, "{\"present\":false}", 422);
        call(post("/api/v1/bank-appointments/" + a1 + "/validate"), tb2, "{\"present\":true}", 404);
        call(post("/api/v1/bank-appointments/" + a1 + "/validate"), tb, "{}", 400);

        // Valider: +1 A+, lastDonation set, second click 409, the 56-day rule now blocks a new appointment
        int before = units(tb, "A+");
        call(post("/api/v1/bank-appointments/" + a1 + "/validate"), tb, "{\"present\":true}", 200);
        assertEquals(before + 1, units(tb, "A+"));
        call(post("/api/v1/bank-appointments/" + a1 + "/validate"), tb, "{\"present\":true}", 409);
        assertEquals(before + 1, units(tb, "A+"));
        String later = today.plusDays(5).atTime(10, 0).toString();
        call(post("/api/v1/donors/" + d1.id() + "/appointments"), d1.token(), "{\"bankName\":\"Banque BA Sousse\",\"scheduledAt\":\"" + later + "\"}", 422);

        // Rejeter: stock unchanged, the donor can book again
        int o = units(tb, "O+");
        call(post("/api/v1/bank-appointments/" + a2 + "/validate"), tb, "{\"present\":false}", 200);
        assertEquals(o, units(tb, "O+"));
        call(post("/api/v1/donors/" + d2.id() + "/appointments"), d2.token(), "{\"bankName\":\"Banque BA Sousse\",\"scheduledAt\":\"" + later + "\"}", 201);

        String after = call(get("/api/v1/bank-appointments"), tb, null, 200);
        assertTrue(after.contains("PRESENT") && after.contains("ABSENT"));
    }
}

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

    long donor(String name, String bt) throws Exception {
        String email = UUID.randomUUID() + "@ba.tn";
        String c = call(post("/api/v1/donors"), null, "{\"fullName\":\"" + name + "\",\"email\":\"" + email + "\",\"bloodType\":\"" + bt + "\"}", 201);
        return om.readTree(c).get("id").asLong();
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
    void validate_present_absent_and_rules() throws Exception {
        String tb = login("b1@ba.tn"), tb2 = login("b2@ba.tn");
        long d1 = donor("Amine Ben Salah", "A+"), d2 = donor("Sarra Trabelsi", "O+"), d3 = donor("Yassine Jlassi", "B+");
        LocalDateTime past = LocalDateTime.now().minusDays(2).withHour(9).withMinute(0).withSecond(0).withNano(0);
        long a1 = appts.save(new Appointment(d1, "Banque BA Sousse", past)).getId();
        long a2 = appts.save(new Appointment(d2, "Banque BA Sousse", past.plusMinutes(30))).getId();
        long a3 = appts.save(new Appointment(d3, "Banque BA Sousse", LocalDateTime.now().plusDays(3))).getId();

        // access: no token 401, donor/hospital 403
        mvc.perform(get("/api/v1/bank-appointments")).andExpect(status().isUnauthorized());
        String th = om.readTree(call(post("/api/v1/access/login"), null,
                "{\"role\":\"HOSPITAL\",\"email\":\"h@ba.tn\",\"password\":\"Passe12345\"}", 200)).get("token").asText();
        mvc.perform(get("/api/v1/bank-appointments").header("Authorization", "Bearer " + th)).andExpect(status().isForbidden());

        // list: own bank only, states
        String list = call(get("/api/v1/bank-appointments"), tb, null, 200);
        assertEquals(3, om.readTree(list).size());
        assertEquals(0, om.readTree(call(get("/api/v1/bank-appointments"), tb2, null, 200)).size());
        assertTrue(list.contains("TO_VALIDATE") && list.contains("UPCOMING"));

        // not yet: future appointment 422 ; other bank 404 ; wrong name 422
        call(post("/api/v1/bank-appointments/" + a3 + "/validate"), tb, "{\"donorName\":\"Yassine Jlassi\",\"present\":true}", 422);
        call(post("/api/v1/bank-appointments/" + a1 + "/validate"), tb2, "{\"donorName\":\"Amine Ben Salah\",\"present\":true}", 404);
        call(post("/api/v1/bank-appointments/" + a1 + "/validate"), tb, "{\"donorName\":\"Autre Nom\",\"present\":true}", 422);

        // present (name typed in other case): +1 A+, lastDonation set, 2nd validation 409
        int before = units(tb, "A+");
        call(post("/api/v1/bank-appointments/" + a1 + "/validate"), tb, "{\"donorName\":\"  amine ben SALAH \",\"present\":true}", 200);
        assertEquals(before + 1, units(tb, "A+"));
        call(post("/api/v1/bank-appointments/" + a1 + "/validate"), tb, "{\"donorName\":\"Amine Ben Salah\",\"present\":true}", 409);
        assertEquals(before + 1, units(tb, "A+"));

        // the 56-day rule now blocks a new appointment for this donor
        call(post("/api/v1/donors/" + d1 + "/appointments"), null,
                "{\"bankName\":\"Banque BA Sousse\",\"scheduledAt\":\"" + LocalDateTime.now().plusDays(5).withNano(0).withSecond(0).withMinute(0).withHour(10) + "\"}", 422);

        // absent: stock unchanged, donor can rebook
        int o = units(tb, "O+");
        call(post("/api/v1/bank-appointments/" + a2 + "/validate"), tb, "{\"donorName\":\"Sarra Trabelsi\",\"present\":false}", 200);
        assertEquals(o, units(tb, "O+"));
        call(post("/api/v1/donors/" + d2 + "/appointments"), null,
                "{\"bankName\":\"Banque BA Sousse\",\"scheduledAt\":\"" + LocalDateTime.now().plusDays(5).withNano(0).withSecond(0).withMinute(0).withHour(10) + "\"}", 201);

        String after = call(get("/api/v1/bank-appointments"), tb, null, 200);
        assertTrue(after.contains("PRESENT") && after.contains("ABSENT"));
    }
}

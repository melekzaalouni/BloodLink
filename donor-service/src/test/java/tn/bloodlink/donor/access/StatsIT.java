package tn.bloodlink.donor.access;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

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

/** Admin statistics: only the administrator, and the numbers are the real counts. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StatsIT {
    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) { r.add("bloodlink.access.admin-password", () -> "admin-test-2026"); }
    @Autowired MockMvc mvc;
    @Autowired tn.bloodlink.donor.repository.BloodRequestRepository brRepo;
    @Autowired AppointmentLookupRepository apRepo;
    final ObjectMapper om = new ObjectMapper();

    String P(String url, String tok, String body, int st) throws Exception {
        var rb = post(url).contentType(MediaType.APPLICATION_JSON).content(body);
        if (tok != null) rb.header("Authorization", "Bearer " + tok);
        return mvc.perform(rb).andExpect(status().is(st)).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    }
    JsonNode G(String url, String tok, int st) throws Exception {
        var rb = get(url); if (tok != null) rb.header("Authorization", "Bearer " + tok);
        return om.readTree(mvc.perform(rb).andExpect(status().is(st)).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8).replaceAll("^$", "{}"));
    }

    @Test void statsAreAdminOnlyAndCounted() throws Exception {
        G("/api/v1/admin/stats", null, 401);
        // a donor and a hospital manager are refused
        long id = om.readTree(P("/api/v1/donors", null, "{\"fullName\":\"Stat Donor\",\"email\":\"stat@t.tn\",\"bloodType\":\"O+\"}", 201)).get("id").asLong();
        P("/api/v1/access/donor-profiles", null, "{\"donorId\":" + id + ",\"city\":\"Sousse\",\"password\":\"Passe12345\"}", 201);
        String dtok = om.readTree(P("/api/v1/access/login", null, "{\"role\":\"DONOR\",\"code\":\"D-" + (1000 + id) + "\",\"email\":\"stat@t.tn\",\"password\":\"Passe12345\"}", 200)).get("token").asText();
        G("/api/v1/admin/stats", dtok, 403);
        String admin = om.readTree(P("/api/v1/access/admin/login", null, "{\"password\":\"admin-test-2026\"}", 200)).get("token").asText();
        long rid = om.readTree(P("/api/v1/access/requests", null, "{\"kind\":\"HOSPITAL\",\"institutionName\":\"Hopital Stats Test\",\"city\":\"Sousse\",\"contactName\":\"Dr Stats\",\"email\":\"s@hop.tn\",\"proofNumber\":\"RNE-5\",\"password\":\"MotDePasse2026\"}", 201)).get("id").asLong();
        P("/api/v1/admin/requests/" + rid + "/approve", admin, "", 200);
        String mgr = om.readTree(P("/api/v1/access/login", null, "{\"role\":\"HOSPITAL\",\"code\":\"\",\"email\":\"s@hop.tn\",\"password\":\"MotDePasse2026\"}", 200)).get("token").asText();
        G("/api/v1/admin/stats", mgr, 403);
        brRepo.save(new tn.bloodlink.donor.domain.BloodRequest("Hopital Stats Test", "A+", 3, "PENDING"));
        brRepo.save(new tn.bloodlink.donor.domain.BloodRequest("Hopital Inconnu", "B+", 2, "PENDING"));
        apRepo.save(new tn.bloodlink.donor.domain.Appointment(id, "Banque Inconnue", java.time.LocalDateTime.now().plusDays(2)));
        JsonNode s = G("/api/v1/admin/stats", admin, 200);
        assertEquals(1, s.at("/totals/hospitals").asInt());
        assertTrue(s.at("/totals/donors").asInt() >= 1);
        assertEquals(2, s.at("/totals/bloodRequests").asInt());
        assertEquals(5, s.at("/totals/unitsRequested").asInt());
        assertEquals(1, s.at("/unmatched/bloodRequests").asInt());
        JsonNode h = s.get("hospitals").get(0);
        assertEquals("Hopital Stats Test", h.get("name").asText()); assertEquals(1, h.get("bloodRequests").asInt()); assertEquals(3, h.get("unitsRequested").asInt());
        JsonNode sousse = null; for (JsonNode r : s.get("regions")) if (r.get("city").asText().equals("Sousse")) sousse = r;
        assertNotNull(sousse); assertEquals(1, sousse.get("hospitals").asInt()); assertEquals(3, sousse.get("unitsRequested").asInt());
        assertEquals(1, s.at("/unmatched/appointments").asInt());
        assertEquals(1, s.at("/totals/appointmentsBooked").asInt());
        assertEquals(6, s.at("/people/newDonorsByMonth").size());
        assertFalse(s.toString().contains("stat@t.tn")); assertFalse(s.toString().contains("Stat Donor")); // aggregates only
        assertEquals("stock", s.get("notAvailable").get(0).asText());
    }
}

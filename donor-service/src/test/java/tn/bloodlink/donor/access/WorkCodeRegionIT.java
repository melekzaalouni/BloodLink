package tn.bloodlink.donor.access;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.nio.file.Files;
import java.nio.file.Path;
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

/** Work code needed to sign up as doctor / manager, and region lists of hospitals and banks. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class WorkCodeRegionIT {
    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) throws Exception {
        Path f = Files.createTempFile("places-wc", ".csv");
        Files.writeString(f, String.join("\n", "kind;code;name;city;email;initialPassword",
                "HOSPITAL;HW-1;Hopital A Sousse;Sousse;a@wc.tn;Passe12345",
                "HOSPITAL;HW-2;Hopital B Sousse;Sousse;b@wc.tn;Passe12345",
                "HOSPITAL;HW-3;Hopital C Tunis;Tunis;c@wc.tn;Passe12345",
                "BANK;BW-1;Banque A Sousse;Sousse;ba@wc.tn;Passe12345",
                "BANK;BW-2;Banque B Tunis;Tunis;bb@wc.tn;Passe12345"));
        r.add("bloodlink.access.places-file", () -> f.toString());
    }

    @Autowired MockMvc mvc;
    @Autowired PlaceRepository placeRepo;
    final ObjectMapper om = new ObjectMapper();

    String P(String url, String tok, String body, int st) throws Exception {
        var rb = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(url).contentType(MediaType.APPLICATION_JSON).content(body);
        if (tok != null) rb.header("Authorization", "Bearer " + tok);
        return mvc.perform(rb).andExpect(status().is(st)).andReturn().getResponse().getContentAsString();
    }
    String login(String role, String email) throws Exception {
        return om.readTree(P("/api/v1/access/login", null, "{\"role\":\"" + role + "\",\"email\":\"" + email + "\",\"password\":\"Passe12345\"}", 200)).get("token").asText();
    }
    String wc(String code) { return placeRepo.findAll().stream().filter(p -> p.getCode().equals(code)).findFirst().orElseThrow().getWorkCode(); }
    String su(String kind, String place, String email, String workCode) {
        return "{\"kind\":\"" + kind + "\",\"placeCode\":\"" + place + "\",\"name\":\"Dr Test Code\",\"email\":\"" + email + "\",\"password\":\"MotDePasse2026\"" + (workCode == null ? "" : ",\"workCode\":\"" + workCode + "\"") + "}";
    }

    @Test void workCodeRules() throws Exception {
        // every institution has a code
        String c1 = wc("HW-1"), c2 = wc("HW-2");
        assertNotNull(c1); assertTrue(c1.matches("[A-Z0-9]{8}")); assertNotEquals(c1, c2);
        // missing, wrong, other institution's code: refused (403), no account created
        P("/api/v1/access/staff-signup", null, su("HOSPITAL", "HW-1", "d1@wc.tn", null), 400); // not 8 characters: refused before any check
        P("/api/v1/access/staff-signup", null, su("HOSPITAL", "HW-1", "d1@wc.tn", "WRONG123"), 403);
        P("/api/v1/access/staff-signup", null, su("HOSPITAL", "HW-1", "d1@wc.tn", "W-" + c1), 400); // 10 characters: wrong length
        P("/api/v1/access/staff-signup", null, su("HOSPITAL", "HW-1", "d1@wc.tn", c2), 403);
        P("/api/v1/access/staff-signup", null, su("BANK", "HW-1", "d1@wc.tn", c1), 400); // hospital code does not exist as a bank
        // right code (case and spaces ignored) works, and the e-mail was not used by the failed tries
        P("/api/v1/access/staff-signup", null, su("HOSPITAL", "HW-1", "d1@wc.tn", " " + c1.toLowerCase() + " "), 201);
        // only the institution account sees its code
        String h1 = login("HOSPITAL", "a@wc.tn");
        mvc.perform(get("/api/v1/access/me").header("Authorization", "Bearer " + h1)).andExpect(status().isOk()).andExpect(jsonPath("$.workCode").value(c1));
        mvc.perform(post("/api/v1/staff/HW-1-S1/approve").header("Authorization", "Bearer " + h1)).andExpect(status().isOk());
        String staff = om.readTree(P("/api/v1/access/login", null, "{\"role\":\"HOSPITAL\",\"email\":\"d1@wc.tn\",\"password\":\"MotDePasse2026\"}", 200)).get("token").asText();
        mvc.perform(get("/api/v1/access/me").header("Authorization", "Bearer " + staff)).andExpect(status().isOk()).andExpect(jsonPath("$.workCode").doesNotExist());
        // brute force: 5 wrong codes lock the institution for a minute, even the right code is refused meanwhile
        for (int i = 0; i < 5; i++) P("/api/v1/access/staff-signup", null, su("HOSPITAL", "HW-2", "d2@wc.tn", "BAD0000" + i), 403);
        P("/api/v1/access/staff-signup", null, su("HOSPITAL", "HW-2", "d2@wc.tn", c2), 429);
        // another institution is not locked
        P("/api/v1/access/staff-signup", null, su("BANK", "BW-1", "m1@wc.tn", wc("BW-1")), 201);
    }

    @Test void regionLists() throws Exception {
        String hSousse = login("HOSPITAL", "a@wc.tn"), hTunis = login("HOSPITAL", "c@wc.tn"), bSousse = login("BANK", "ba@wc.tn");
        for (String path : new String[] { "/api/v1/directory/hospitals", "/api/v1/directory/banks" }) {
            String body = mvc.perform(get(path).header("Authorization", "Bearer " + hSousse)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            for (JsonNode n : om.readTree(body)) assertEquals("Sousse", n.get("city").asText());
        }
        mvc.perform(get("/api/v1/directory/hospitals").header("Authorization", "Bearer " + hSousse)).andExpect(jsonPath("$", hasSize(2)));
        mvc.perform(get("/api/v1/directory/banks").header("Authorization", "Bearer " + hSousse)).andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(get("/api/v1/directory/hospitals").header("Authorization", "Bearer " + hTunis)).andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(get("/api/v1/directory/banks").header("Authorization", "Bearer " + hTunis)).andExpect(jsonPath("$", hasSize(1)));
        // a bank sees the hospitals and banks of its region too
        mvc.perform(get("/api/v1/directory/hospitals").header("Authorization", "Bearer " + bSousse)).andExpect(jsonPath("$", hasSize(2)));
        mvc.perform(get("/api/v1/directory/banks").header("Authorization", "Bearer " + bSousse)).andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(get("/api/v1/directory/hospitals")).andExpect(status().isUnauthorized());
        // ?region= lets a hospital or bank user list the registered establishments of any governorate
        mvc.perform(get("/api/v1/directory/hospitals?region=Tunis").header("Authorization", "Bearer " + hSousse)).andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(get("/api/v1/directory/banks?region=Tunis").header("Authorization", "Bearer " + hSousse)).andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(get("/api/v1/directory/hospitals?region=Sfax").header("Authorization", "Bearer " + hSousse)).andExpect(jsonPath("$", hasSize(0)));
    }
}

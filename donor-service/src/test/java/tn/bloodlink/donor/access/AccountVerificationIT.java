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

/** Request -> admin validation -> institution account -> invited staff. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AccountVerificationIT {
    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) { r.add("bloodlink.access.admin-password", () -> "admin-test-2026"); }

    @Autowired MockMvc mvc;
    final ObjectMapper om = new ObjectMapper();

    JsonNode json(String b) throws Exception { return om.readTree(b.isEmpty() ? "{}" : b); }
    String P(String url, String tok, String body, int st) throws Exception {
        var rb = post(url).contentType(MediaType.APPLICATION_JSON).content(body);
        if (tok != null) rb.header("Authorization", "Bearer " + tok);
        return mvc.perform(rb).andExpect(status().is(st)).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    }
    String G(String url, String tok, int st) throws Exception {
        var rb = get(url); if (tok != null) rb.header("Authorization", "Bearer " + tok);
        return mvc.perform(rb).andExpect(status().is(st)).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    }
    String form(String kind, String name, String city, String email) {
        return "{\"kind\":\"" + kind + "\",\"institutionName\":\"" + name + "\",\"city\":\"" + city + "\",\"contactName\":\"Dr Test Responsable\",\"email\":\"" + email + "\",\"proofNumber\":\"RNE-12345\",\"password\":\"MotDePasseTest2026\"}";
    }
    String login(String role, String code, String email, String pw, int st) throws Exception {
        String b = P("/api/v1/access/login", null, "{\"role\":\"" + role + "\",\"code\":\"" + code + "\",\"email\":\"" + email + "\",\"password\":\"" + pw + "\"}", st);
        return st == 200 ? json(b).get("token").asText() : null;
    }

    @Test void fullFlow() throws Exception {
        // donors in Gabès and Gafsa to check the region rule for staff
        for (String[] d : new String[][] { { "a1@t.tn", "Gabès" }, { "a2@t.tn", "Gafsa" } }) {
            long id = json(P("/api/v1/donors", null, "{\"fullName\":\"Donor " + d[0] + "\",\"email\":\"" + d[0] + "\",\"bloodType\":\"O+\"}", 201)).get("id").asLong();
            P("/api/v1/access/donor-profiles", null, "{\"donorId\":" + id + ",\"city\":\"" + d[1] + "\",\"password\":\"Passe12345\"}", 201);
        }
        // public form: validation and duplicates
        P("/api/v1/access/requests", null, form("HOSPITAL", "Hopital Gabes Test", "Atlantis", "resp@gabes.tn"), 400);
        P("/api/v1/access/requests", null, form("DOCTOR", "Hopital Gabes Test", "Gabès", "resp@gabes.tn"), 400);
        P("/api/v1/access/requests", null, form("HOSPITAL", "Hopital Gabes Test", "Gabès", "pas-un-mail"), 400);
        JsonNode r1 = json(P("/api/v1/access/requests", null, form("HOSPITAL", "Hopital Gabes Test", "Gabès", "resp@gabes.tn"), 201));
        assertEquals("PENDING", r1.get("status").asText());
        P("/api/v1/access/requests", null, form("HOSPITAL", "Autre Hopital", "Gabès", "resp@gabes.tn"), 409);
        // a pending request cannot log in and sees nothing
        P("/api/v1/access/login", null, "{\"role\":\"HOSPITAL\",\"code\":\"H-2001\",\"email\":\"resp@gabes.tn\",\"password\":\"x\"}", 401);
        G("/api/v1/directory/donors", null, 401);
        // admin: closed to everyone else
        G("/api/v1/admin/requests", null, 401);
        String dtok = login("DONOR", "D-" + (1000 + 1), "a1@t.tn", "Passe12345", 200);
        G("/api/v1/admin/requests", dtok, 403);
        P("/api/v1/access/admin/login", null, "{\"password\":\"mauvais\"}", 401);
        String admin = json(P("/api/v1/access/admin/login", null, "{\"password\":\"admin-test-2026\"}", 200)).get("token").asText();
        JsonNode list = json(G("/api/v1/admin/requests", admin, 200));
        assertEquals(1, list.size()); assertEquals("Hopital Gabes Test", list.get(0).get("institutionName").asText());
        // reject one, approve the other
        JsonNode r2 = json(P("/api/v1/access/requests", null, form("BANK", "Banque Faux Test", "Gafsa", "faux@gafsa.tn"), 201));
        assertEquals("REJECTED", json(P("/api/v1/admin/requests/" + r2.get("id").asLong() + "/reject", admin, "{\"note\":\"preuve invalide\"}", 200)).get("status").asText());
        P("/api/v1/admin/requests/" + r2.get("id").asLong() + "/approve", admin, "", 409);
        JsonNode ok = json(P("/api/v1/admin/requests/" + r1.get("id").asLong() + "/approve", admin, "", 200));
        String code = ok.get("code").asText(), pw = "MotDePasseTest2026"; assertFalse(ok.has("initialPassword"));
        assertEquals("H-2001", code); assertTrue(pw.length() >= 8);
        P("/api/v1/admin/requests/" + r1.get("id").asLong() + "/approve", admin, "", 409);
        P("/api/v1/access/requests", null, form("HOSPITAL", "Hopital Gabes Test", "Gabès", "autre@gabes.tn"), 409); // now an existing institution
        // institution manager
        login("HOSPITAL", code, "resp@gabes.tn", "faux-mot-de-passe", 401);
        String mgr = login("HOSPITAL", code, "resp@gabes.tn", pw, 200);
        assertEquals(1, json(G("/api/v1/directory/donors", mgr, 200)).size()); // Gabès only
        G("/api/v1/admin/requests", mgr, 403);
        // invite staff
        P("/api/v1/staff", mgr, "{\"name\":\"Dr Invite\",\"email\":\"resp@gabes.tn\"}", 409);
        P("/api/v1/staff", mgr, "{\"name\":\"x\",\"email\":\"bad\"}", 400);
        JsonNode st = json(P("/api/v1/staff", mgr, "{\"name\":\"Dr Invite Un\",\"email\":\"dr1@gabes.tn\"}", 201));
        String scode = st.get("code").asText(), spw = st.get("initialPassword").asText();
        assertEquals("H-2001-S1", scode);
        P("/api/v1/staff", mgr, "{\"name\":\"Dr Invite Un\",\"email\":\"dr1@gabes.tn\"}", 409);
        assertEquals(1, json(G("/api/v1/staff", mgr, 200)).size());
        String stok = login("HOSPITAL", scode, "dr1@gabes.tn", spw, 200);
        login("HOSPITAL", scode, "resp@gabes.tn", spw, 401); // wrong e-mail
        // staff: same region rule, no invitations, cannot edit institution
        assertEquals(1, json(G("/api/v1/directory/donors", stok, 200)).size());
        assertEquals(1, json(G("/api/v1/directory/hospitals", stok, 200)).size()); // staff see the hospitals of their institution's region
        G("/api/v1/staff", stok, 403);
        P("/api/v1/staff", stok, "{\"name\":\"Dr Autre\",\"email\":\"dr2@gabes.tn\"}", 403);
        mvc.perform(put("/api/v1/access/me").header("Authorization", "Bearer " + stok).contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"x@y.tn\",\"city\":\"Tunis\"}")).andExpect(status().isForbidden());
        JsonNode me = json(G("/api/v1/access/me", stok, 200)); assertEquals("Hopital Gabes Test", me.get("name").asText()); assertEquals("Gabès", me.get("city").asText());
        // staff changes own password
        P("/api/v1/access/password/change", stok, "{\"current\":\"" + spw + "\",\"next\":\"NouveauPasse2026\"}", 200);
        login("HOSPITAL", scode, "dr1@gabes.tn", spw, 401);
        stok = login("HOSPITAL", scode, "dr1@gabes.tn", "NouveauPasse2026", 200);
        // revoke
        mvc.perform(delete("/api/v1/staff/" + scode).header("Authorization", "Bearer " + stok)).andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/staff/" + scode).header("Authorization", "Bearer " + mgr)).andExpect(status().isOk());
        login("HOSPITAL", scode, "dr1@gabes.tn", "NouveauPasse2026", 401);
        mvc.perform(delete("/api/v1/staff/" + scode).header("Authorization", "Bearer " + mgr)).andExpect(status().isNotFound());
    }
}

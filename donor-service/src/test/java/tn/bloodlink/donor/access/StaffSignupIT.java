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

/** Individual sign-up (password + unique e-mail), several accounts per institution, validation, admin account, old rows. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StaffSignupIT {
    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("bloodlink.access.admin-password", () -> "admin-test-2026");
        r.add("bloodlink.access.admin-email", () -> "admin@bloodlink.test");
    }

    @Autowired MockMvc mvc;
    @Autowired AccountRequestRepository requests;
    @Autowired StaffMemberRepository staffRepo;
    @Autowired CredentialRepository creds;
    @Autowired PasswordHasher hasher;
    @Autowired PlaceRepository placeRepo;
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
    void D(String url, String tok, int st) throws Exception { mvc.perform(delete(url).header("Authorization", "Bearer " + tok)).andExpect(status().is(st)); }
    String req(String kind, String name, String city, String email, String pw) {
        return "{\"kind\":\"" + kind + "\",\"institutionName\":\"" + name + "\",\"city\":\"" + city + "\",\"contactName\":\"Dr Responsable\",\"email\":\"" + email + "\",\"proofNumber\":\"RNE-9\"" + (pw == null ? "" : ",\"password\":\"" + pw + "\"") + "}";
    }
    String lg(String role, String code, String email, String pw, int st) throws Exception {
        String b = P("/api/v1/access/login", null, "{\"role\":\"" + role + "\",\"code\":\"" + code + "\",\"email\":\"" + email + "\",\"password\":\"" + pw + "\"}", st);
        return st == 200 ? json(b).get("token").asText() : null;
    }
    String su(String kind, String place, String name, String email, String pw) {
        String wc = placeRepo.findAll().stream().filter(p -> p.getCode().equalsIgnoreCase(place)).findFirst().map(Place::getWorkCode).orElse("NONE0000");
        return suWith(kind, place, name, email, pw, wc);
    }
    String suWith(String kind, String place, String name, String email, String pw, String workCode) {
        return "{\"kind\":\"" + kind + "\",\"placeCode\":\"" + place + "\",\"name\":\"" + name + "\",\"email\":\"" + email + "\",\"password\":\"" + pw + "\",\"workCode\":\"" + workCode + "\"}";
    }

    @Test void signupFlow() throws Exception {
        // admin account: e-mail AND password
        P("/api/v1/access/admin/login", null, "{\"email\":\"autre@x.tn\",\"password\":\"admin-test-2026\"}", 401);
        P("/api/v1/access/admin/login", null, "{\"password\":\"admin-test-2026\"}", 401);
        P("/api/v1/access/admin/login", null, "{\"email\":\"admin@bloodlink.test\",\"password\":\"mauvais-mot\"}", 401);
        String admin = json(P("/api/v1/access/admin/login", null, "{\"email\":\"ADMIN@bloodlink.test\",\"password\":\"admin-test-2026\"}", 200)).get("token").asText();

        // institution request needs a password
        P("/api/v1/access/requests", null, req("HOSPITAL", "Hopital Sahloul Test", "Sousse", "dir@sahloul.tn", null), 400);
        P("/api/v1/access/requests", null, req("HOSPITAL", "Hopital Sahloul Test", "Sousse", "dir@sahloul.tn", "court"), 400);
        long id1 = json(P("/api/v1/access/requests", null, req("HOSPITAL", "Hopital Sahloul Test", "Sousse", "dir@sahloul.tn", "MotDePasse2026"), 201)).get("id").asLong();
        // e-mail unique everywhere (even for the other kind)
        P("/api/v1/access/requests", null, req("BANK", "Banque Sahloul Test", "Sousse", "DIR@sahloul.tn", "MotDePasse2026"), 409);
        // unvalidated institution is not in the public list, and nobody can sign up for it
        assertEquals(0, json(G("/api/v1/access/institutions?kind=HOSPITAL", null, 200)).size());
        P("/api/v1/access/staff-signup", null, su("HOSPITAL", "H-2001", "Dr Un Test", "dr1@sahloul.tn", "MotDePasse2026"), 400);
        // admin approves: password chosen by the applicant, none is generated
        JsonNode ok = json(P("/api/v1/admin/requests/" + id1 + "/approve", admin, "", 200));
        assertFalse(ok.has("initialPassword"));
        String code = ok.get("code").asText();
        assertEquals("H-2001", code);
        lg("HOSPITAL", code, "dir@sahloul.tn", "MotDePasse2026", 200);
        lg("HOSPITAL", "", "dir@sahloul.tn", "MotDePasse2026", 200); // e-mail alone
        lg("HOSPITAL", "", "dir@sahloul.tn", "mauvais-mot", 401);
        lg("BANK", "", "dir@sahloul.tn", "MotDePasse2026", 401); // wrong role
        P("/api/v1/access/login", null, "{\"role\":\"DONOR\",\"email\":\"dir@sahloul.tn\",\"password\":\"MotDePasse2026\"}", 401); // no donor with this e-mail (v6: donors can log in with e-mail only)
        String mgr = lg("HOSPITAL", "", "dir@sahloul.tn", "MotDePasse2026", 200);

        // public list of institutions
        JsonNode inst = json(G("/api/v1/access/institutions?kind=HOSPITAL", null, 200));
        assertEquals(1, inst.size()); assertEquals("H-2001", inst.get(0).get("code").asText());
        assertFalse(inst.get(0).has("email")); assertFalse(inst.get(0).has("contactEmail"));
        G("/api/v1/access/institutions?kind=PIZZA", null, 400);

        // a second hospital
        long id2 = json(P("/api/v1/access/requests", null, req("HOSPITAL", "Hopital Farhat Test", "Sousse", "dir@farhat.tn", "MotDePasse2026"), 201)).get("id").asLong();
        String code2 = json(P("/api/v1/admin/requests/" + id2 + "/approve", admin, "", 200)).get("code").asText();
        assertEquals("H-2002", code2);
        String mgr2 = lg("HOSPITAL", "", "dir@farhat.tn", "MotDePasse2026", 200);

        // staff sign-up: validation
        P("/api/v1/access/staff-signup", null, su("HOSPITAL", code, "Dr", "dr1@sahloul.tn", "MotDePasse2026"), 400);
        P("/api/v1/access/staff-signup", null, su("HOSPITAL", code, "Dr Un Test", "pas-un-mail", "MotDePasse2026"), 400);
        P("/api/v1/access/staff-signup", null, su("HOSPITAL", code, "Dr Un Test", "dr1@sahloul.tn", "court"), 400);
        P("/api/v1/access/staff-signup", null, su("HOSPITAL", "H-9999", "Dr Un Test", "dr1@sahloul.tn", "MotDePasse2026"), 400);
        P("/api/v1/access/staff-signup", null, su("BANK", code, "Dr Un Test", "dr1@sahloul.tn", "MotDePasse2026"), 400); // hospital code under BANK
        P("/api/v1/access/staff-signup", null, su("HOSPITAL", code, "Dr Un Test", "dir@sahloul.tn", "MotDePasse2026"), 409); // institution e-mail
        // two doctors of the same hospital
        JsonNode s1 = json(P("/api/v1/access/staff-signup", null, su("HOSPITAL", code, "Dr Un Test", "dr1@sahloul.tn", "MotDePasse2026"), 201));
        JsonNode s2 = json(P("/api/v1/access/staff-signup", null, su("HOSPITAL", code, "Dr Deux Test", "dr2@sahloul.tn", "AutreMotDePasse2026"), 201));
        assertEquals("H-2001-S1", s1.get("code").asText()); assertEquals("H-2001-S2", s2.get("code").asText());
        assertEquals("PENDING", s1.get("status").asText());
        // e-mail unique: same doctor cannot register twice, nor in another hospital, nor take a waiting request's e-mail
        P("/api/v1/access/staff-signup", null, su("HOSPITAL", code, "Dr Un Test", "DR1@sahloul.tn", "MotDePasse2026"), 409);
        P("/api/v1/access/staff-signup", null, su("HOSPITAL", code2, "Dr Un Test", "dr1@sahloul.tn", "MotDePasse2026"), 409);
        P("/api/v1/access/requests", null, req("BANK", "Banque Attente Test", "Tunis", "attente@banque.tn", "MotDePasse2026"), 201);
        P("/api/v1/access/staff-signup", null, su("HOSPITAL", code, "Dr Trois", "attente@banque.tn", "MotDePasse2026"), 409);
        P("/api/v1/access/requests", null, req("BANK", "Banque Autre Test", "Tunis", "dr2@sahloul.tn", "MotDePasse2026"), 409); // staff e-mail

        // pending: no access (403 with right password, 401 with a wrong one), e-mail-only too
        lg("HOSPITAL", "H-2001-S1", "dr1@sahloul.tn", "MotDePasse2026", 403);
        lg("HOSPITAL", "H-2001-S1", "dr1@sahloul.tn", "mauvais-mot", 401);
        lg("HOSPITAL", "", "dr1@sahloul.tn", "MotDePasse2026", 403);
        // validation: only the own institution or the admin
        P("/api/v1/staff/H-2001-S1/approve", mgr2, "", 404);
        P("/api/v1/staff/H-2001-S1/approve", null, "", 401);
        JsonNode mine = json(G("/api/v1/staff", mgr, 200));
        assertEquals(2, mine.size()); assertEquals("PENDING", mine.get(0).get("status").asText());
        assertEquals(0, json(G("/api/v1/staff", mgr2, 200)).size());
        P("/api/v1/staff/H-2001-S1/approve", mgr, "", 200);
        String t1 = lg("HOSPITAL", "", "dr1@sahloul.tn", "MotDePasse2026", 200);
        lg("HOSPITAL", "H-2001-S1", "dr1@sahloul.tn", "MotDePasse2026", 200);
        G("/api/v1/directory/donors", t1, 200);
        G("/api/v1/staff", t1, 403); // staff manage no team
        P("/api/v1/staff/H-2001-S2/approve", t1, "", 403);
        // admin side
        assertEquals(2, json(G("/api/v1/admin/staff", admin, 200)).size());
        G("/api/v1/admin/staff", mgr, 403);
        G("/api/v1/admin/staff", t1, 403);
        P("/api/v1/admin/staff/H-2001-S2/approve", admin, "", 200);
        lg("HOSPITAL", "", "dr2@sahloul.tn", "AutreMotDePasse2026", 200);
        P("/api/v1/admin/staff/H-0000-S9/approve", admin, "", 404);
        D("/api/v1/admin/staff/H-2001-S2", admin, 200);
        lg("HOSPITAL", "", "dr2@sahloul.tn", "AutreMotDePasse2026", 401);
        D("/api/v1/staff/H-2001-S1", mgr, 200);
        lg("HOSPITAL", "", "dr1@sahloul.tn", "MotDePasse2026", 401);
        // freed e-mail can be used again
        P("/api/v1/access/staff-signup", null, su("HOSPITAL", code, "Dr Deux Retour", "dr2@sahloul.tn", "MotDePasse2026"), 201);
        // invitation by the institution also refuses e-mails already used elsewhere
        P("/api/v1/staff", mgr, "{\"name\":\"Dr Invite\",\"email\":\"dir@farhat.tn\"}", 409);
    }

    @Test void oldRowsStillWork() throws Exception {
        // a request made before the password field existed: still approved with a temporary password
        AccountRequest old = requests.save(new AccountRequest(Place.Kind.BANK, "Banque Ancienne Test", "Tunis", "Dr Ancien", "ancien@banque.tn", "RNE-1"));
        String admin = json(P("/api/v1/access/admin/login", null, "{\"email\":\"admin@bloodlink.test\",\"password\":\"admin-test-2026\"}", 200)).get("token").asText();
        JsonNode ok = json(P("/api/v1/admin/requests/" + old.getId() + "/approve", admin, "", 200));
        assertTrue(ok.get("initialPassword").asText().length() >= 8);
        String code = ok.get("code").asText();
        lg("BANK", code, "ancien@banque.tn", ok.get("initialPassword").asText(), 200);
        // a staff row from before the status field (null status) counts as active
        staffRepo.save(new StaffMember("BANK", code, code + "-S1", "Ancien Collegue", "collegue@banque.tn"));
        creds.save(new Credential("BANK", code + "-S1", hasher.hash("AncienMotDePasse1")));
        lg("BANK", code + "-S1", "collegue@banque.tn", "AncienMotDePasse1", 200);
        lg("BANK", "", "collegue@banque.tn", "AncienMotDePasse1", 200);
        assertEquals("ACTIVE", json(G("/api/v1/admin/staff", admin, 200)).get(0).get("status").asText());
    }
}

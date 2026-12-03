package tn.bloodlink.donor.access;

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

/** CIN (required, 8 digits, unique, used at login), donor sees only nearby regions, administrator lists by region with detail. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CinAdminRegionsIT {
    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) throws Exception {
        Path f = Files.createTempFile("places-cin", ".csv");
        Files.writeString(f, String.join("\n", "kind;code;name;city;email;initialPassword",
                "BANK;BC-1;Banque CIN Sousse;Sousse;b1@cin.tn;Passe12345",
                "BANK;BC-2;Banque CIN Tunis;Tunis;b2@cin.tn;Passe12345",
                "BANK;BC-3;Banque CIN Sfax;Sfax;b3@cin.tn;Passe12345",
                "BANK;BC-4;Banque CIN Gabes;Gabès;b4@cin.tn;Passe12345",
                "HOSPITAL;HC-1;Hopital CIN Sousse;Sousse;h1@cin.tn;Passe12345"));
        r.add("bloodlink.access.places-file", () -> f.toString());
        r.add("bloodlink.access.cin-required", () -> "true");
        r.add("bloodlink.access.admin-password", () -> "admin-test-2026");
        r.add("bloodlink.access.admin-email", () -> "admin@bloodlink.test");
    }

    @Autowired MockMvc mvc;
    @Autowired PlaceRepository placeRepo;
    @Autowired BankAppointmentRepository appts;
    final ObjectMapper om = new ObjectMapper();

    String call(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder rb, String tok, String body, int st) throws Exception {
        if (body != null) rb = rb.contentType(MediaType.APPLICATION_JSON).content(body);
        if (tok != null) rb = rb.header("Authorization", "Bearer " + tok);
        return mvc.perform(rb).andExpect(status().is(st)).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    }
    JsonNode J(String s) throws Exception { return om.readTree(s); }

    long donor(String name, String email, String cin, int st) throws Exception {
        String body = "{\"fullName\":\"" + name + "\",\"email\":\"" + email + "\",\"bloodType\":\"O+\"" + (cin == null ? "" : ",\"cin\":\"" + cin + "\"") + ",\"birthDate\":\"2000-01-15\"}";
        String r = call(post("/api/v1/donors"), null, body, st);
        return st == 201 ? J(r).get("id").asLong() : -1;
    }
    String profile(long id, String city) throws Exception {
        return J(call(post("/api/v1/access/donor-profiles"), null, "{\"donorId\":" + id + ",\"city\":\"" + city + "\",\"password\":\"Motdepasse1\"}", 201)).get("code").asText();
    }
    String login(String role, String email, String cin, String pw, int st) throws Exception {
        String r = call(post("/api/v1/access/login"), null, "{\"role\":\"" + role + "\",\"email\":\"" + email + "\",\"password\":\"" + pw + "\"" + (cin == null ? "" : ",\"cin\":\"" + cin + "\"") + "}", st);
        return st == 200 ? J(r).get("token").asText() : null;
    }

    @Test
    void cin_login_regions_and_admin() throws Exception {
        // CIN is required, 8 digits, unique
        donor("Sans Cin", "sans@cin.tn", null, 400);
        donor("Cin Court", "court@cin.tn", "1234", 400);
        long d1 = donor("Amine Sousse", "amine@cin.tn", "11111111", 201);
        donor("Autre Personne", "autre@cin.tn", "11111111", 409);
        long d2 = donor("Sarra Tunis", "sarra@cin.tn", "22222222", 201);
        String code1 = profile(d1, "Sousse"); profile(d2, "Tunis");

        // login = CIN + e-mail + password
        login("DONOR", "amine@cin.tn", null, "Motdepasse1", 401);
        login("DONOR", "amine@cin.tn", "22222222", "Motdepasse1", 401);
        login("DONOR", "amine@cin.tn", "11111111", "mauvais", 401);
        String t1 = login("DONOR", "amine@cin.tn", "11111111", "Motdepasse1", 200);
        // institution accounts have no CIN: e-mail + password still work
        String tb = login("BANK", "b1@cin.tn", null, "Passe12345", 200);

        // staff sign-up: work code kept, CIN required, unique across donors and staff
        String wc = placeRepo.findAll().stream().filter(p -> p.getCode().equals("HC-1")).findFirst().get().getWorkCode();
        String su = "{\"kind\":\"HOSPITAL\",\"placeCode\":\"HC-1\",\"name\":\"Dr Un Test\",\"email\":\"dr1@cin.tn\",\"password\":\"Motdepasse1\",\"workCode\":\"" + wc + "\"";
        call(post("/api/v1/access/staff-signup"), null, su + "}", 400);
        call(post("/api/v1/access/staff-signup"), null, su + ",\"cin\":\"11111111\"}", 409);
        call(post("/api/v1/access/staff-signup"), null, su.replace(wc, "COURT12") + ",\"cin\":\"33333333\"}", 400); // work code: exactly 8 characters required
        call(post("/api/v1/access/staff-signup"), null, su + ",\"cin\":\"33333333\"}", 201);
        call(post("/api/v1/access/staff-signup"), null, su.replace("dr1@", "dr2@") + ",\"cin\":\"33333333\"}", 409);

        // a donor sees only banks of own region and the 2 nearest regions that have a bank: Sousse, then Tunis and Sfax, never Gabes
        JsonNode banks = J(call(get("/api/v1/directory/banks"), t1, null, 200));
        assertEquals(3, banks.size());
        for (var b : banks) assertNotEquals("Gabès", b.get("city").asText());
        JsonNode need = J(call(get("/api/v1/donor-banks"), t1, null, 200));
        assertEquals(3, need.size());
        for (var b : need) assertNotEquals("Gabès", b.get("city").asText());
        // a bank still sees its own region, no change
        assertEquals(1, J(call(get("/api/v1/directory/banks"), tb, null, 200)).size());

        // the validation list shows the CIN next to the donor name
        appts.save(new tn.bloodlink.donor.domain.Appointment(d1, "Banque CIN Sousse", java.time.LocalDate.now(java.time.ZoneId.of("Africa/Tunis")).atTime(9, 0)));
        JsonNode rows = J(call(get("/api/v1/bank-appointments"), tb, null, 200));
        assertEquals("11111111", rows.get(0).get("donorCin").asText());

        // administrator: 401/403 for others, lists by region, detail on click
        call(get("/api/v1/admin/donors"), null, null, 401);
        call(get("/api/v1/admin/donors"), t1, null, 403);
        String admin = J(call(post("/api/v1/access/admin/login"), null, "{\"email\":\"admin@bloodlink.test\",\"password\":\"admin-test-2026\"}", 200)).get("token").asText();
        assertEquals(2, J(call(get("/api/v1/admin/donors"), admin, null, 200)).size());
        assertEquals(2, J(call(get("/api/v1/admin/donors?region=all"), admin, null, 200)).size());
        JsonNode sousse = J(call(get("/api/v1/admin/donors?region=Sousse"), admin, null, 200));
        assertEquals(1, sousse.size());
        assertEquals("11111111", sousse.get(0).get("cin").asText());
        assertTrue(sousse.get(0).get("age").asInt() >= 20);
        JsonNode det = J(call(get("/api/v1/admin/donors/" + d1), admin, null, 200));
        assertEquals(code1, det.get("code").asText());
        assertEquals(0, det.get("donationsCount").asInt());
        assertEquals(1, det.get("appointments").size());
        call(get("/api/v1/admin/donors/999999"), admin, null, 404);

        assertEquals(1, J(call(get("/api/v1/admin/places?kind=BANK&region=Sousse"), admin, null, 200)).size());
        assertEquals(4, J(call(get("/api/v1/admin/places?kind=BANK"), admin, null, 200)).size());
        JsonNode hos = J(call(get("/api/v1/admin/places?kind=HOSPITAL&region=Sousse"), admin, null, 200));
        assertEquals(1, hos.size()); assertEquals(1, hos.get(0).get("staffCount").asInt());
        JsonNode hd = J(call(get("/api/v1/admin/places/HOSPITAL/HC-1"), admin, null, 200));
        assertEquals("33333333", hd.get("staff").get(0).get("cin").asText());
        JsonNode bd = J(call(get("/api/v1/admin/places/BANK/BC-1"), admin, null, 200));
        assertEquals(8, bd.get("stock").size());
        assertEquals(1, bd.get("appointmentsTotal").asInt());
        call(get("/api/v1/admin/places/BANK/NOPE"), admin, null, 404);
        call(get("/api/v1/admin/places?kind=PIZZA"), admin, null, 400);

        // the region rule is enforced server-side: a Sousse donor can neither book nor read the slots of the Gabes bank, but can book in Sousse
        String day = java.time.LocalDate.now().plusDays(5) + "T11:00:00";
        call(post("/api/v1/donors/" + d1 + "/appointments"), t1, "{\"bankName\":\"Banque CIN Gabes\",\"scheduledAt\":\"" + day + "\"}", 422);
        call(get("/api/v1/slots").param("bank", "Banque CIN Gabes"), t1, null, 403);
        call(get("/api/v1/slots").param("bank", "Banque CIN Sousse"), t1, null, 200);
        call(post("/api/v1/donors/" + d1 + "/appointments"), t1, "{\"bankName\":\"Banque CIN Sousse\",\"scheduledAt\":\"" + day + "\"}", 201);
        // a donor without a known region keeps the old behaviour: booking is not blocked
        long d3 = donor("Sans Ville", "ville@cin.tn", "44444444", 201);
        call(post("/api/v1/donors/" + d3 + "/appointments"), null, "{\"bankName\":\"Banque CIN Gabes\",\"scheduledAt\":\"" + java.time.LocalDate.now().plusDays(5) + "T12:00:00\"}", 201);
    }
}

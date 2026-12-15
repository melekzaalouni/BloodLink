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

import tn.bloodlink.donor.repository.BloodRequestRepository;

/** Hospital -> bank requests (v6): send to one bank, accept (stock reserved), refuse, deliver, per-bank stock. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class BankRequestIT {
    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) throws Exception {
        Path f = Files.createTempFile("places-br", ".csv");
        Files.writeString(f, String.join("\n", "kind;code;name;city;email;initialPassword",
                "HOSPITAL;HB-1;Hopital BR Sousse;Sousse;h@br.tn;Passe12345",
                "BANK;BB-1;Banque BR Sousse;Sousse;b1@br.tn;Passe12345",
                "BANK;BB-2;Banque BR Tunis;Tunis;b2@br.tn;Passe12345"));
        r.add("bloodlink.access.places-file", () -> f.toString());
    }

    @Autowired MockMvc mvc;
    @Autowired BloodRequestRepository appeals;
    @Autowired PlaceRepository places;
    final ObjectMapper om = new ObjectMapper();

    String P(String url, String tok, String body, int st) throws Exception {
        var rb = post(url).contentType(MediaType.APPLICATION_JSON).content(body);
        if (tok != null) rb.header("Authorization", "Bearer " + tok);
        return mvc.perform(rb).andExpect(status().is(st)).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    }
    String G(String url, String tok, int st) throws Exception {
        var rb = get(url);
        if (tok != null) rb.header("Authorization", "Bearer " + tok);
        return mvc.perform(rb).andExpect(status().is(st)).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    }
    String login(String role, String email) throws Exception { return login(role, email, "Passe12345"); }
    String login(String role, String email, String password) throws Exception {
        return om.readTree(P("/api/v1/access/login", null, "{\"role\":\"" + role + "\",\"email\":\"" + email + "\",\"password\":\"" + password + "\"}", 200)).get("token").asText();
    }
    long create(String hospital, String bankCode, String bloodType, int units) throws Exception {
        String b = P("/api/v1/bank-requests", hospital, "{\"bankCode\":\"" + bankCode + "\",\"bloodType\":\"" + bloodType + "\",\"units\":" + units + "}", 201);
        return om.readTree(b).get("id").asLong();
    }

    @Test void hospitalToBankFlow() throws Exception {
        String hosp = login("HOSPITAL", "h@br.tn"), bank1 = login("BANK", "b1@br.tn"), bank2 = login("BANK", "b2@br.tn");

        // validation
        P("/api/v1/bank-requests", hosp, "{\"bankCode\":\"ZZ-9\",\"bloodType\":\"O-\",\"units\":3}", 400); // unknown bank
        P("/api/v1/bank-requests", hosp, "{\"bankCode\":\"BB-1\",\"bloodType\":\"X+\",\"units\":3}", 400); // bad type
        P("/api/v1/bank-requests", hosp, "{\"bankCode\":\"BB-1\",\"bloodType\":\"O-\",\"units\":51}", 400); // too many units
        P("/api/v1/bank-requests", null, "{\"bankCode\":\"BB-1\",\"bloodType\":\"O-\",\"units\":3}", 401); // no token
        P("/api/v1/bank-requests", bank1, "{\"bankCode\":\"BB-1\",\"bloodType\":\"O-\",\"units\":3}", 403); // a bank cannot send

        // the hospital sends 3 units of O- to Banque BR Sousse
        long id1 = create(hosp, "BB-1", "O-", 3);
        JsonNode list = om.readTree(G("/api/v1/bank-requests", hosp, 200));
        assertEquals(1, list.size());
        assertEquals("SENT", list.get(0).get("status").asText());
        assertEquals("Banque BR Sousse", list.get(0).get("bankName").asText());
        // the donors nearby see the same need as an open request
        var appeal = appeals.findByExternalRef(id1);
        assertEquals(1, appeal.size());
        assertEquals("PENDING", appeal.get(0).getStatus());
        assertEquals("Hopital BR Sousse", appeal.get(0).getHospitalName());

        // the bank of Tunis sees nothing, the bank of Sousse receives the request
        assertEquals(0, om.readTree(G("/api/v1/bank-requests", bank2, 200)).size());
        assertEquals(1, om.readTree(G("/api/v1/bank-requests", bank1, 200)).size());
        P("/api/v1/bank-requests/" + id1 + "/accept", bank2, "", 403); // not its request
        P("/api/v1/bank-requests/" + id1 + "/accept", hosp, "", 403); // a hospital cannot answer

        // accept: O- seeded with 4 units, 3 are reserved
        JsonNode ok = om.readTree(P("/api/v1/bank-requests/" + id1 + "/accept", bank1, "", 200));
        assertEquals("ACCEPTED", ok.get("status").asText());
        JsonNode stock = om.readTree(G("/api/v1/bank-stock", bank1, 200));
        assertEquals(8, stock.size());
        for (JsonNode s : stock) if (s.get("bloodType").asText().equals("O-")) assertEquals(1, s.get("units").asInt());
        // the hospital reads the bank's stock before asking: O- is down to 1
        JsonNode pub = om.readTree(G("/api/v1/directory/banks/BB-1/stock", hosp, 200));
        assertEquals(8, pub.size());
        G("/api/v1/directory/banks/ZZ-9/stock", hosp, 404);
        G("/api/v1/bank-stock", hosp, 403); // a hospital has no own stock

        // second request: 2 units of O- but only 1 left -> accept refused with the available count
        long id2 = create(hosp, "BB-1", "O-", 2);
        String conflict = P("/api/v1/bank-requests/" + id2 + "/accept", bank1, "", 409);
        assertEquals(1, om.readTree(conflict).get("available").asInt());

        // refuse flow
        long id3 = create(hosp, "BB-1", "A+", 2);
        assertEquals("REFUSED", om.readTree(P("/api/v1/bank-requests/" + id3 + "/refuse", bank1, "", 200)).get("status").asText());
        P("/api/v1/bank-requests/" + id3 + "/refuse", bank1, "", 409); // already answered
        P("/api/v1/bank-requests/" + id3 + "/accept", bank1, "", 409);

        // deliver the accepted request: the donor appeal closes
        assertEquals("DELIVERED", om.readTree(P("/api/v1/bank-requests/" + id1 + "/deliver", bank1, "", 200)).get("status").asText());
        assertEquals("SATISFIED", appeals.findByExternalRef(id1).get(0).getStatus());
        P("/api/v1/bank-requests/" + id1 + "/deliver", bank1, "", 409); // already delivered
        P("/api/v1/bank-requests/999999/deliver", bank1, "", 404);

        // stock adjustments by the bank
        P("/api/v1/bank-stock/O-", bank1, "{\"delta\":-5}", 409); // only 1 left
        P("/api/v1/bank-stock/O-", bank1, "{\"delta\":9}", 200);
        JsonNode after = om.readTree(G("/api/v1/bank-stock", bank1, 200));
        for (JsonNode s : after) if (s.get("bloodType").asText().equals("O-")) assertEquals(10, s.get("units").asInt());
        P("/api/v1/bank-stock/X+", bank1, "{\"delta\":1}", 400);

        // a staff member of the bank (manager) can receive and answer too
        P("/api/v1/access/staff-signup", null, "{\"kind\":\"BANK\",\"placeCode\":\"BB-1\",\"name\":\"Gestionnaire Test\",\"email\":\"mgr@br.tn\",\"password\":\"MotDePasse2026\",\"workCode\":\"" + places.findByKindAndCodeIgnoreCase(Place.Kind.BANK, "BB-1").orElseThrow().getWorkCode() + "\"}", 201);
        P("/api/v1/staff/BB-1-S1/approve", bank1, "", 200);
        String mgr = login("BANK", "mgr@br.tn", "MotDePasse2026");
        assertEquals(3, om.readTree(G("/api/v1/bank-requests", mgr, 200)).size());
        long id4 = create(hosp, "BB-1", "A+", 1);
        assertEquals("ACCEPTED", om.readTree(P("/api/v1/bank-requests/" + id4 + "/accept", mgr, "", 200)).get("status").asText());
    }
}

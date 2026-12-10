package tn.bloodlink.donor.access;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.notNullValue;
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

/** End-to-end check of the access module on H2: sign-up password, login, region rules, directory, slots, double booking, CORS, places file. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AccessFlowIT {
    static Path places;

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) throws Exception {
        places = Files.createTempFile("places", ".csv");
        Files.writeString(places, String.join("\n",
                "kind;code;name;city;email;initialPassword",
                "# test rows only",
                "HOSPITAL;HT-1;Hopital Test Sousse;Sousse;doc.sousse@test.tn;Passe12345",
                "BANK;BT-1;Banque Test Sousse;Sousse;bank.sousse@test.tn;Passe12345",
                "BANK;BT-2;Banque Test Tunis;Tunis;bank.tunis@test.tn;Passe12345",
                "BANK;BT-3;Ligne invalide;Atlantis;x@test.tn;Passe12345",
                "BANK;BT-4;Mot de passe court;Sfax;y@test.tn;court"));
        r.add("bloodlink.access.places-file", () -> places.toString());
        r.add("bloodlink.access.allowed-origins", () -> "https://exemple.github.io");
    }

    @Autowired MockMvc mvc;
    final ObjectMapper om = new ObjectMapper();

    JsonNode json(String body) throws Exception { return om.readTree(body); }

    String donor(String bloodType, String city, String password) throws Exception {
        String email = UUID.randomUUID() + "@test.tn";
        String created = mvc.perform(post("/api/v1/donors").contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullName\":\"Test Donor\",\"email\":\"" + email + "\",\"bloodType\":\"" + bloodType + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = json(created).get("id").asLong();
        String prof = mvc.perform(post("/api/v1/access/donor-profiles").contentType(MediaType.APPLICATION_JSON)
                .content("{\"donorId\":" + id + ",\"city\":\"" + city + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return id + "|" + json(prof).get("code").asText() + "|" + email;
    }

    String login(String role, String code, String email, String pw) throws Exception {
        String r = mvc.perform(post("/api/v1/access/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"" + role + "\",\"code\":\"" + code + "\",\"email\":\"" + email + "\",\"password\":\"" + pw + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return json(r).get("token").asText();
    }

    @Test
    void whole_flow() throws Exception {
        // password is required, 8 characters at least
        mvc.perform(post("/api/v1/access/donor-profiles").contentType(MediaType.APPLICATION_JSON)
                .content("{\"donorId\":1,\"city\":\"Sousse\",\"password\":\"court\"}")).andExpect(status().isBadRequest());

        String[] d1 = donor("O-", "Sousse", "Motdepasse1").split("\\|");
        String[] d2 = donor("A+", "Tunis", "Motdepasse2").split("\\|");

        // wrong and right password
        mvc.perform(post("/api/v1/access/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"DONOR\",\"code\":\"" + d1[1] + "\",\"email\":\"" + d1[2] + "\",\"password\":\"Exemple123\"}")).andExpect(status().isUnauthorized());
        String t1 = login("DONOR", d1[1], d1[2], "Motdepasse1");

        // /me gives the donor id the website needs
        mvc.perform(get("/api/v1/access/me").header("Authorization", "Bearer " + t1))
                .andExpect(status().isOk()).andExpect(jsonPath("$.donorId").value(Long.parseLong(d1[0]))).andExpect(jsonPath("$.city").value("Sousse"));
        mvc.perform(get("/api/v1/access/me")).andExpect(status().isUnauthorized());

        // places file: 3 valid rows loaded, the 2 invalid ones skipped
        String th = login("HOSPITAL", "HT-1", "doc.sousse@test.tn", "Passe12345");
        String tb = login("BANK", "BT-1", "bank.sousse@test.tn", "Passe12345");
        mvc.perform(post("/api/v1/access/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"BANK\",\"code\":\"BT-4\",\"email\":\"y@test.tn\",\"password\":\"court\"}")).andExpect(status().isUnauthorized());

        // banks: a donor sees all of them; a hospital sees the banks of its own region (Sousse) only
        mvc.perform(get("/api/v1/directory/banks").header("Authorization", "Bearer " + t1)).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)));
        mvc.perform(get("/api/v1/directory/banks").header("Authorization", "Bearer " + th)).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));
        // donors list: forbidden to a donor
        mvc.perform(get("/api/v1/directory/donors").header("Authorization", "Bearer " + t1)).andExpect(status().isForbidden());
        // hospital and bank of Sousse see Sousse donors only
        mvc.perform(get("/api/v1/directory/donors").header("Authorization", "Bearer " + th))
                .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.city!='Sousse')]", hasSize(0)));
        mvc.perform(get("/api/v1/directory/donors").header("Authorization", "Bearer " + tb))
                .andExpect(status().isOk()).andExpect(jsonPath("$[?(@.city!='Sousse')]", hasSize(0)));
        // a hospital now sees the hospitals of its own region
        mvc.perform(get("/api/v1/directory/hospitals").header("Authorization", "Bearer " + th)).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));

        // double booking: second identical slot is refused by the server
        String body = "{\"bankName\":\"Banque Test Sousse\",\"scheduledAt\":\"2030-01-15T09:30:00\"}";
        mvc.perform(post("/api/v1/donors/" + d1[0] + "/appointments").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isCreated());
        mvc.perform(post("/api/v1/donors/" + d2[0] + "/appointments").contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isConflict());
        // another slot is fine
        mvc.perform(post("/api/v1/donors/" + d2[0] + "/appointments").contentType(MediaType.APPLICATION_JSON)
                .content("{\"bankName\":\"Banque Test Sousse\",\"scheduledAt\":\"2030-01-15T10:00:00\"}")).andExpect(status().isCreated());

        // slots: seen as taken by the other donor, "mine" only for the owner
        String t2 = login("DONOR", d2[1], d2[2], "Motdepasse2");
        mvc.perform(get("/api/v1/slots").param("bank", "Banque Test Sousse").param("from", "2030-01-15").header("Authorization", "Bearer " + t1))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[?(@.mine==true)]", hasSize(1)));
        mvc.perform(get("/api/v1/slots").param("bank", "Banque Test Sousse").param("from", "2030-01-15").header("Authorization", "Bearer " + t2))
                .andExpect(jsonPath("$[?(@.mine==true)]", hasSize(1)));

        // change password
        mvc.perform(post("/api/v1/access/password/change").header("Authorization", "Bearer " + t1).contentType(MediaType.APPLICATION_JSON)
                .content("{\"current\":\"mauvais\",\"next\":\"Nouveau12345\"}")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/access/password/change").header("Authorization", "Bearer " + t1).contentType(MediaType.APPLICATION_JSON)
                .content("{\"current\":\"Motdepasse1\",\"next\":\"court\"}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/access/password/change").header("Authorization", "Bearer " + t1).contentType(MediaType.APPLICATION_JSON)
                .content("{\"current\":\"Motdepasse1\",\"next\":\"Nouveau12345\"}")).andExpect(status().isOk());
        login("DONOR", d1[1], d1[2], "Nouveau12345");

        // forgot password: always 202
        mvc.perform(post("/api/v1/access/password/forgot").contentType(MediaType.APPLICATION_JSON)
                .content("{\"role\":\"DONOR\",\"code\":\"" + d1[1] + "\",\"email\":\"inconnu@test.tn\"}")).andExpect(status().isAccepted());

        // CORS: the browser pre-flight passes without a token, for the allowed origin only
        mvc.perform(options("/api/v1/access/me").header("Origin", "https://exemple.github.io").header("Access-Control-Request-Method", "GET")
                .header("Access-Control-Request-Headers", "authorization"))
                .andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Origin", "https://exemple.github.io"));
        mvc.perform(options("/api/v1/access/me").header("Origin", "https://autre.example").header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden());
    }
}

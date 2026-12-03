package tn.bloodlink.donor.access;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * The two e-mail notices (login notice; booking confirmation to the donor AND the bank) are sent
 * fire-and-forget: the action answers at once, the e-mail leaves afterwards, and a mail failure changes nothing.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MailNoticesIT {

    static final List<String> SENT = new CopyOnWriteArrayList<>();

    @TestConfiguration
    static class MailRecorder {
        @Bean
        @Primary
        MailPort recordingMailPort() {
            return (to, subject, body) -> SENT.add(to + "|" + subject);
        }
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) throws Exception {
        Path f = Files.createTempFile("places-mail", ".csv");
        Files.writeString(f, String.join("\n", "kind;code;name;city;email;initialPassword",
                "BANK;BM-1;Banque Mail Sousse;Sousse;banque@mail.tn;Passe12345"));
        r.add("bloodlink.access.places-file", () -> f.toString());
    }

    @Autowired MockMvc mvc;
    @Autowired PlaceRepository placeRepo;
    final ObjectMapper om = new ObjectMapper();

    String call(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder rb, String tok, String body, int st) throws Exception {
        if (body != null) rb = rb.contentType(MediaType.APPLICATION_JSON).content(body);
        if (tok != null) rb = rb.header("Authorization", "Bearer " + tok);
        return mvc.perform(rb).andExpect(status().is(st)).andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    }

    /** The notices are asynchronous: wait a little until they appear. */
    static void awaitMail(String to) throws InterruptedException {
        for (int i = 0; i < 100; i++) {
            if (SENT.stream().anyMatch(s -> s.startsWith(to + "|"))) return;
            Thread.sleep(50);
        }
        fail("no e-mail sent to " + to + " (got: " + SENT + ")");
    }

    @Test
    void login_and_booking_send_notices() throws Exception {
        // a donor signs up (test profile: CIN not required) and creates its account
        String d = call(post("/api/v1/donors"), null, "{\"fullName\":\"Donneur Mail\",\"email\":\"donneur@mail.tn\",\"bloodType\":\"O+\"}", 201);
        long id = om.readTree(d).get("id").asLong();
        String p = call(post("/api/v1/access/donor-profiles"), null, "{\"donorId\":" + id + ",\"city\":\"Sousse\",\"password\":\"Motdepasse1\"}", 201);
        String code = om.readTree(p).get("code").asText();

        // 0) account-created e-mail at sign-up (donor)
        awaitMail("donneur@mail.tn");
        assertTrue(SENT.stream().anyMatch(s -> s.startsWith("donneur@mail.tn|BloodLink : votre compte est créé")), SENT.toString());

        // 1) login notice to the account's address, login still answers at once
        String l = call(post("/api/v1/access/login"), null, "{\"role\":\"DONOR\",\"email\":\"donneur@mail.tn\",\"password\":\"Motdepasse1\"}", 200);
        String tok = om.readTree(l).get("token").asText();
        awaitMail("donneur@mail.tn");
        assertTrue(SENT.stream().anyMatch(s -> s.startsWith("donneur@mail.tn|BloodLink : connexion")), SENT.toString());

        // 2) booking confirmation: one e-mail to the donor, one to the bank
        String at = java.time.LocalDate.now().plusDays(3) + "T10:00:00";
        call(post("/api/v1/donors/" + id + "/appointments"), tok, "{\"bankName\":\"Banque Mail Sousse\",\"scheduledAt\":\"" + at + "\"}", 201);
        awaitMail("banque@mail.tn");
        assertTrue(SENT.stream().anyMatch(s -> s.startsWith("donneur@mail.tn|BloodLink : rendez-vous confirmé")), SENT.toString());
        assertTrue(SENT.stream().anyMatch(s -> s.startsWith("banque@mail.tn|BloodLink : nouveau rendez-vous")), SENT.toString());

        // 3) account-created e-mail at staff sign-up (institution account)
        String wc = placeRepo.findAll().stream().filter(x -> x.getCode().equals("BM-1")).findFirst().get().getWorkCode();
        call(post("/api/v1/access/staff-signup"), null, "{\"kind\":\"BANK\",\"placeCode\":\"BM-1\",\"name\":\"Gestionnaire Mail\",\"email\":\"gestion@mail.tn\",\"password\":\"Motdepasse1\",\"workCode\":\"" + wc + "\"}", 201);
        awaitMail("gestion@mail.tn");
        assertTrue(SENT.stream().anyMatch(s -> s.startsWith("gestion@mail.tn|BloodLink : votre compte est créé")), SENT.toString());
    }
}

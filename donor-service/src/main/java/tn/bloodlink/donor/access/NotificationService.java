package tn.bloodlink.donor.access;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * E-mail notices: a short e-mail at each login, and a confirmation e-mail to the donor and the blood bank
 * when an appointment is booked. Fire-and-forget: the e-mails leave on a background thread and an SMTP
 * failure is only logged - a login or a booking NEVER fails because of an e-mail. Without SMTP settings
 * (spring.mail.host...), MailPort is LoggingMailPort and the notices are only written in the logs.
 */
@Component
public class NotificationService {
    private static final Logger LOG = LoggerFactory.getLogger(NotificationService.class);
    private static final ZoneId TUNIS = ZoneId.of("Africa/Tunis");
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy 'à' HH'h'mm", java.util.Locale.FRENCH);

    private final MailPort mail;
    private final ExecutorService pool = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "bloodlink-mail");
        t.setDaemon(true);
        return t;
    });

    public NotificationService(MailPort mail) {
        this.mail = mail;
    }

    public boolean canSendEmail() { return mail.isAvailable(); }

    public void passwordReset(String email, String link) {
        String body = "Pour choisir un nouveau mot de passe BloodLink, ouvrez ce lien dans les 30 minutes :\n\n"
                + link + "\n\nSi vous n'avez pas fait cette demande, ignorez ce message. Votre mot de passe reste le même.";
        pool.execute(() -> {
            try {
                mail.send(email, "BloodLink : réinitialisation de votre mot de passe", body);
            } catch (Exception e) {
                // Never log e-mail addresses, message bodies, or reset tokens on failure.
                LOG.warn("Password reset e-mail could not be sent ({})", e.getClass().getSimpleName());
            }
        });
    }

    /** Welcome e-mail when an account is created (donor or staff of an institution). */
    public void accountCreated(String email, String name, String code, String roleLabel, boolean pending) {
        if (email == null || email.isBlank()) return;
        String body = "Bonjour " + name + ",\n\n"
                + "Votre compte BloodLink a bien été créé (" + roleLabel + ", code " + code + ").\n\n"
                + (pending ? "Il sera actif après validation par votre établissement ou l'administrateur.\n\n" : "Vous pouvez vous connecter dès maintenant.\n\n")
                + "BloodLink";
        pool.execute(() -> quiet(email, "BloodLink : votre compte est créé", body));
    }

    /** Short notice to the account's address after a successful login. */
    public void loginNotice(String email, String name) {
        if (email == null || email.isBlank()) return;
        String when = WHEN.format(LocalDateTime.now(TUNIS));
        String body = "Bonjour " + name + ",\n\n"
                + "Une connexion à votre compte BloodLink vient d'avoir lieu (" + when + ", heure de Tunis).\n\n"
                + "Si ce n'était pas vous, changez votre mot de passe depuis votre espace.\n\n"
                + "BloodLink";
        pool.execute(() -> quiet(email, "BloodLink : connexion à votre compte", body));
    }

    /** Booking confirmation: one e-mail to the donor, one to the blood bank (when its address is known). */
    public void appointmentBooked(String donorEmail, String donorName, String donorCin, String bankEmail, String bankName, LocalDateTime scheduledAt) {
        String when = WHEN.format(scheduledAt.atZone(ZoneId.systemDefault()).withZoneSameInstant(TUNIS).toLocalDateTime());
        if (donorEmail != null && !donorEmail.isBlank()) {
            String body = "Bonjour " + donorName + ",\n\n"
                    + "Votre rendez-vous de don de sang est confirmé :\n\n"
                    + "  Banque de sang : " + bankName + "\n"
                    + "  Date : " + when + " (heure de Tunis)\n\n"
                    + "Le jour du rendez-vous, la banque validera votre venue. Merci pour votre don !\n\n"
                    + "BloodLink";
            pool.execute(() -> quiet(donorEmail, "BloodLink : rendez-vous confirmé", body));
        }
        if (bankEmail != null && !bankEmail.isBlank()) {
            String body = "Bonjour,\n\n"
                    + "Un nouveau rendez-vous de don de sang a été réservé dans votre banque :\n\n"
                    + "  Donneur : " + donorName + (donorCin == null || donorCin.isBlank() ? "" : " (CIN " + donorCin + ")") + "\n"
                    + "  Date : " + when + " (heure de Tunis)\n\n"
                    + "Le jour du rendez-vous, ouvrez l'onglet Rendez-vous pour valider ou rejeter sa venue.\n\n"
                    + "BloodLink";
            pool.execute(() -> quiet(bankEmail, "BloodLink : nouveau rendez-vous réservé", body));
        }
    }

    private void quiet(String to, String subject, String body) {
        try {
            mail.send(to, subject, body);
        } catch (Exception e) {
            LOG.warn("Notification e-mail could not be sent ({})", e.getClass().getSimpleName());
        }
    }
}

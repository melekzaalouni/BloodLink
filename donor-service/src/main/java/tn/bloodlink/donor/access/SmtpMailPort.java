package tn.bloodlink.donor.access;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/**
 * Real e-mail sending for the "forgot password" route. Active only when spring.mail.host is set
 * (env SPRING_MAIL_HOST, SPRING_MAIL_USERNAME, SPRING_MAIL_PASSWORD...). Without it LoggingMailPort stays in use.
 * Needs spring-boot-starter-mail (added to pom.xml by the existing-files patch).
 */
@Primary
@Component
@ConditionalOnProperty(name = "spring.mail.host")
public class SmtpMailPort implements MailPort {
    private final JavaMailSender sender;

    public SmtpMailPort(JavaMailSender sender) {
        this.sender = sender;
    }

    @Override
    public void send(String to, String subject, String body) {
        SimpleMailMessage m = new SimpleMailMessage();
        m.setTo(to);
        m.setSubject(subject);
        m.setText(body);
        sender.send(m);
    }
}

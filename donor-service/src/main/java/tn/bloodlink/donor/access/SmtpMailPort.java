package tn.bloodlink.donor.access;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

/** Real e-mail sending when spring.mail.host is configured. */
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

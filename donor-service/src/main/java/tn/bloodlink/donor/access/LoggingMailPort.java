package tn.bloodlink.donor.access;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Default MailPort: sends NOTHING, only logs that a mail would be sent (no content, no password).
 * Real sending needs a mail library (spring-boot-starter-mail) = an edit of the existing pom.xml, not made here.
 * Once the dependency is added, replace this class by an implementation that uses JavaMailSender.
 */
@Component
public class LoggingMailPort implements MailPort {
    private static final Logger LOG = LoggerFactory.getLogger(LoggingMailPort.class);

    @Override
    public void send(String to, String subject, String body) {
        LOG.warn("MAIL NOT SENT (no mail sender configured). Would send '{}' to {}", subject, to);
    }
}

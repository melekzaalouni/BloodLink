package tn.bloodlink.donor.access;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Fallback when SMTP is not configured; never logs e-mail addresses, bodies or credentials. */
@Component
public class LoggingMailPort implements MailPort {
    private static final Logger LOG = LoggerFactory.getLogger(LoggingMailPort.class);

    @Override
    public boolean isAvailable() { return false; }

    @Override
    public void send(String to, String subject, String body) {
        LOG.warn("Mail not sent: SMTP is not configured");
    }
}

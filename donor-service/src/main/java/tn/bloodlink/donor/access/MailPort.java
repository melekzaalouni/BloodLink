package tn.bloodlink.donor.access;

/** Sends the new password by e-mail. The default implementation does NOT send (see LoggingMailPort). */
public interface MailPort {
    void send(String to, String subject, String body);
}

package tn.bloodlink.donor.access;

/** Sends account notifications by e-mail. The default implementation does NOT send (see LoggingMailPort). */
public interface MailPort {
    default boolean isAvailable() { return true; }

    void send(String to, String subject, String body);
}

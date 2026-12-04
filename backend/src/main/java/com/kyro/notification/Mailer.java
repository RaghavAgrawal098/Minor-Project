package com.kyro.notification;

/** Outbound email. Production: SMTP (SMTP_HOST set). Dev: links are logged to the console. */
public interface Mailer {
    void send(String to, String subject, String textBody);
}

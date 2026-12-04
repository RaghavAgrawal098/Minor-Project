package com.kyro.notification;

import com.kyro.common.AfterCommit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Transactional account emails. Sent after commit; failures are logged, never shown to the requester. */
@Slf4j
@Component
public class AccountMailer {

    private final Mailer mailer;
    private final String baseUrl;

    public AccountMailer(Mailer mailer, @Value("${kyro.public-base-url:}") String publicBaseUrl) {
        this.mailer = mailer;
        this.baseUrl = publicBaseUrl == null || publicBaseUrl.isBlank() ? "http://localhost:3000" : publicBaseUrl.replaceAll("/+$", "");
    }

    public String link(String path) {
        return baseUrl + path;
    }

    public void verifyEmail(String to, String name, String token) {
        send(to, "Verify your KYRO email address", "Hello " + name + ",\n\nConfirm your email address to activate your KYRO account:\n"
                + link("/verify-email?token=" + token) + "\n\nThe link expires in 48 hours. If you did not sign up, ignore this email.");
    }

    public void alreadyRegistered(String to) {
        send(to, "KYRO sign-up attempt", "Someone tried to create a KYRO account with this email address, which already has an account.\n"
                + "If this was you, sign in or reset your password at " + link("/forgot-password") + ".\nOtherwise you can ignore this email.");
    }

    public void passwordReset(String to, String name, String token) {
        send(to, "Reset your KYRO password", "Hello " + name + ",\n\nUse this link to choose a new password:\n"
                + link("/reset-password?token=" + token) + "\n\nThe link expires in 1 hour and can be used once. If you did not ask for it, ignore this email.");
    }

    public void accountApproved(String to, String name) {
        send(to, "Your KYRO teacher account was approved", "Hello " + name + ",\n\nAn administrator approved your account. You can sign in at " + link("/login") + ".");
    }

    public void accountRejected(String to, String name) {
        send(to, "Your KYRO account request", "Hello " + name + ",\n\nAn administrator did not approve your teacher account request. Contact your institution for details.");
    }

    public void teacherAwaitingApproval(String to, String teacherName) {
        send(to, "Teacher account awaiting approval", teacherName + " verified their email and is waiting for approval:\n" + link("/admin/approvals"));
    }

    public void send(String to, String subject, String body) {
        AfterCommit.run(() -> {
            try {
                mailer.send(to, subject, body);
            } catch (Exception e) {
                log.error("Failed to send '{}' email: {}", subject, e.getMessage());
            }
        });
    }
}

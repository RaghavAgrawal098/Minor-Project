package com.kyro.support;

import com.kyro.notification.Mailer;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Captures outbound mail so tests can follow verification / reset links. */
public class TestMailbox implements Mailer {

    public record Mail(String to, String subject, String body) {}

    private final List<Mail> sent = new CopyOnWriteArrayList<>();

    @Override
    public void send(String to, String subject, String textBody) {
        sent.add(new Mail(to, subject, textBody));
    }

    public List<Mail> sent() { return List.copyOf(sent); }

    public void clear() { sent.clear(); }

    public List<Mail> to(String email) {
        return sent.stream().filter(m -> m.to().equalsIgnoreCase(email)).toList();
    }

    /** Extracts the value of {@code token=} from the latest mail to {@code email}. */
    public String lastToken(String email) {
        List<Mail> mails = to(email);
        if (mails.isEmpty()) throw new AssertionError("No mail sent to " + email);
        Matcher m = Pattern.compile("token=([A-Za-z0-9_-]+)").matcher(mails.get(mails.size() - 1).body());
        if (!m.find()) throw new AssertionError("No token in mail: " + mails.get(mails.size() - 1).body());
        return m.group(1);
    }
}

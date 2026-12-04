package com.kyro.notification;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

@Slf4j
@Configuration
public class MailConfig {

    @Bean
    @ConditionalOnMissingBean(Mailer.class)
    public Mailer mailer(ObjectProvider<JavaMailSender> sender, @Value("${spring.mail.host:}") String host,
                         @Value("${kyro.mail-from:}") String from) {
        if (host == null || host.isBlank()) {
            log.warn("SMTP_HOST not set: emails are written to the log instead of being sent (dev mode).");
            return (to, subject, body) -> log.info("[dev-mail] to={} subject=\"{}\"\n{}", to, subject, body);
        }
        JavaMailSender js = sender.getObject();
        return (to, subject, body) -> {
            SimpleMailMessage m = new SimpleMailMessage();
            if (from != null && !from.isBlank()) m.setFrom(from);
            m.setTo(to);
            m.setSubject(subject);
            m.setText(body);
            js.send(m);
        };
    }
}

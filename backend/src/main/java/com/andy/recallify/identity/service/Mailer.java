package com.andy.recallify.identity.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
public class Mailer {
    private final JavaMailSender mailSender;
    private final String from;

    /** MAIL_FROM is the verified sender. Unset, it is the SMTP login, which is the address itself on Gmail. */
    public Mailer(JavaMailSender mailSender,
                  @Value("${MAIL_FROM:}") String from,
                  @Value("${SPRING_MAIL_USERNAME}") String username) {
        this.mailSender = mailSender;
        this.from = from.isBlank() ? username : from;
    }

    @Async("taskExecutor")
    public void send(String to, String subject, String text) {
        var msg = new SimpleMailMessage();
        if (!from.isBlank()) msg.setFrom(from);
        msg.setTo(to);
        msg.setSubject(subject);
        msg.setText(text);
        mailSender.send(msg);
    }
}

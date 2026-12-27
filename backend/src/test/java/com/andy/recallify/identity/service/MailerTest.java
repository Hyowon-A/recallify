package com.andy.recallify.identity.service;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class MailerTest {
    @Test
    void sendsFromTheConfiguredAddressOrTheSmtpLogin() {
        assertThat(senderFor("noreply@example.com", "login@smtp.example")).isEqualTo("noreply@example.com");
        assertThat(senderFor("", "me@example.com")).isEqualTo("me@example.com");
        assertThat(senderFor("", "")).isNull();
    }

    private static String senderFor(String from, String username) {
        var smtp = mock(JavaMailSender.class);
        new Mailer(smtp, from, username).send("to@example.com", "Subject", "Text");
        var sent = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(smtp).send(sent.capture());
        return sent.getValue().getFrom();
    }
}

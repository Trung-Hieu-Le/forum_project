package com.forum.shared.mail;

import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Sends mail on a virtual thread so a slow or failing SMTP server never delays (or reveals anything about)
 * the HTTP request that triggered it, and only after the surrounding transaction (if any) has committed. Failures cannot reach the caller any more, so they are logged here.
 * Owns its executor instead of exposing an {@code Executor} bean, which would switch off Spring Boot's
 * auto-configured {@code applicationTaskExecutor}.
 */
@Component
@ConditionalOnProperty(name = "spring.mail.host")
public class MailDispatcher {

    private static final Logger log = LoggerFactory.getLogger(MailDispatcher.class);

    private final JavaMailSender mailSender;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public MailDispatcher(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    public void send(String from, String to, String subject, String text) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(to);
        message.setSubject(subject);
        message.setText(text);
        // Inside a transaction the mail waits for the commit: a rollback must not send a link to a token that
        // was never stored, and the recipient must not be able to click it before the row is visible.
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    executor.execute(() -> deliver(message));
                }
            });
            return;
        }
        executor.execute(() -> deliver(message));
    }

    private void deliver(SimpleMailMessage message) {
        try {
            mailSender.send(message);
        } catch (RuntimeException e) {
            log.error("Could not send mail with subject '{}'", message.getSubject(), e);
        }
    }

    /** Lets in-flight mails finish (close() waits for submitted tasks) before the context goes away. */
    @PreDestroy
    void shutdown() {
        executor.close();
    }
}

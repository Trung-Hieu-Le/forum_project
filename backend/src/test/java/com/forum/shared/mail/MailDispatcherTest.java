package com.forum.shared.mail;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

class MailDispatcherTest {

    private final JavaMailSender sender = mock(JavaMailSender.class);
    private final MailDispatcher dispatcher = new MailDispatcher(sender);

    @AfterEach
    void tearDown() {
        dispatcher.shutdown();
    }

    @Test
    void deliversTheMessageWithTheGivenFieldsOnAnotherThread() {
        Thread caller = Thread.currentThread();
        Thread[] holder = new Thread[1];
        doAnswer(inv -> { holder[0] = Thread.currentThread(); return null; })
            .when(sender).send(any(SimpleMailMessage.class));

        dispatcher.send("from@x.io", "to@x.io", "Hello", "Body");

        ArgumentCaptor<SimpleMailMessage> message = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender, timeout(2000)).send(message.capture());
        assertThat(message.getValue().getFrom()).isEqualTo("from@x.io");
        assertThat(message.getValue().getTo()).containsExactly("to@x.io");
        assertThat(message.getValue().getSubject()).isEqualTo("Hello");
        assertThat(message.getValue().getText()).isEqualTo("Body");
        assertThat(holder[0]).isNotSameAs(caller);
        assertThat(holder[0].isVirtual()).isTrue();
    }

    @Test
    void sendReturnsWithoutWaitingForASlowSmtpServer() throws InterruptedException {
        CountDownLatch release = new CountDownLatch(1);
        CountDownLatch started = new CountDownLatch(1);
        doAnswer(inv -> { started.countDown(); release.await(5, TimeUnit.SECONDS); return null; })
            .when(sender).send(any(SimpleMailMessage.class));

        long begin = System.nanoTime();
        dispatcher.send("a@x.io", "b@x.io", "s", "t");
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - begin);

        assertThat(started.await(2, TimeUnit.SECONDS)).isTrue();   // the send really is in progress
        assertThat(elapsedMs).isLessThan(1000);                    // yet the caller was not held up
        release.countDown();
    }

    @Test
    void aFailingSmtpServerNeverReachesTheCallerAndDoesNotStopLaterMails() {
        doThrow(new MailSendException("smtp down")).doNothing()
            .when(sender).send(any(SimpleMailMessage.class));

        assertThatCode(() -> dispatcher.send("a@x.io", "b@x.io", "first", "t")).doesNotThrowAnyException();
        dispatcher.send("a@x.io", "b@x.io", "second", "t");

        verify(sender, timeout(2000).times(2)).send(any(SimpleMailMessage.class));
    }

    @Test
    void insideATransactionTheMailIsSentOnlyAfterCommit() {
        TransactionSynchronizationManager.initSynchronization();
        try {
            dispatcher.send("a@x.io", "b@x.io", "s", "t");
            verify(sender, after(300).never()).send(any(SimpleMailMessage.class));

            TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        verify(sender, timeout(2000)).send(any(SimpleMailMessage.class));
    }

    @Test
    void aRolledBackTransactionSendsNothing() {
        TransactionSynchronizationManager.initSynchronization();
        try {
            dispatcher.send("a@x.io", "b@x.io", "s", "t");
            TransactionSynchronizationManager.getSynchronizations()
                .forEach(sync -> sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }

        verify(sender, after(300).never()).send(any(SimpleMailMessage.class));
    }
}

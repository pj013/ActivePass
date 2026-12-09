package com.example.app.email;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.net.ServerSocket;
import java.net.Socket;
import java.time.Duration;
import java.util.List;
import java.util.Properties;

import org.junit.jupiter.api.Test;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/**
 * External system 2 (Mailjet SMTP): a mail server that accepts the connection but never answers
 * must fail fast with a MailException instead of hanging the request thread forever.
 * application.properties sets the same mail.smtp.*timeout properties (5s connect, 10s read/write).
 */
class SmtpTimeoutTest {
    @Test
    void unresponsiveSmtpServer_failsWithinTheConfiguredTimeout() throws Exception {
        try (ServerSocket silentServer = new ServerSocket(0)) {
            Thread acceptor = new Thread(() -> {
                try (Socket ignored = silentServer.accept()) {
                    Thread.sleep(30_000); // accept, then never send the SMTP greeting
                } catch (Exception ignoredException) {
                    // test finished
                }
            });
            acceptor.setDaemon(true);
            acceptor.start();

            JavaMailSenderImpl mailSender = new JavaMailSenderImpl();
            mailSender.setHost("127.0.0.1");
            mailSender.setPort(silentServer.getLocalPort());
            Properties props = new Properties();
            props.put("mail.smtp.connectiontimeout", "1000");
            props.put("mail.smtp.timeout", "1000");
            props.put("mail.smtp.writetimeout", "1000");
            mailSender.setJavaMailProperties(props);
            SmtpEmailSender sender = new SmtpEmailSender(mailSender, "events@activepass.test", "ActivePass");
            EmailMessage message = new EmailMessage("student@test.com", null, "Ticket", "Hi", null, List.of());

            assertTimeoutPreemptively(Duration.ofSeconds(10),
                    () -> assertThrows(MailException.class, () -> sender.send(message)));
        }
    }
}

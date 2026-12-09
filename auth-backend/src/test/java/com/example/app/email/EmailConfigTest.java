package com.example.app.email;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.mail.MailSenderAutoConfiguration;
import org.springframework.boot.autoconfigure.task.TaskExecutionAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class EmailConfigTest {
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(MailSenderAutoConfiguration.class,
                    TaskExecutionAutoConfiguration.class))
            .withUserConfiguration(EmailConfig.class, EmailDispatcher.class, NotificationService.class,
                    EmailTemplates.class, QrCodeGenerator.class)
            .withPropertyValues("app.mail.from=events@activepass.test", "app.frontend-url=http://localhost:5173");

    @Test
    void prefersBrevoWhenAnApiKeyIsConfigured() {
        runner.withPropertyValues("app.brevo.api-key=xkeysib-test", "spring.mail.host=smtp.example.com")
                .run(context -> assertThat(context.getBean(EmailSender.class)).isInstanceOf(BrevoEmailSender.class));
    }

    @Test
    void fallsBackToSmtp() {
        runner.withPropertyValues("spring.mail.host=smtp.example.com")
                .run(context -> assertThat(context.getBean(EmailSender.class)).isInstanceOf(SmtpEmailSender.class));
    }

    @Test
    void onlyLogsWhenNothingIsConfigured() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(EmailSender.class)).isInstanceOf(EmailConfig.LoggingEmailSender.class);
            assertThat(context.getBean(NotificationService.class)).isNotNull();
        });
    }
}

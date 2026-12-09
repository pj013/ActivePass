package com.example.app.email;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import java.util.Base64;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class BrevoEmailSenderTest {
    private static final String URL = "https://api.brevo.test/v3/smtp/email";

    @Test
    void postsTransactionalEmailWithBase64Attachment() {
        RestClient.Builder builder = RestClient.builder().baseUrl(URL).defaultHeader("api-key", "test-key");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        BrevoEmailSender sender = new BrevoEmailSender(builder.build(), "events@activepass.test", "ActivePass");
        byte[] png = {1, 2, 3};

        server.expect(requestTo(URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("api-key", "test-key"))
                .andExpect(jsonPath("$.sender.email").value("events@activepass.test"))
                .andExpect(jsonPath("$.sender.name").value("ActivePass"))
                .andExpect(jsonPath("$.to[0].email").value("sam@example.com"))
                .andExpect(jsonPath("$.to[0].name").value("Sam"))
                .andExpect(jsonPath("$.subject").value("Your ticket"))
                .andExpect(jsonPath("$.htmlContent").value("<p>Hi</p>"))
                .andExpect(jsonPath("$.textContent").value("Hi"))
                .andExpect(jsonPath("$.attachment[0].name").value("activepass-ticket.png"))
                .andExpect(jsonPath("$.attachment[0].content").value(Base64.getEncoder().encodeToString(png)))
                .andRespond(withStatus(HttpStatus.CREATED));

        sender.send(new EmailMessage("sam@example.com", "Sam", "Your ticket", "Hi", "<p>Hi</p>",
                List.of(new EmailMessage.Attachment(null, "activepass-ticket.png", "image/png", png))));

        server.verify();
    }

    @Test
    void reportsBrevoErrors() {
        RestClient.Builder builder = RestClient.builder().baseUrl(URL);
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        BrevoEmailSender sender = new BrevoEmailSender(builder.build(), "events@activepass.test", "ActivePass");
        server.expect(requestTo(URL)).andRespond(withBadRequest().body("{\"code\":\"invalid_parameter\"}"));

        assertThrows(EmailDeliveryException.class, () -> sender.send(
                new EmailMessage("sam@example.com", null, "Hi", "Hi", null, List.of())));
    }
}

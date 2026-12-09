package com.example.app.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailSendException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.app.email.EmailDeliveryException;
import com.example.app.email.EmailSender;
import com.example.app.email.EmailTemplates;
import com.example.app.model.PasswordResetToken;
import com.example.app.model.User;
import com.example.app.repository.PasswordResetTokenRepository;
import com.example.app.repository.UserRepository;

@Service
public class PasswordResetService {
    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);

    public enum ResetResult { SUCCESS, INVALID_TOKEN, SAME_PASSWORD }

    private final UserRepository users;
    private final PasswordResetTokenRepository tokens;
    private final PasswordEncoder encoder;
    private final EmailSender emailSender;
    private final EmailTemplates templates;
    private final SecureRandom secureRandom = new SecureRandom();
    private final String frontendUrl;
    private final long tokenLifetimeMinutes;

    public PasswordResetService(UserRepository users, PasswordResetTokenRepository tokens,
            PasswordEncoder encoder, EmailSender emailSender, EmailTemplates templates,
            @Value("${app.frontend-url}") String frontendUrl,
            @Value("${app.password-reset-token-minutes:15}") long tokenLifetimeMinutes) {
        this.users = users;
        this.tokens = tokens;
        this.encoder = encoder;
        this.emailSender = emailSender;
        this.templates = templates;
        this.frontendUrl = frontendUrl.replaceAll("/+$", "");
        if (tokenLifetimeMinutes <= 0) {
            throw new IllegalArgumentException("Password reset token lifetime must be positive");
        }
        this.tokenLifetimeMinutes = tokenLifetimeMinutes;
    }

    @Transactional
    public void requestReset(String email) {
        if (!emailSender.isConfigured()) {
            throw new MailSendException(
                    "No email provider is configured; set BREVO_API_KEY (or MAIL_HOST) to enable password reset emails");
        }

        Optional<User> user = users.findByEmailIgnoreCase(email.trim());
        if (user.isEmpty() || !user.get().isEnabled()) {
            // Logged for the server operator only; the HTTP response stays the same either way.
            log.info("Password reset requested for {}, but no active account uses that email; no email sent",
                    email.trim());
            return;
        }

        byte[] randomToken = new byte[32];
        secureRandom.nextBytes(randomToken);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(randomToken);
        String tokenHash = hash(rawToken);
        User account = user.get();

        tokens.deleteByUser(account);
        tokens.save(new PasswordResetToken(tokenHash, account,
                Instant.now().plus(tokenLifetimeMinutes, ChronoUnit.MINUTES)));

        String resetUrl = frontendUrl + "/reset-password?token=" + rawToken;
        try {
            // Sent inside the transaction: if delivery fails, the new token is rolled back too.
            emailSender.send(templates.passwordReset(account, resetUrl, tokenLifetimeMinutes));
            log.info("Password reset email sent to {} via {}", account.getEmail(), emailSender.name());
        } catch (EmailDeliveryException e) {
            throw new MailSendException("Password reset email could not be sent via " + emailSender.name(), e);
        }
    }

    @Transactional
    public void invalidateTokens(User user) {
        tokens.deleteByUser(user);
    }

    @Transactional
    public ResetResult resetPassword(String rawToken, String newPassword) {
        PasswordResetToken resetToken = tokens.findByTokenHash(hash(rawToken)).orElse(null);
        if (resetToken == null) return ResetResult.INVALID_TOKEN;
        if (!resetToken.getExpiresAt().isAfter(Instant.now())) {
            tokens.delete(resetToken);
            return ResetResult.INVALID_TOKEN;
        }

        User user = resetToken.getUser();
        if (encoder.matches(newPassword, user.getPassword())) return ResetResult.SAME_PASSWORD;
        user.setPassword(encoder.encode(newPassword));
        users.save(user);
        tokens.delete(resetToken);
        return ResetResult.SUCCESS;
    }

    private String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }
}

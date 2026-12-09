package com.example.app.controller;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import com.example.app.config.SecurityConfig;
import com.example.app.model.Role;
import com.example.app.model.User;
import com.example.app.repository.UserRepository;
import com.example.app.service.PasswordResetService;

/** Account feature (profile, password change, password reset) through the real security chain. */
@WebMvcTest(AuthController.class)
@Import(SecurityConfig.class)
class AuthControllerWebTest {
    @Autowired private MockMvc mvc;
    @Autowired private PasswordEncoder encoder;
    @MockBean private UserRepository users;
    @MockBean private PasswordResetService passwordResets;

    @Test
    void forgotPassword_emailProviderDown_returns202AndDoesNotLeakTheFailure() throws Exception {
        doThrow(new MailSendException("Mailjet: connection timed out"))
                .when(passwordResets).requestReset("student@test.com");

        mvc.perform(post("/api/auth/forgot-password").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"student@test.com\"}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.message")
                        .value("If an account exists for that email, a password reset link will be sent."));
    }

    @Test
    void forgotPassword_invalidEmail_returns400() throws Exception {
        mvc.perform(post("/api/auth/forgot-password").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"not-an-email\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.email").value("Enter a valid email address"));
        verify(passwordResets, never()).requestReset(anyString());
    }

    @Test
    void me_notLoggedIn_returns401() throws Exception {
        mvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "student@test.com", roles = "STUDENT")
    void me_returnsDtoWithoutPasswordHash() throws Exception {
        User user = new User("Test Student", "student@test.com", encoder.encode("Student123!"), Role.STUDENT);
        when(users.findByEmailIgnoreCase("student@test.com")).thenReturn(Optional.of(user));

        mvc.perform(get("/api/auth/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("student@test.com"))
                .andExpect(jsonPath("$.role").value("STUDENT"))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    @WithMockUser(username = "student@test.com", roles = "STUDENT")
    void changePassword_wrongCurrentPassword_returns400NotLogout401() throws Exception {
        User user = new User("Test Student", "student@test.com", encoder.encode("Student123!"), Role.STUDENT);
        when(users.findByEmailIgnoreCase("student@test.com")).thenReturn(Optional.of(user));

        mvc.perform(post("/api/auth/change-password").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"wrong-pass\",\"newPassword\":\"NewPass123!\","
                                + "\"confirmPassword\":\"NewPass123!\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Current password is incorrect"));
    }

    @Test
    void register_asAdministrator_returns403() throws Exception {
        mvc.perform(post("/api/auth/register").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Mallory\",\"email\":\"mallory@test.com\","
                                + "\"password\":\"Password123!\",\"role\":\"ADMINISTRATOR\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("This role cannot be selected during registration"));
    }
}

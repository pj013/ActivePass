package com.example.app.controller;

import com.example.app.dto.CalendarConnectionStatus;
import com.example.app.service.GoogleCalendarConnectionService;
import com.example.app.service.GoogleCalendarException;
import com.example.app.service.GoogleOAuthUser;
import java.net.URI;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class GoogleCalendarController {
    private static final Logger logger = LoggerFactory.getLogger(GoogleCalendarController.class);
    private final GoogleCalendarConnectionService connections;

    public GoogleCalendarController(GoogleCalendarConnectionService connections) {
        this.connections = connections;
    }

    @GetMapping("/student/calendar/status")
    @PreAuthorize("hasRole('STUDENT')")
    public CalendarConnectionStatus status(Authentication auth) {
        return connections.status(auth.getName());
    }

    @GetMapping("/student/calendar/connect")
    @PreAuthorize("hasRole('STUDENT')")
    public ResponseEntity<Void> connect(Authentication auth) {
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(connections.authorizationUrl(auth.getName())))
                .build();
    }

    @GetMapping("/calendar/google/callback")
    public ResponseEntity<Void> callback(
            @RequestParam(required = false) String code,
            @RequestParam(required = false) String state,
            @RequestParam(required = false) String error) {
        String result;
        if (error != null) {
            connections.discardState(state);
            result = "denied";
        } else {
            try {
                GoogleOAuthUser oauthUser = connections.consumeState(state);
                connections.completeAuthorization(oauthUser, code);
                result = "connected";
            } catch (ResponseStatusException | GoogleCalendarException ex) {
                logger.warn("Google Calendar authorization failed: {}", ex.getMessage());
                result = "error";
            }
        }
        return ResponseEntity.status(HttpStatus.SEE_OTHER)
                .location(URI.create("/student/registrations?calendar=" + result))
                .build();
    }
}

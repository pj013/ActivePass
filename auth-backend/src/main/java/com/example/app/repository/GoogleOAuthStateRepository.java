package com.example.app.repository;

import com.example.app.model.GoogleOAuthState;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GoogleOAuthStateRepository extends JpaRepository<GoogleOAuthState, Long> {
    Optional<GoogleOAuthState> findByStateHash(String stateHash);
    long deleteByExpiresAtBefore(LocalDateTime cutoff);
}

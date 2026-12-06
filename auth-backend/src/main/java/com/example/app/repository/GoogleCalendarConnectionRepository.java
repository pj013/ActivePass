package com.example.app.repository;

import com.example.app.model.GoogleCalendarConnection;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GoogleCalendarConnectionRepository extends JpaRepository<GoogleCalendarConnection, Long> {
    Optional<GoogleCalendarConnection> findByUser_Id(Long userId);
}

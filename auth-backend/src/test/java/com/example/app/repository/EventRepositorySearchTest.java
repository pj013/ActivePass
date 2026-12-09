package com.example.app.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.TestPropertySource;

import com.example.app.model.Event;
import com.example.app.model.EventStatus;
import com.example.app.model.Role;
import com.example.app.model.User;

/** Runs the paged browse query against a real (in-memory H2) database. */
@DataJpaTest
@TestPropertySource(properties = {"DB_URL=jdbc:h2:mem:activepass", "DB_USERNAME=sa", "DB_PASSWORD="})
class EventRepositorySearchTest {
    private static final LocalDateTime NO_DATE = LocalDateTime.of(1970, 1, 1, 0, 0);

    @Autowired private EventRepository events;
    @Autowired private TestEntityManager em;

    private User organizer;

    @BeforeEach
    void seed() {
        organizer = em.persist(new User("Olivia Organizer", "olivia@test.com", "hash", Role.ORGANIZER));
        User other = em.persist(new User("Ben Builder", "ben@test.com", "hash", Role.ORGANIZER));
        for (int i = 1; i <= 25; i++) {
            approved("Workshop " + i, "Tech", organizer, LocalDateTime.of(2030, 1, 1, 9, 0).plusDays(i));
        }
        approved("Beach cleanup", "Volunteering", other, LocalDateTime.of(2030, 3, 15, 8, 0));
        Event pending = new Event("Secret pending", "d", "Tech", "Lab", LocalDateTime.of(2030, 1, 5, 9, 0),
                LocalDateTime.of(2030, 1, 5, 10, 0), 10, BigDecimal.ONE, null, organizer);
        em.persist(pending);
        Event archived = approved("Archived talk", "Tech", organizer, LocalDateTime.of(2030, 1, 6, 9, 0));
        archived.archive();
        em.flush();
    }

    @Test
    void pagesApprovedEventsInStartOrder() {
        Page<Event> first = search("", "", "", null, 0, 10);
        Page<Event> last = search("", "", "", null, 2, 10);

        assertThat(first.getTotalElements()).isEqualTo(26); // 25 workshops + beach cleanup; not pending/archived
        assertThat(first.getTotalPages()).isEqualTo(3);
        assertThat(first.getContent()).hasSize(10);
        assertThat(first.getContent().get(0).getTitle()).isEqualTo("Workshop 1");
        assertThat(last.getContent()).hasSize(6);
        assertThat(last.getContent()).extracting(Event::getTitle).contains("Beach cleanup");
    }

    @Test
    void filtersByKeywordCategoryOrganizerAndDate() {
        assertThat(search("%cleanup%", "", "", null, 0, 10).getContent())
                .extracting(Event::getTitle).containsExactly("Beach cleanup");
        assertThat(search("", "%volunteer%", "", null, 0, 10).getTotalElements()).isEqualTo(1);
        assertThat(search("", "", "%olivia%", null, 0, 50).getTotalElements()).isEqualTo(25);
        assertThat(search("", "", "", LocalDateTime.of(2030, 3, 15, 0, 0), 0, 10).getContent())
                .extracting(Event::getTitle).containsExactly("Beach cleanup");
    }

    private Page<Event> search(String keyword, String category, String organizerName, LocalDateTime day,
            int page, int size) {
        LocalDateTime start = day == null ? NO_DATE : day;
        return events.search(EventStatus.APPROVED, keyword, category, organizerName, day != null,
                start, start.plusDays(1), PageRequest.of(page, size));
    }

    private Event approved(String title, String category, User owner, LocalDateTime start) {
        Event event = new Event(title, "Details for " + title, category, "Main hall", start, start.plusHours(2),
                30, BigDecimal.ONE, null, owner);
        event.setStatus(EventStatus.APPROVED);
        return em.persist(event);
    }
}

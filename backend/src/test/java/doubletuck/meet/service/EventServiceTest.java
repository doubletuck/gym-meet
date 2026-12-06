package doubletuck.meet.service;

import doubletuck.meet.domain.AgeCategory;
import doubletuck.meet.domain.Discipline;
import doubletuck.meet.domain.EventLevel;
import doubletuck.meet.domain.TestDivisions;
import doubletuck.meet.dto.EventRequest;
import doubletuck.meet.dto.EventResponse;
import doubletuck.meet.exception.ConflictException;
import doubletuck.meet.repository.EventDivisionRepository;
import doubletuck.meet.repository.EventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@ActiveProfiles("test")
class EventServiceTest {

    @Autowired
    private EventRepository eventRepository;

    @Autowired
    private EventDivisionRepository divisionRepository;

    private EventService eventService;

    @BeforeEach
    void setUp() {
        eventService = new EventService(eventRepository, divisionRepository);
    }

    @Test
    void testCreate_SavesTheEventsOwnFields() {
        EventResponse created = eventService.create(request("2026-european-championships", "2026 European Championships"));

        assertNotNull(created.id());
        assertEquals("2026-european-championships", created.slug());
        assertEquals("Euros 2026", created.shortName());
        assertEquals(EventLevel.CONTINENTAL_CHAMPIONSHIPS, created.level());
    }

    @Test
    void testCreate_DuplicateSlug_Conflict() {
        eventService.create(request("2026-european-championships", "2026 European Championships"));

        assertThrows(ConflictException.class,
                () -> eventService.create(request("2026-european-championships", "Another title")));
    }

    @Test
    void testCreate_DuplicateTitleAndStartDate_Conflict() {
        eventService.create(request("2026-european-championships", "2026 European Championships"));

        assertThrows(ConflictException.class,
                () -> eventService.create(request("2026-euros", "2026 European Championships")));
    }

    @Test
    void testUpdate_ChangesTheEvent() {
        EventResponse created = eventService.create(request("2026-european-championships", "2026 European Championships"));

        EventResponse updated = eventService.update(created.id(), request("2026-euros", "2026 Euros")).orElseThrow();

        assertEquals("2026-euros", updated.slug());
        assertEquals("2026 Euros", updated.title());
    }

    @Test
    void testDelete_WithoutDivisions_Deleted() {
        EventResponse created = eventService.create(request("2026-european-championships", "2026 European Championships"));

        assertTrue(eventService.deleteById(created.id()));
        assertTrue(eventRepository.findById(created.id()).isEmpty());
    }

    @Test
    void testDelete_WithADivision_Conflict() {
        EventResponse created = eventService.create(request("2026-european-championships", "2026 European Championships"));
        divisionRepository.save(TestDivisions.of(eventRepository.findById(created.id()).orElseThrow(), Discipline.WAG,
                AgeCategory.SR));

        assertThrows(ConflictException.class, () -> eventService.deleteById(created.id()));
    }

    @Test
    void testDelete_Unknown_False() {
        assertFalse(eventService.deleteById(999L));
    }

    private static EventRequest request(String slug, String title) {
        return new EventRequest(slug, title, "Euros 2026", LocalDate.of(2026, 8, 10), LocalDate.of(2026, 8, 16),
                "Leipzig", "GER", null, null, EventLevel.CONTINENTAL_CHAMPIONSHIPS);
    }
}

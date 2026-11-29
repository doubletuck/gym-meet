package doubletuck.meet.dto;

import doubletuck.meet.domain.Discipline;
import doubletuck.meet.dto.AthleteResponse.EntryEvent;
import org.jspecify.annotations.Nullable;

import java.util.List;

/**
 * An athlete in search results.
 *
 * @param noc         the country of their most recent entry; null when they have none
 * @param otherNocs   the other countries they have entered for, most recent first: a change of
 *                    federation, or competing as a neutral athlete
 * @param latestEvent the meet of their most recent entry; null when they have none
 */
public record AthleteSummaryResponse(
        Long id,
        String surname,
        String givenName,
        Discipline discipline,
        @Nullable Short birthYear,
        @Nullable String noc,
        List<String> otherNocs,
        @Nullable EntryEvent latestEvent) {
}

package doubletuck.meet.importer;

import doubletuck.meet.domain.DivisionEntrant;
import doubletuck.meet.domain.RankBasis;
import doubletuck.meet.domain.TeamResultScore;
import doubletuck.meet.dto.CompetitionResultsResponse;
import doubletuck.meet.dto.CompetitionResultsResponse.TeamRow;
import doubletuck.meet.dto.EventDetailResponse.Participation;
import doubletuck.meet.repository.CompetitionRepository;
import doubletuck.meet.repository.DivisionEntrantRepository;
import doubletuck.meet.repository.RankingRepository;
import doubletuck.meet.repository.ScoreRepository;
import doubletuck.meet.repository.TeamResultRepository;
import doubletuck.meet.repository.TeamResultScoreRepository;
import doubletuck.meet.service.CompetitionResultsService;
import doubletuck.meet.service.CompetitionService;
import doubletuck.meet.service.EventOutcomes;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.net.URISyntaxException;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The 2026 American Cup (mixed-teams.md §8.2), from the real files: a mixed team final in three rounds whose
 * roster names each team's members, three of whom never competed.
 */
@DataJpaTest
@ActiveProfiles("test")
@Import({ EventImporter.class, EntrantImporter.class, ScoreImporter.class, RankingImporter.class, FormatChecker.class,
        JudgeImporter.class, ResultReconciler.class, AthleteMatcher.class, CompetitionService.class, ImportLog.class,
        CompetitionResultsService.class })
class AmericanCupImportTest {

    @Autowired
    private EventImporter eventImporter;

    @Autowired
    private DivisionEntrantRepository entrantRepository;

    @Autowired
    private TeamResultRepository teamResultRepository;

    @Autowired
    private TeamResultScoreRepository teamResultScoreRepository;

    @Autowired
    private CompetitionRepository competitionRepository;

    @Autowired
    private RankingRepository rankingRepository;

    @Autowired
    private ScoreRepository scoreRepository;

    @Autowired
    private CompetitionResultsService competitionResultsService;

    @Test
    void testImport_RosterNamesTheMembers_ThoseWhoNeverCompetedIncluded() {
        ImportReport report = eventImporter.importManifest(fixture(), false);

        assertEquals(List.of(), report.getWarnings());
        List<DivisionEntrant> entrants = entrantRepository.findAll();
        assertEquals(43, entrants.size());
        assertTrue(entrants.stream().allMatch(entrant -> entrant.getTeam() != null
                && entrant.getTeam().getName().equals(entrant.getNoc())));

        Set<String> contributors = teamResultScoreRepository.findAll().stream()
                .map(TeamResultScore::getScore)
                .map(score -> score.getEntrant().getBibNumber())
                .collect(Collectors.toSet());
        assertEquals(40, contributors.size());
        // PAES and WEISBERG (BRA) and ANDREW (PHI): their teams went out in round 1
        assertEquals(List.of("BRA 201", "BRA 206", "PHI 803"), entrants.stream()
                .filter(entrant -> !contributors.contains(entrant.getBibNumber()))
                .map(entrant -> entrant.getTeam().getName() + " " + entrant.getBibNumber())
                .sorted()
                .toList());
    }

    @Test
    void testImport_TeamsMarkedQ_GoOnToTheFollowingRound() {
        eventImporter.importManifest(fixture(), false);

        assertEquals(10, teamResultRepository.findAll().stream()
                .filter(result -> result.getNextCompetition() != null)
                .peek(result -> assertEquals(
                        result.getRanking().getCompetitions().iterator().next().getRound() + 1,
                        result.getNextCompetition().getRound()))
                .count());
    }

    @Test
    void testFindResults_MembersWhoDidNotCompete_AfterThoseWhoDid() {
        eventImporter.importManifest(fixture(), false);
        CompetitionResultsResponse round1 = results(1);

        TeamRow brazil = round1.teams().stream().filter(row -> row.team().equals("BRA")).findFirst().orElseThrow();
        assertEquals(6, brazil.members().size());
        assertTrue(brazil.members().subList(0, 4).stream().noneMatch(member -> member.scores().isEmpty()));
        assertEquals(List.of("Paes", "Weisberg"), brazil.members().subList(4, 6).stream()
                .filter(member -> member.scores().isEmpty())
                .map(member -> member.athlete().surname())
                .toList());
    }

    @Test
    void testFindResults_RoundsWithNoStoredName_HaveNoStage() {
        eventImporter.importManifest(fixture(), false);
        CompetitionResultsResponse last = results(3);

        assertNull(last.competition().stage());
        assertEquals(RankBasis.PRINTED, last.teamRankBasis());
        assertEquals(List.of("GBR 2 null", "MEX 2 null", "BRA 1 null", "PHI 1 null"), last.teams().stream().skip(4)
                .map(row -> row.team() + " " + row.round() + " " + row.stage())
                .toList());
    }

    @Test
    void testParticipation_CountsContributorsNotEveryMember() {
        eventImporter.importManifest(fixture(), false);
        EventOutcomes outcomes = new EventOutcomes(competitionRepository.findAll(), rankingRepository.findAll(),
                scoreRepository.findAll(), teamResultRepository.findAll(), List.of(), List.of());

        assertEquals(new Participation(40, 8, 8, 72),
                outcomes.division(competitionRepository.findAll(), rankingRepository.findAll(), List.of()));
    }

    private CompetitionResultsResponse results(int round) {
        return competitionResultsService.findResults(competitionRepository.findAll().stream()
                .filter(competition -> competition.getRound() == round)
                .findFirst().orElseThrow().getId()).orElseThrow();
    }

    private Path fixture() {
        try {
            return Path.of(getClass().getResource("/import/american/2026-AMERICAN-CUP-MIX-SR-IMPORT.json").toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }
}

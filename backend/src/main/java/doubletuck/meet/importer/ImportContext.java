package doubletuck.meet.importer;

import doubletuck.meet.domain.AgeCategory;
import doubletuck.meet.domain.AllAroundResult;
import doubletuck.meet.domain.Apparatus;
import doubletuck.meet.domain.ApparatusResult;
import doubletuck.meet.domain.Competition;
import doubletuck.meet.domain.CompetitionType;
import doubletuck.meet.domain.Discipline;
import doubletuck.meet.domain.Event;
import doubletuck.meet.domain.EventDivision;
import doubletuck.meet.domain.DivisionEntrant;
import doubletuck.meet.domain.QualificationResult;
import doubletuck.meet.domain.Medal;
import doubletuck.meet.domain.RankBasis;
import doubletuck.meet.domain.RankStatus;
import doubletuck.meet.domain.Ranking;
import doubletuck.meet.domain.RankingPurpose;
import doubletuck.meet.domain.RankingType;
import doubletuck.meet.domain.Score;
import doubletuck.meet.domain.Team;
import doubletuck.meet.domain.TeamResult;
import doubletuck.meet.domain.TeamScoreRole;
import doubletuck.meet.repository.CompetitionRepository;
import doubletuck.meet.repository.DivisionEntrantRepository;
import doubletuck.meet.repository.RankingRepository;
import doubletuck.meet.repository.TeamRepository;
import doubletuck.meet.service.CompetitionService;
import lombok.Getter;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * State shared by the steps importing one manifest: the division (discipline + age category of an
 * event) being imported, and the entrants, competitions, rankings and results created so far.
 */
@Getter
class ImportContext {

    /**
     * @param discipline the apparatus's discipline in a mixed team's ranking (both have floor); null
     *                   elsewhere
     */
    record PublishedTeamTotal(TeamResult teamResult, Discipline discipline, Apparatus apparatus, double total,
            String location) {
    }

    /**
     * A score's placings as its SCORES row gives them, turned into apparatus rankings once all are read.
     * {@code rankStatus} is why {@code rank} is blank, where the row says (the optional {@code Rank Status}).
     * The two bases are null where the row states none.
     */
    /** @param medalsStated whether the file has a {@code Medal} column, so that a blank {@code medal} is none */
    record ScorePlacing(Score score, Integer rank, RankStatus rankStatus, RankBasis rankBasis,
            boolean medalsStated, Medal medal,
            Integer qualificationRank, RankBasis qualificationRankBasis, QualificationResult qualification,
            String location) {
    }

    private record CompetitionKey(CompetitionType type, Apparatus apparatus, Integer round, Integer part,
            Integer match) {
    }

    private record RankingKey(List<Competition> competitions, RankingType type, Apparatus apparatus,
            RankingPurpose purpose) {
    }

    private final Path directory;
    private final ImportManifest manifest;
    private final Event event;
    private final Discipline discipline;
    private final AgeCategory ageCategory;
    private final EventDivision division;
    private final ImportReport report;
    private final CompetitionService competitionService;
    private final CompetitionRepository competitionRepository;
    private final RankingRepository rankingRepository;
    private final TeamRepository teamRepository;
    private final DivisionEntrantRepository entrantRepository;

    // By bib: the division's entrants, or a mixed division's MAG and WAG entrants, whose bibs its files give
    private final Map<String, DivisionEntrant> entrantsByBib = new HashMap<>();
    // A mixed division's own entrants, by athlete id, created from the MAG and WAG entrants as their scores are used
    private final Map<Long, DivisionEntrant> mixedEntrants = new HashMap<>();
    // A mixed division's MAG and WAG divisions of the same event and age category
    private final List<EventDivision> siblingDivisions = new ArrayList<>();
    private final Map<CompetitionKey, Competition> competitions = new LinkedHashMap<>();
    private final Map<RankingKey, Ranking> rankings = new LinkedHashMap<>();
    private final Map<String, Team> teams = new HashMap<>();
    private final List<Score> scores = new ArrayList<>();
    private final List<ScorePlacing> scorePlacings = new ArrayList<>();
    // Team roles stated by the scores file (SCORES' Team Role column), by score
    private final Map<Score, TeamScoreRole> statedTeamRoles = new IdentityHashMap<>();
    // The team each score's gymnast was on, by name, where the scores file says (SCORES' Team column)
    private final Map<Score, String> statedTeams = new IdentityHashMap<>();
    // What a counting score added to its team's total where that isn't its routine score (SCORES' Counted Score)
    private final Map<Score, Double> statedCountedScores = new IdentityHashMap<>();
    private final List<TeamResult> teamResults = new ArrayList<>();
    private final List<AllAroundResult> allAroundResults = new ArrayList<>();
    // From the SUMMARY files only: a split competition's combined apparatus standings
    private final List<ApparatusResult> apparatusResults = new ArrayList<>();
    private final List<PublishedTeamTotal> publishedTeamTotals = new ArrayList<>();

    ImportContext(Path directory, ImportManifest manifest, EventDivision division, ImportReport report,
            CompetitionService competitionService, CompetitionRepository competitionRepository,
            RankingRepository rankingRepository, TeamRepository teamRepository,
            DivisionEntrantRepository entrantRepository) {
        this.directory = directory;
        this.manifest = manifest;
        this.event = division.getEvent();
        this.discipline = division.getDiscipline();
        this.ageCategory = division.getAgeCategory();
        this.division = division;
        this.report = report;
        this.competitionService = competitionService;
        this.competitionRepository = competitionRepository;
        this.rankingRepository = rankingRepository;
        this.teamRepository = teamRepository;
        this.entrantRepository = entrantRepository;
    }

    Path file(String name) {
        return directory.resolve(name);
    }

    /** Whether this is a mixed team's slice, whose gymnasts are the event's men and women. */
    boolean isMixed() {
        return discipline == Discipline.MIX;
    }

    DivisionEntrant entrant(CsvRow row) {
        String bib = row.requiredText("Bib");
        DivisionEntrant entrant = entrantsByBib.get(bib);
        if (entrant == null) {
            throw row.error("bib " + bib + (isMixed() && manifest.participants().isEmpty()
                    ? " is not a MAG or WAG entry of the event; import the MAG and WAG manifests first"
                    : " is not in the participants file"));
        }
        String noc = row.text("NOC Code");
        if (noc != null && !noc.equals(entrant.getNoc())) {
            report.warn(row.location() + ": NOC " + noc + " differs from bib " + bib + "'s entry NOC "
                    + entrant.getNoc());
        }
        return divisionEntrant(entrant);
    }

    /**
     * The athlete's entrant in this division. A mixed division has no entry list: its entrant is created
     * from the gymnast's MAG or WAG entrant the first time the mixed team uses one of their scores,
     * with the same bib, NOC and club.
     */
    DivisionEntrant divisionEntrant(DivisionEntrant entrant) {
        if (!isMixed() || entrant.getDivision().getId().equals(division.getId())) {
            return entrant;
        }
        return mixedEntrants.computeIfAbsent(entrant.getAthlete().getId(), athleteId -> {
            DivisionEntrant mixed = new DivisionEntrant();
            mixed.setDivision(division);
            mixed.setAthlete(entrant.getAthlete());
            mixed.setBibNumber(entrant.getBibNumber());
            mixed.setNoc(entrant.getNoc());
            mixed.setClub(entrant.getClub());
            mixed.setEntryStatus(entrant.getEntryStatus());
            report.count("entrants");
            return entrantRepository.save(mixed);
        });
    }

    /**
     * The competition a SCORES row was earned in, creating it the first time it's
     * seen. Scores are what establish a competition, its date and its published name.
     */
    Competition competitionForScores(CompetitionType type, Apparatus apparatus, Integer round, Integer part,
            Integer match, String name, LocalDate date, CsvRow row) {
        CompetitionKey key = new CompetitionKey(type, competitionApparatus(type, apparatus), round, part, match);
        Competition competition = competitions.get(key);
        if (competition == null) {
            competition = create(key, name, date);
        } else {
            if (!competition.getStartDate().equals(date)) {
                report.warn(row.location() + ": competition date " + date + " differs from "
                        + competition.getStartDate() + " already recorded for the " + describe(key) + " competition");
            }
            if (!Objects.equals(competition.getName(), name)) {
                report.warn(row.location() + ": competition name " + name + " differs from "
                        + competition.getName() + " already recorded for the " + describe(key) + " competition");
            }
        }
        return competition;
    }

    /**
     * The competitions whose routines a RANKING row ranks, named by its {@code Competition},
     * {@code Round}, {@code Part} and {@code Match}: one, except a mixed team's ranking of a C1 with no
     * routines of its own, which ranks the Competition I of its sibling MAG and WAG divisions (the same
     * event and age category), imported before it; a split competition's combined standings (part
     * blank), which rank all its parts; and the placings across matches held side by side (match
     * blank: the DTB Mixed Cup's gold and bronze finals). A competition must already exist from the scores.
     */
    List<Competition> competitionsForResults(CompetitionType type, Integer round, Integer part, Integer match,
            CsvRow row) {
        boolean ownC1 = competitions.keySet().stream().anyMatch(key -> key.type() == CompetitionType.C1);
        if (isMixed() && type == CompetitionType.C1 && !ownC1) {
            List<Competition> ranked = new ArrayList<>();
            for (Discipline other : List.of(Discipline.MAG, Discipline.WAG)) {
                ranked.add(siblingDivisions.stream()
                        .filter(sibling -> sibling.getDiscipline() == other)
                        .flatMap(sibling -> competitionRepository.findByDivision(sibling).stream())
                        .filter(competition -> competition.getType() == CompetitionType.C1
                                && competition.getApparatus() == null && competition.getPart() == null)
                        .findFirst()
                        .orElseThrow(() -> row.error("a mixed team's C1 ranking ranks the " + other
                                + " Competition I, which isn't imported; import the " + other + " manifest first")));
            }
            return ranked;
        }
        CompetitionKey key = new CompetitionKey(type, null, round, part, match);
        Competition competition = competitions.get(key);
        if (competition != null) {
            return List.of(competition);
        }
        if (part == null || match == null) {
            List<Competition> together = competitions.entrySet().stream()
                    .filter(entry -> entry.getKey().type() == type && entry.getKey().apparatus() == null
                            && Objects.equals(entry.getKey().round(), round)
                            && (part == null || part.equals(entry.getKey().part()))
                            && (match == null || match.equals(entry.getKey().match())))
                    .sorted(Comparator.comparing((Map.Entry<CompetitionKey, Competition> entry) ->
                                    Objects.requireNonNullElse(entry.getKey().part(), 0))
                            .thenComparing(entry -> Objects.requireNonNullElse(entry.getKey().match(), 0)))
                    .map(Map.Entry::getValue)
                    .toList();
            if (!together.isEmpty()) {
                return together;
            }
        }
        throw row.error("no scores were imported for the " + describe(key) + " competition this row ranks");
    }

    Ranking ranking(Competition competition, RankingType type, Apparatus apparatus, RankingPurpose purpose) {
        return ranking(List.of(competition), type, apparatus, purpose);
    }

    /**
     * The ranking of these competitions' routines of this type, apparatus and purpose,
     * creating it the first time it's needed.
     */
    Ranking ranking(List<Competition> ranked, RankingType type, Apparatus apparatus, RankingPurpose purpose) {
        return rankings.computeIfAbsent(new RankingKey(List.copyOf(ranked), type, apparatus, purpose), key -> {
            Ranking ranking = new Ranking();
            ranking.setDivision(division);
            ranking.setType(type);
            ranking.setApparatus(apparatus);
            ranking.setPurpose(purpose);
            ranking.getCompetitions().addAll(ranked);
            report.count("rankings");
            return rankingRepository.save(ranking);
        });
    }

    /**
     * The slice's team of that name, creating it the first time it's seen: a NOC's team is named by
     * its NOC, a second team of one NOC by the organiser ({@code CAN 1}, {@code CAN 2}).
     */
    Team team(String name, String noc) {
        return teams.computeIfAbsent(name, key -> {
            Team team = new Team();
            team.setDivision(division);
            team.setName(name);
            team.setNoc(noc);
            report.count("teams");
            return teamRepository.save(team);
        });
    }

    /**
     * The competitions a judge served on: normally one, but a Superior Jury role
     * (no apparatus) in a competition held per apparatus -- the apparatus finals --
     * presides over all of them, a judge with no round given in a competition held
     * in elimination rounds served every round, a judge with no match given in a competition held in
     * matches served every match, and a judge of a split competition served every part.
     * Empty when no scores were imported for it.
     */
    List<Competition> competitionsForJudge(CompetitionType type, Apparatus apparatus, Integer round,
            Integer match) {
        boolean everyApparatus = apparatus == null && isPerApparatus(type);
        return competitions.entrySet().stream()
                .filter(entry -> entry.getKey().type() == type
                        && (everyApparatus || entry.getKey().apparatus() == competitionApparatus(type, apparatus))
                        && (round == null || round.equals(entry.getKey().round()))
                        && (match == null || match.equals(entry.getKey().match())))
                .map(Map.Entry::getValue)
                .toList();
    }

    private boolean isPerApparatus(CompetitionType type) {
        return type == CompetitionType.C3 || (type == CompetitionType.C1 && division.isApparatusOnly());
    }

    private Apparatus competitionApparatus(CompetitionType type, Apparatus apparatus) {
        return isPerApparatus(type) ? apparatus : null;
    }

    private Competition create(CompetitionKey key, String name, LocalDate date) {
        Competition competition = new Competition();
        competition.setDivision(division);
        competition.setStartDate(date);
        competition.setEndDate(date);
        competition.setType(key.type());
        competition.setApparatus(key.apparatus());
        competition.setRound(key.round());
        competition.setPart(key.part());
        competition.setMatch(key.match());
        competition.setName(name);
        competition = competitionService.createCompetition(competition);
        competitions.put(key, competition);
        report.count("competitions");
        return competition;
    }

    private static String describe(CompetitionKey key) {
        return key.type() + (key.apparatus() != null ? " " + key.apparatus() : "")
                + (key.round() != null ? " round " + key.round() : "")
                + (key.part() != null ? " part " + key.part() : "")
                + (key.match() != null ? " match " + key.match() : "");
    }
}

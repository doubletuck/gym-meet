package doubletuck.meet.service;

import doubletuck.meet.domain.AllAroundResult;
import doubletuck.meet.domain.Apparatus;
import doubletuck.meet.domain.ApparatusResult;
import doubletuck.meet.domain.Athlete;
import doubletuck.meet.domain.AthleteNameVariant;
import doubletuck.meet.domain.Competition;
import doubletuck.meet.domain.Discipline;
import doubletuck.meet.domain.Event;
import doubletuck.meet.domain.DivisionEntrant;
import doubletuck.meet.domain.Ranking;
import doubletuck.meet.domain.Routine;
import doubletuck.meet.domain.Score;
import doubletuck.meet.domain.ScoreStatus;
import doubletuck.meet.domain.Team;
import doubletuck.meet.domain.TeamResult;
import doubletuck.meet.domain.TeamResultScore;
import doubletuck.meet.dto.AthleteResponse;
import doubletuck.meet.dto.AthleteResponse.AllAroundBest;
import doubletuck.meet.dto.AthleteResponse.ApparatusScore;
import doubletuck.meet.dto.AthleteResponse.ApparatusStanding;
import doubletuck.meet.dto.AthleteResponse.Entry;
import doubletuck.meet.dto.AthleteResponse.EntryCompetition;
import doubletuck.meet.dto.AthleteResponse.EntryEvent;
import doubletuck.meet.dto.AthleteResponse.EntryMixedTeam;
import doubletuck.meet.dto.AthleteResponse.EntryRanking;
import doubletuck.meet.dto.AthleteResponse.EntryTeam;
import doubletuck.meet.dto.AthleteResponse.MixedTeamResult;
import doubletuck.meet.dto.AthleteResponse.PersonalBest;
import doubletuck.meet.dto.AthleteCountryResponse;
import doubletuck.meet.dto.AthleteSummaryResponse;
import doubletuck.meet.dto.CompetitionSummaryResponse;
import doubletuck.meet.dto.RankingSummaryResponse;
import doubletuck.meet.repository.AllAroundResultRepository;
import doubletuck.meet.repository.ApparatusResultRepository;
import doubletuck.meet.repository.AthleteNameVariantRepository;
import doubletuck.meet.repository.AthleteRepository;
import doubletuck.meet.repository.CompetitionRepository;
import doubletuck.meet.repository.NocAthlete;
import doubletuck.meet.repository.DivisionEntrantRepository;
import doubletuck.meet.repository.RankingRepository;
import doubletuck.meet.repository.ScoreRepository;
import doubletuck.meet.repository.TeamResultRepository;
import doubletuck.meet.repository.TeamResultScoreRepository;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Reads athletes for the public site: search, and an athlete's career. */
@Service
@Transactional(readOnly = true)
public class AthleteQueryService {

    static final int SEARCH_LIMIT = 50;

    private static final String NEUTRAL = "AIN";

    private final AthleteRepository athleteRepository;
    private final AthleteNameVariantRepository nameVariantRepository;
    private final DivisionEntrantRepository entrantRepository;
    private final ScoreRepository scoreRepository;
    private final AllAroundResultRepository allAroundResultRepository;
    private final ApparatusResultRepository apparatusResultRepository;
    private final CompetitionRepository competitionRepository;
    private final TeamResultRepository teamResultRepository;
    private final RankingRepository rankingRepository;
    private final TeamResultScoreRepository teamResultScoreRepository;

    public AthleteQueryService(AthleteRepository athleteRepository,
            AthleteNameVariantRepository nameVariantRepository, DivisionEntrantRepository entrantRepository,
            ScoreRepository scoreRepository, AllAroundResultRepository allAroundResultRepository,
            ApparatusResultRepository apparatusResultRepository, CompetitionRepository competitionRepository,
            TeamResultRepository teamResultRepository, RankingRepository rankingRepository,
            TeamResultScoreRepository teamResultScoreRepository) {
        this.athleteRepository = athleteRepository;
        this.nameVariantRepository = nameVariantRepository;
        this.entrantRepository = entrantRepository;
        this.scoreRepository = scoreRepository;
        this.allAroundResultRepository = allAroundResultRepository;
        this.apparatusResultRepository = apparatusResultRepository;
        this.competitionRepository = competitionRepository;
        this.teamResultRepository = teamResultRepository;
        this.rankingRepository = rankingRepository;
        this.teamResultScoreRepository = teamResultScoreRepository;
    }

    /**
     * Athletes matching every filter given: a name, or a spelling of it a source printed, that
     * contains every word of {@code query}, ignoring case and word order; an entry for the country
     * {@code noc}, at any meet; and the discipline. A name or a country is needed: neither finds
     * no one. By name; a search without a country stops at {@value #SEARCH_LIMIT}.
     */
    public List<AthleteSummaryResponse> search(@Nullable String query, @Nullable String noc,
            @Nullable Discipline discipline) {
        List<String> words = query == null ? List.of()
                : Arrays.stream(query.toLowerCase(Locale.ROOT).trim().split("\\s+"))
                        .filter(word -> !word.isEmpty())
                        .toList();
        String country = noc == null || noc.isBlank() ? null : country(noc.trim().toUpperCase(Locale.ROOT));
        if (words.isEmpty() && country == null) {
            return List.of();
        }

        List<Athlete> candidates = words.isEmpty()
                ? athleteRepository.findEnteredForNocLike(NEUTRAL.equals(country) ? NEUTRAL + "%" : country)
                : namedAthletes(words);
        List<Athlete> named = candidates.stream()
                .filter(athlete -> discipline == null || athlete.getDiscipline() == discipline)
                .sorted(Comparator.comparing(Athlete::getSurname, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(Athlete::getGivenName, String.CASE_INSENSITIVE_ORDER))
                .toList();
        if (named.isEmpty()) {
            return List.of();
        }

        // Without a country the limit can apply first: only the athletes shown need their entries
        if (country == null && named.size() > SEARCH_LIMIT) {
            named = named.subList(0, SEARCH_LIMIT);
        }
        Map<Athlete, List<DivisionEntrant>> entries = entrantRepository.findWithEventByAthleteIn(named).stream()
                .sorted(Comparator.comparing((DivisionEntrant p) -> p.getEvent().getStartDate()).reversed())
                .collect(Collectors.groupingBy(DivisionEntrant::getAthlete));
        return named.stream()
                .filter(athlete -> country == null || entries.getOrDefault(athlete, List.of()).stream()
                        .anyMatch(entry -> country.equals(country(entry.getNoc()))))
                .map(athlete -> summary(athlete, entries.getOrDefault(athlete, List.of())))
                .toList();
    }

    /**
     * Every country athletes have entered for, by code, with how many athletes in each discipline
     * have entered for it.
     */
    public List<AthleteCountryResponse> countries() {
        Map<String, Map<Discipline, Set<Long>>> athletes = new TreeMap<>();
        for (NocAthlete entry : entrantRepository.findNocAthletes()) {
            athletes.computeIfAbsent(country(entry.noc()), c -> new EnumMap<>(Discipline.class))
                    .computeIfAbsent(entry.discipline(), d -> new HashSet<>())
                    .add(entry.athleteId());
        }
        return athletes.entrySet().stream()
                .map(country -> new AthleteCountryResponse(country.getKey(),
                        country.getValue().getOrDefault(Discipline.MAG, Set.of()).size(),
                        country.getValue().getOrDefault(Discipline.WAG, Set.of()).size()))
                .toList();
    }

    // Athletes whose name or one of its spellings contains every word
    private List<Athlete> namedAthletes(List<String> words) {
        // The database narrows by the longest word; the rest are checked here
        String longest = words.stream().max(Comparator.comparingInt(String::length)).orElseThrow();
        List<Athlete> candidates = athleteRepository.findByNameLike("%" + escapeLike(longest) + "%");
        Map<Athlete, List<String>> names = new HashMap<>();
        candidates.forEach(athlete -> names.computeIfAbsent(athlete, a -> new ArrayList<>())
                .add(fullName(athlete.getGivenName(), athlete.getSurname())));
        if (!candidates.isEmpty()) {
            for (AthleteNameVariant variant : nameVariantRepository.findByAthleteIn(candidates)) {
                names.get(variant.getAthlete()).add(fullName(variant.getGivenName(), variant.getSurname()));
            }
        }
        return candidates.stream()
                .filter(athlete -> names.get(athlete).stream().anyMatch(name -> words.stream().allMatch(name::contains)))
                .toList();
    }

    // Entries newest first
    private static AthleteSummaryResponse summary(Athlete athlete, List<DivisionEntrant> entries) {
        DivisionEntrant latest = entries.isEmpty() ? null : entries.getFirst();
        List<String> otherNocs = entries.stream()
                .map(DivisionEntrant::getNoc)
                .distinct()
                .filter(noc -> !noc.equals(latest.getNoc()))
                .toList();
        return new AthleteSummaryResponse(athlete.getId(), athlete.getSurname(), athlete.getGivenName(),
                athlete.getDiscipline(), athlete.getBirthYear(), latest == null ? null : latest.getNoc(), otherNocs,
                latest == null ? null : eventRef(latest.getEvent()));
    }

    private static EntryEvent eventRef(Event event) {
        return new EntryEvent(event.getSlug(), event.getTitle(), event.getShortName(), event.getStartDate(),
                event.getEndDate());
    }

    // FIG numbers its neutral athletes' codes (AIN1, AIN2) when it keeps two groups apart
    private static String country(String noc) {
        return noc.startsWith(NEUTRAL) ? NEUTRAL : noc;
    }

    public Optional<AthleteResponse> findAthlete(Long id) {
        return athleteRepository.findById(id).map(this::career);
    }

    private AthleteResponse career(Athlete athlete) {
        List<String> otherNames = nameVariantRepository.findByAthlete(athlete).stream()
                .map(variant -> variant.getGivenName() + " " + variant.getSurname())
                .distinct()
                .toList();
        List<Apparatus> order = CompetitionNaming.apparatusOrder(athlete.getDiscipline());

        List<Entry> entries = new ArrayList<>();
        List<PersonalBest> bests = new ArrayList<>();
        AllAroundBest allAroundBest = null;
        // A gymnast's divisions at one meet are one entry: a YOG gymnast's men's or women's, and the mixed team's
        Map<Event, List<DivisionEntrant>> byEvent = entrantRepository.findWithEventByAthleteIn(List.of(athlete))
                .stream()
                .sorted(Comparator.comparing((DivisionEntrant p) -> p.getEvent().getStartDate()).reversed()
                        .thenComparing(p -> p.getDivision().getDiscipline() == Discipline.MIX))
                .collect(Collectors.groupingBy(DivisionEntrant::getEvent, LinkedHashMap::new, Collectors.toList()));
        for (Map.Entry<Event, List<DivisionEntrant>> eventEntrants : byEvent.entrySet()) {
            Event event = eventEntrants.getKey();
            DivisionEntrant entrant = eventEntrants.getValue().getFirst();
            EntryEvent eventRef = eventRef(event);
            List<Score> scores = new ArrayList<>();
            List<AllAroundResult> allAround = new ArrayList<>();
            List<ApparatusResult> apparatusResults = new ArrayList<>();
            for (DivisionEntrant divisionEntrant : eventEntrants.getValue()) {
                scores.addAll(scoreRepository.findByEntrant(divisionEntrant));
                allAround.addAll(allAroundResultRepository.findByEntrant(divisionEntrant));
                apparatusResults.addAll(apparatusResultRepository.findByEntrant(divisionEntrant));
            }

            Set<Competition> competitions = new LinkedHashSet<>();
            scores.forEach(score -> competitions.add(score.getCompetition()));
            allAround.stream().filter(result -> !SplitRound.isCombined(result.getRanking()))
                    .forEach(result -> competitions.addAll(result.getRanking().getCompetitions()));
            List<Competition> eventCompetitions = competitionRepository.findByEvent(event);
            List<Ranking> eventRankings = rankingRepository.findWithCompetitionsByEvent(event);
            // What a team's total counted for each score that counted twice (the Swiss Cup)
            Map<Long, Double> doubledScores = scores.isEmpty() ? Map.of()
                    : teamResultScoreRepository.findByScoreIn(scores).stream()
                            .filter(CompetitionResultsService::countedTwice)
                            .collect(Collectors.toMap(link -> link.getScore().getId(), TeamResultScore::getCountedScore,
                                    (first, second) -> first));
            CompetitionSummaries summaries = new CompetitionSummaries(eventCompetitions, eventRankings);

            List<EntryCompetition> entryCompetitions = new ArrayList<>();
            for (Competition competition : competitions.stream().sorted(CompetitionNaming.order()).toList()) {
                CompetitionSummaryResponse summary = summaries.of(competition);
                List<Score> competitionScores = scores.stream()
                        .filter(score -> score.getCompetition().equals(competition))
                        .sorted(Comparator.comparingInt(score -> order.indexOf(score.getApparatus())))
                        .toList();
                ApparatusRanks ranks = new ApparatusRanks(competition.getType(), apparatusResults.stream()
                        .filter(result -> SplitRound.isOwn(result.getRanking(), competition))
                        .toList());
                AllAroundResult competitionAllAround = allAround.stream()
                        .filter(result -> SplitRound.isOwn(result.getRanking(), competition))
                        .min(Comparator.comparingInt(result -> CompetitionNaming.preference(result.getRanking())))
                        .orElse(null);
                entryCompetitions.add(new EntryCompetition(summary, allAroundResult(competitionAllAround),
                        // The country's team in the competition's own rankings; a mixed team's results are
                        // the entry's mixed team, apart
                        competition.getDiscipline() == Discipline.MIX ? null
                                : teamResultRepository.findByCompetitionAndNoc(competition, entrant.getNoc()).stream()
                                .filter(result -> SplitRound.isOwn(result.getRanking(), competition))
                                .min(Comparator.comparingInt(result -> CompetitionNaming.preference(
                                        result.getRanking())))
                                .map(AthleteQueryService::entryTeam)
                                .orElse(null),
                        competitionScores.stream().map(score -> apparatusScore(score, ranks,
                                doubledScores.get(score.getId()))).toList()));

                for (Score score : competitionScores) {
                    boolean twoVaults = score.getSecondRoutine() != null;
                    addBest(bests, score, score.getRoutine(), twoVaults ? 1 : null, eventRef, summary);
                    addBest(bests, score, score.getSecondRoutine(), twoVaults ? 2 : null, eventRef, summary);
                }
                if (competitionAllAround != null && competitionAllAround.getTotalScore() != null
                        && completeAllAround(competitionScores, order)
                        && (allAroundBest == null || competitionAllAround.getTotalScore() > allAroundBest.total())) {
                    allAroundBest = new AllAroundBest(competitionAllAround.getTotalScore(), eventRef, summary);
                }
            }
            entries.add(new Entry(eventRef, entrant.getNoc(),
                    entrant.getClub() == null ? null : entrant.getClub().getName(),
                    entrant.getEntryStatus(), entryCompetitions,
                    combinedStandings(allAround, apparatusResults, eventRankings, order),
                    mixedTeam(eventEntrants.getValue(), summaries, eventRankings)));
        }

        return new AthleteResponse(athlete.getId(), athlete.getSurname(), athlete.getGivenName(),
                athlete.getDiscipline(), athlete.getBirthYear(),
                athlete.getBirthDate(), otherNames, personalBests(bests, order),
                allAroundBest, entries);
    }

    private static AthleteResponse.@Nullable AllAroundResult allAroundResult(@Nullable AllAroundResult result) {
        return result == null ? null : new AthleteResponse.AllAroundResult(result.getRank(), result.getRankStatus(),
                result.getMedal(), result.getTotalScore(), result.getQualificationResult(), result.getRanking().getPurpose());
    }

    /**
     * The split competitions' combined standings the athlete placed in, one per page: the combined all-around
     * and apparatus results over the same parts.
     */
    private static List<EntryRanking> combinedStandings(List<AllAroundResult> allAround,
            List<ApparatusResult> apparatusResults, List<Ranking> eventRankings, List<Apparatus> order) {
        Map<Set<Competition>, List<Ranking>> pages = new LinkedHashMap<>();
        Stream.concat(allAround.stream().map(AllAroundResult::getRanking),
                        apparatusResults.stream().map(ApparatusResult::getRanking))
                .filter(SplitRound::isCombined)
                .distinct()
                .forEach(ranking -> pages.computeIfAbsent(ranking.getCompetitions(), parts -> new ArrayList<>())
                        .add(ranking));
        List<EntryRanking> standings = new ArrayList<>();
        for (List<Ranking> together : pages.values()) {
            Ranking lead = SplitRound.together(together.getFirst(), eventRankings).stream()
                    .filter(ranking -> SplitRound.isLead(ranking, eventRankings))
                    .findFirst()
                    .orElse(together.getFirst());
            standings.add(new EntryRanking(RankingSummaries.of(lead, eventRankings),
                    allAroundResult(allAround.stream().filter(result -> together.contains(result.getRanking()))
                            .min(Comparator.comparingInt(result -> CompetitionNaming.preference(result.getRanking())))
                            .orElse(null)),
                    apparatusResults.stream()
                            .filter(result -> together.contains(result.getRanking()))
                            .sorted(Comparator.comparingInt(result -> order.indexOf(
                                    result.getRanking().getApparatus())))
                            .map(result -> new ApparatusStanding(result.getRanking().getApparatus(),
                                    result.getRank(), result.getRankStatus(), result.getMedal(),
                                    result.getTotalScore()))
                            .toList()));
        }
        return standings;
    }

    private static void addBest(List<PersonalBest> bests, Score score, @Nullable Routine routine,
            @Nullable Integer vault, EntryEvent event, CompetitionSummaryResponse competition) {
        if (routine != null && routine.getStatus() == ScoreStatus.COMPLETED && routine.getScore() != null) {
            bests.add(new PersonalBest(score.getApparatus(), routine.getScore(), CompetitionResultsService.routine(routine),
                    vault, event, competition));
        }
    }

    /** The best on each apparatus; on a tie, the earlier. A split competition's combined totals never count. */
    private static List<PersonalBest> personalBests(List<PersonalBest> routines, List<Apparatus> order) {
        return order.stream()
                .flatMap(app -> routines.stream()
                        .filter(best -> best.apparatus() == app)
                        .max(Comparator.comparingDouble(PersonalBest::score)
                                .thenComparing(best -> best.competition().startDate(), Comparator.reverseOrder()))
                        .stream())
                .toList();
    }

    /**
     * Whether the total is a whole all-around: a score on every apparatus in the
     * one competition. A split competition's combined total and a partial total (which
     * some national results print) aren't.
     */
    private static boolean completeAllAround(List<Score> competitionScores, List<Apparatus> order) {
        return order.stream().allMatch(app -> competitionScores.stream()
                .anyMatch(score -> score.getApparatus() == app && score.getRoutine() != null
                        && score.getRoutine().getStatus() == ScoreStatus.COMPLETED));
    }

    private static ApparatusScore apparatusScore(Score score, ApparatusRanks ranks, @Nullable Double doubledScore) {
        return new ApparatusScore(score.getApparatus(), ranks.rank(score), ranks.rankStatus(score), ranks.medal(score),
                CompetitionResultsService.routine(score.getRoutine()),
                CompetitionResultsService.routine(score.getSecondRoutine()), score.getCombinedBonus(),
                score.getTotalScore(), ranks.qualificationRank(score), ranks.qualification(score),
                doubledScore);
    }

    /**
     * The mixed team the athlete was a member of, as entered in the meet's mixed division, whether or not they
     * competed (mixed-teams.md §4.3). Its every result is listed, so each member shares the final's medal.
     */
    private @Nullable EntryMixedTeam mixedTeam(List<DivisionEntrant> entrants, CompetitionSummaries summaries,
            List<Ranking> eventRankings) {
        Optional<Team> team = entrants.stream()
                .filter(entrant -> entrant.getDivision().getDiscipline() == Discipline.MIX)
                .map(DivisionEntrant::getTeam)
                .filter(Objects::nonNull)
                .findFirst();
        return team.map(mixed -> new EntryMixedTeam(mixed.getNoc(), teamResultRepository.findByTeam(mixed).stream()
                .sorted(Comparator.comparing((TeamResult result) -> !RankingSummaries.ranksOtherDivisions(result.getRanking()))
                        .thenComparing(result -> result.getRanking().getCompetitions().stream()
                                .map(Competition::getRound).filter(Objects::nonNull).findFirst().orElse(0)))
                .map(result -> mixedTeamResult(result, summaries, eventRankings))
                .toList())).orElse(null);
    }

    private MixedTeamResult mixedTeamResult(TeamResult result, CompetitionSummaries summaries,
            List<Ranking> eventRankings) {
        Ranking ranking = result.getRanking();
        String slug;
        String name;
        if (RankingSummaries.ranksOtherDivisions(ranking)) {
            RankingSummaryResponse page = RankingSummaries.of(ranking, eventRankings);
            slug = page.slug();
            name = page.name();
        } else {
            // A ranking of a round's matches: the match the team was in
            Competition competition = SplitRound.ranksMatches(ranking)
                    ? teamResultScoreRepository.findByTeamResultIn(List.of(result)).stream()
                            .map(link -> link.getScore().getCompetition())
                            .findFirst().orElse(ranking.getCompetitions().iterator().next())
                    : ranking.getCompetitions().iterator().next();
            CompetitionSummaryResponse page = summaries.of(competition);
            slug = page.slug();
            name = page.name();
        }
        return new MixedTeamResult(slug, name, ranking.getDiscipline(), ranking.getAgeCategory(), result.getRank(),
                result.getRankStatus(), result.getMedal(), result.getTotalScore(), result.getQualificationResult(),
                ranking.getPurpose());
    }

    private static EntryTeam entryTeam(TeamResult result) {
        return new EntryTeam(result.getTeam().getNoc(), result.getRank(), result.getRankStatus(), result.getMedal(),
                result.getTotalScore(), result.getQualificationResult(), result.getRanking().getPurpose());
    }

    private static String fullName(String givenName, String surname) {
        return (givenName + " " + surname).toLowerCase(Locale.ROOT);
    }

    private static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}

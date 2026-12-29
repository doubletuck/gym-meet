package doubletuck.meet.importer;

import doubletuck.meet.domain.AgeCategory;
import doubletuck.meet.domain.Competition;
import doubletuck.meet.domain.Discipline;
import doubletuck.meet.domain.Event;
import doubletuck.meet.domain.EventDivision;
import doubletuck.meet.domain.EventLevel;
import doubletuck.meet.domain.DivisionEntrant;
import doubletuck.meet.domain.Ranking;
import doubletuck.meet.domain.TeamResult;
import doubletuck.meet.domain.TitleFormat;
import doubletuck.meet.repository.AllAroundResultRepository;
import doubletuck.meet.repository.ApparatusResultRepository;
import doubletuck.meet.repository.CompetitionRepository;
import doubletuck.meet.repository.EventDivisionRepository;
import doubletuck.meet.repository.EventRepository;
import doubletuck.meet.repository.CompetitionJudgeRepository;
import doubletuck.meet.repository.DivisionEntrantRepository;
import doubletuck.meet.repository.RankingRepository;
import doubletuck.meet.repository.ScoreRepository;
import doubletuck.meet.repository.TeamRepository;
import doubletuck.meet.repository.TeamResultRepository;
import doubletuck.meet.repository.TeamResultScoreRepository;
import doubletuck.meet.service.CompetitionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;
import java.util.List;

/**
 * Imports one {@code IMPORT.json} manifest -- one discipline and age category
 * of a competition -- in a single transaction, so a problem anywhere in its
 * files leaves nothing behind.
 */
@Service
public class EventImporter {

    private final EventRepository eventRepository;
    private final CompetitionRepository competitionRepository;
    private final EventDivisionRepository divisionRepository;
    private final RankingRepository rankingRepository;
    private final TeamRepository teamRepository;
    private final DivisionEntrantRepository entrantRepository;
    private final ScoreRepository scoreRepository;
    private final CompetitionJudgeRepository competitionJudgeRepository;
    private final TeamResultRepository teamResultRepository;
    private final TeamResultScoreRepository teamResultScoreRepository;
    private final AllAroundResultRepository allAroundResultRepository;
    private final ApparatusResultRepository apparatusResultRepository;
    private final CompetitionService competitionService;
    private final EntrantImporter entrantImporter;
    private final ScoreImporter scoreImporter;
    private final RankingImporter rankingImporter;
    private final JudgeImporter judgeImporter;
    private final ResultReconciler resultReconciler;
    private final FormatChecker formatChecker;
    private final ImportLog importLog;

    EventImporter(EventRepository eventRepository, CompetitionRepository competitionRepository,
            EventDivisionRepository divisionRepository, RankingRepository rankingRepository, TeamRepository teamRepository,
            DivisionEntrantRepository entrantRepository, ScoreRepository scoreRepository,
            CompetitionJudgeRepository competitionJudgeRepository, TeamResultRepository teamResultRepository,
            TeamResultScoreRepository teamResultScoreRepository, AllAroundResultRepository allAroundResultRepository,
            ApparatusResultRepository apparatusResultRepository, CompetitionService competitionService,
            EntrantImporter entrantImporter, ScoreImporter scoreImporter, RankingImporter rankingImporter,
            JudgeImporter judgeImporter, ResultReconciler resultReconciler, FormatChecker formatChecker,
            ImportLog importLog) {
        this.eventRepository = eventRepository;
        this.competitionRepository = competitionRepository;
        this.divisionRepository = divisionRepository;
        this.rankingRepository = rankingRepository;
        this.teamRepository = teamRepository;
        this.entrantRepository = entrantRepository;
        this.scoreRepository = scoreRepository;
        this.competitionJudgeRepository = competitionJudgeRepository;
        this.teamResultRepository = teamResultRepository;
        this.teamResultScoreRepository = teamResultScoreRepository;
        this.allAroundResultRepository = allAroundResultRepository;
        this.apparatusResultRepository = apparatusResultRepository;
        this.competitionService = competitionService;
        this.entrantImporter = entrantImporter;
        this.scoreImporter = scoreImporter;
        this.rankingImporter = rankingImporter;
        this.judgeImporter = judgeImporter;
        this.resultReconciler = resultReconciler;
        this.formatChecker = formatChecker;
        this.importLog = importLog;
    }

    /**
     * @param replace when the event already has competitions for this discipline
     *                and age category, delete them (and their results) and
     *                import again; otherwise that is an error
     */
    @Transactional
    public ImportReport importManifest(Path manifestFile, boolean replace) {
        ImportManifest manifest = ImportManifest.read(manifestFile);
        ImportReport report = new ImportReport(manifestFile.getFileName().toString());
        Discipline discipline = required(Discipline.find(manifest.event().disciplines()), "disciplines",
                manifest.event().disciplines(), manifestFile);
        AgeCategory ageCategory = required(AgeCategory.find(manifest.event().ageCategory()), "ageCategory",
                manifest.event().ageCategory(), manifestFile);
        if (manifest.event().shortName() == null || manifest.event().shortName().isBlank()) {
            throw new ImportException(manifestFile.getFileName() + ": event shortName is required");
        }
        TitleFormat teamFormat = required(TitleFormat.find(manifest.event().teamFormat()), "teamFormat",
                manifest.event().teamFormat(), manifestFile);
        TitleFormat aaFormat = required(TitleFormat.find(manifest.event().aaFormat()), "aaFormat",
                manifest.event().aaFormat(), manifestFile);
        TitleFormat apparatusFormat = required(TitleFormat.find(manifest.event().apparatusFormat()),
                "apparatusFormat", manifest.event().apparatusFormat(), manifestFile);
        Event event = resolveEvent(manifest.event(), manifestFile, discipline, ageCategory, report);

        EventDivision division = divisionRepository.findByEventAndDisciplineAndAgeCategory(event, discipline,
                ageCategory).orElse(null);
        boolean replaced = division != null;
        if (replaced) {
            if (!replace) {
                throw new ImportException(manifestFile.getFileName() + ": " + event.getTitle() + " " + discipline
                        + " " + ageCategory + " is already imported; import with replace to load it again");
            }
            deleteContents(division, report);
        } else {
            division = new EventDivision();
            division.setEvent(event);
            division.setDiscipline(discipline);
            division.setAgeCategory(ageCategory);
        }
        division.setTitle(manifest.event().title());
        division.setFigEventNumber(figEventNumber(manifest.event()));
        division.setStartDate(manifest.event().startDate());
        division.setEndDate(manifest.event().endDate());
        division.setTeamFormat(teamFormat);
        division.setAllAroundFormat(aaFormat);
        division.setApparatusFormat(apparatusFormat);
        division.setRules(rules(manifest.event()));
        division = divisionRepository.save(division);

        ImportContext context = new ImportContext(manifestFile.getParent(), manifest, division, report,
                competitionService, competitionRepository, rankingRepository, teamRepository, entrantRepository);
        if (context.isMixed() && manifest.participants().isEmpty()) {
            // A mixed team's gymnasts are entered in the MAG and WAG divisions by their own manifests; its scores
            // name them by those bibs, and each gets an entrant of the mixed division (ImportContext.divisionEntrant).
            // A meet that is only a mixed team (2026 American Cup) enters them in the mixed division itself.
            divisionRepository.findByEvent(event).stream()
                    .filter(sibling -> sibling.getAgeCategory() == ageCategory
                            && sibling.getDiscipline() != Discipline.MIX)
                    .forEach(context.getSiblingDivisions()::add);
            entrantRepository.findByDivisionIn(context.getSiblingDivisions())
                    .forEach(entrant -> context.getEntrantsByBib().put(entrant.getBibNumber(), entrant));
        }
        manifest.participants().forEach(file -> entrantImporter.importFile(context, file));
        manifest.scores().forEach(file -> scoreImporter.importFile(context, file));
        scoreImporter.rankScores(context);
        manifest.rankings().forEach(file -> rankingImporter.importFile(context, file));
        formatChecker.check(context);
        manifest.judges().forEach(file -> judgeImporter.importFile(context, file));
        resultReconciler.reconcile(context);
        importLog.record(manifestFile, manifest, event, discipline, ageCategory, replaced, report);
        return report;
    }

    /**
     * The event the manifest's division belongs to, found by its slug, or created. Divisions sharing a
     * slug are one meet (2026 Youth Olympic Games: the MAG, WAG and mixed team manifests).
     */
    private Event resolveEvent(ImportManifest.ManifestEvent source, Path manifestFile, Discipline discipline,
            AgeCategory ageCategory, ImportReport report) {
        String slug = slug(source.slug(), manifestFile, discipline, ageCategory);
        String title = eventTitle(source);
        Event event = eventRepository.findBySlug(slug).orElse(null);
        if (event != null) {
            // A meet whose divisions are held a week apart (2026 European Championships: women 13-16 August,
            // men 19-23) says so by its Event Title; otherwise other dates mean two meets given one slug
            boolean sameMeet = source.eventTitle() != null && event.getTitle().equalsIgnoreCase(title);
            if (!sameMeet && (source.startDate().isAfter(event.getEndDate())
                    || source.endDate().isBefore(event.getStartDate()))) {
                throw new ImportException(manifestFile.getFileName() + ": the event with slug " + slug + " ("
                        + event.getTitle() + ", " + event.getStartDate() + " to " + event.getEndDate()
                        + ") doesn't overlap the manifest's dates; give the manifest its own slug");
            }
            if (!event.getTitle().equalsIgnoreCase(title)) {
                report.warn("existing event " + event.getId() + " (" + event.getTitle() + ") with slug " + slug
                        + " has a different title than the manifest's, " + title);
            }
            // Its divisions can start on different days (2026 Youth Olympic Games: MAG 7 November,
            // WAG 8 November, the mixed team final 11 November)
            return updateShortName(widenDates(event, source, report), source, report);
        }

        event = new Event();
        event.setSlug(slug);
        event.setTitle(title);
        event.setShortName(source.shortName().trim());
        event.setStartDate(source.startDate());
        event.setEndDate(source.endDate());
        event.setCity(source.city());
        event.setCountryCode(source.country());
        event.setVenue(source.venue());
        event.setApparatusSuppliers(source.apparatusSuppliers());
        event.setLevel(required(EventLevel.find(source.level()), "level", source.level(), manifestFile));
        report.count("events created");
        return eventRepository.save(event);
    }

    /** The meet's title: {@code eventTitle} where its divisions have titles of their own, else the division's. */
    private static String eventTitle(ImportManifest.ManifestEvent source) {
        return source.eventTitle() == null || source.eventTitle().isBlank() ? source.title()
                : source.eventTitle().trim();
    }

    private static String figEventNumber(ImportManifest.ManifestEvent source) {
        return source.figEventNumber() == null || source.figEventNumber().isBlank() ? null
                : source.figEventNumber().trim();
    }

    private static String rules(ImportManifest.ManifestEvent source) {
        return source.rules() == null || source.rules().isBlank() ? null : source.rules().trim();
    }

    private Event updateShortName(Event event, ImportManifest.ManifestEvent source, ImportReport report) {
        String shortName = source.shortName().trim();
        if (!shortName.equals(event.getShortName())) {
            event.setShortName(shortName);
            report.count("event short names updated");
        }
        return event;
    }

    /**
     * A meet's divisions can run on different days -- the 2026 US Championships' MAG on 6-8 August and
     * WAG on 7-9 August -- so the event comes to span all of them.
     */
    private Event widenDates(Event event, ImportManifest.ManifestEvent source, ImportReport report) {
        if (source.startDate().isBefore(event.getStartDate()) || source.endDate().isAfter(event.getEndDate())) {
            if (source.startDate().isBefore(event.getStartDate())) {
                event.setStartDate(source.startDate());
            }
            if (source.endDate().isAfter(event.getEndDate())) {
                event.setEndDate(source.endDate());
            }
            report.count("event dates widened");
        }
        return event;
    }

    /**
     * The event's slug: the manifest's, when it gives one. Otherwise its manifest's prefix without the
     * discipline and age category, so 2026-WORLD-CHAMPIONSHIPS-WAG-SR-IMPORT.json gives
     * 2026-world-championships.
     */
    private static String slug(String given, Path manifestFile, Discipline discipline, AgeCategory ageCategory) {
        String fileName = manifestFile.getFileName().toString();
        if (given != null && !given.isBlank()) {
            String slug = given.trim();
            if (!slug.matches(Event.SLUG_PATTERN)) {
                throw new ImportException(fileName + ": slug " + slug + " isn't lowercase words separated by hyphens");
            }
            return slug;
        }
        String suffix = "-" + discipline.name() + "-" + ageCategory.name() + "-IMPORT.JSON";
        if (!fileName.toUpperCase().endsWith(suffix)) {
            throw new ImportException(fileName + ": manifest name doesn't end in " + suffix);
        }
        return fileName.substring(0, fileName.length() - suffix.length()).toLowerCase();
    }

    /**
     * Deletes what the division holds -- its rankings (with their results and team score links),
     * competitions (with their scores and judges' seats), entrants and teams -- keeping the division
     * itself, to be filled again.
     */
    private void deleteContents(EventDivision division, ImportReport report) {
        if (division.getDiscipline() != Discipline.MIX) {
            // The mixed team ranks this division's Competition I and holds its gymnasts' final-round
            // routines, so it goes too, to be imported again after this division
            divisionRepository.findByEventAndDisciplineAndAgeCategory(division.getEvent(), Discipline.MIX,
                    division.getAgeCategory()).ifPresent(mixed -> {
                        deleteContents(mixed, report);
                        divisionRepository.delete(mixed);
                        divisionRepository.flush();
                        importLog.removed(division.getEvent(), Discipline.MIX, division.getAgeCategory(),
                                "removed when its " + division.getDiscipline() + " " + division.getAgeCategory()
                                        + " division was replaced; import it again");
                        report.warn("the mixed team (" + Discipline.MIX + " " + division.getAgeCategory()
                                + ") was removed with it; import its manifest again");
                    });
        }
        List<Ranking> rankings = rankingRepository.findByDivision(division);
        List<TeamResult> teamResults = teamResultRepository.findByRankingIn(rankings);
        teamResultScoreRepository.deleteByTeamResultIn(teamResults);
        teamResultRepository.deleteByRankingIn(rankings);
        allAroundResultRepository.deleteByRankingIn(rankings);
        apparatusResultRepository.deleteByRankingIn(rankings);
        rankingRepository.deleteAll(rankings);
        List<Competition> competitions = competitionRepository.findByDivision(division);
        for (Competition competition : competitions) {
            scoreRepository.deleteByCompetition(competition);
            competitionJudgeRepository.deleteByCompetition(competition);
        }
        competitionRepository.deleteAll(competitions);
        competitionRepository.flush();
        report.count("competitions replaced", competitions.size());

        List<DivisionEntrant> entrants = entrantRepository.findByDivision(division);
        entrantRepository.deleteAll(entrants);
        entrantRepository.flush();
        report.count("entrants replaced", entrants.size());
        teamRepository.deleteAll(teamRepository.findByDivision(division));
        teamRepository.flush();
    }

    private static <T> T required(T value, String field, String text, Path manifestFile) {
        if (value == null) {
            throw new ImportException(manifestFile.getFileName() + ": event " + field + " '" + text
                    + "' is missing or not recognised");
        }
        return value;
    }
}

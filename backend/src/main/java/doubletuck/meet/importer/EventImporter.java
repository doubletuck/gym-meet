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
        division = divisionRepository.save(division);

        ImportContext context = new ImportContext(manifestFile.getParent(), manifest, division, report,
                competitionService, competitionRepository, rankingRepository, teamRepository);
        if (context.isMixed()) {
            // A mixed team's gymnasts are the entrants of its MAG and WAG divisions, entered by their own
            // manifests
            if (!manifest.participants().isEmpty()) {
                throw new ImportException(manifestFile.getFileName() + ": a mixed team has no participants file; "
                        + "its gymnasts are the MAG and WAG entries");
            }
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

    private Event resolveEvent(ImportManifest.ManifestEvent source, Path manifestFile, Discipline discipline,
            AgeCategory ageCategory, ImportReport report) {
        String figEventNumber = figEventNumber(source);
        if (figEventNumber != null) {
            List<Event> events = divisionRepository.findByFigEventNumber(figEventNumber).stream()
                    .map(EventDivision::getEvent)
                    .distinct()
                    .toList();
            if (events.size() > 1) {
                throw new ImportException(manifestFile.getFileName() + ": " + events.size()
                        + " events have divisions with FIG event number " + figEventNumber);
            }
            Event event = events.isEmpty() ? null : events.getFirst();
            if (event != null) {
                if (!event.getTitle().equalsIgnoreCase(source.title())) {
                    report.warn("existing event " + event.getId() + " (" + event.getTitle()
                            + ") matched by FIG event number has a different title than the manifest");
                }
                // Its disciplines can start on different days (2026 Youth Olympic Games: MAG 7 November,
                // WAG 8 November, the mixed team final 11 November)
                return updateShortName(widenDates(event, source, report), source, report);
            }
        } else {
            List<Event> overlapping = eventRepository
                    .findByTitleIgnoreCaseAndStartDateLessThanEqualAndEndDateGreaterThanEqual(source.title(),
                            source.endDate(), source.startDate());
            if (overlapping.size() > 1) {
                throw new ImportException(manifestFile.getFileName() + ": " + overlapping.size()
                        + " events titled " + source.title() + " overlap the manifest's dates");
            }
            if (!overlapping.isEmpty()) {
                return updateShortName(widenDates(overlapping.getFirst(), source, report), source, report);
            }
        }

        Event event = new Event();
        event.setSlug(newSlug(source.slug(), manifestFile, discipline, ageCategory));
        event.setTitle(source.title());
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

    private static String figEventNumber(ImportManifest.ManifestEvent source) {
        return source.figEventNumber() == null || source.figEventNumber().isBlank() ? null
                : source.figEventNumber().trim();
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
     * A meet's disciplines can run on different days under one title -- the
     * 2026 US Championships' MAG on 6-8 August and WAG on 7-9 August -- so the
     * event comes to span all of them.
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
     * The new event's slug: the manifest's, when it gives one -- the 2026 European
     * Championships are four events in one folder, each named in its manifest.
     * Otherwise its manifest's prefix without the discipline and age category, so
     * 2026-WORLD-CHAMPIONSHIPS-WAG-SR-IMPORT.json gives 2026-world-championships.
     * When another event already has that, the discipline is added.
     */
    private String newSlug(String given, Path manifestFile, Discipline discipline, AgeCategory ageCategory) {
        String fileName = manifestFile.getFileName().toString();
        String slug;
        if (given != null && !given.isBlank()) {
            slug = given.trim();
            if (!slug.matches(Event.SLUG_PATTERN)) {
                throw new ImportException(fileName + ": slug " + slug + " isn't lowercase words separated by hyphens");
            }
        } else {
            String suffix = "-" + discipline.name() + "-" + ageCategory.name() + "-IMPORT.JSON";
            if (!fileName.toUpperCase().endsWith(suffix)) {
                throw new ImportException(fileName + ": manifest name doesn't end in " + suffix);
            }
            slug = fileName.substring(0, fileName.length() - suffix.length()).toLowerCase();
            if (eventRepository.findBySlug(slug).isPresent()) {
                slug = slug + "-" + discipline.name().toLowerCase();
            }
        }
        if (eventRepository.findBySlug(slug).isPresent()) {
            throw new ImportException(fileName + ": another event already has the slug " + slug);
        }
        return slug;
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

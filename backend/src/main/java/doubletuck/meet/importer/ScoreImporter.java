package doubletuck.meet.importer;

import doubletuck.meet.domain.Apparatus;
import doubletuck.meet.domain.ApparatusResult;
import doubletuck.meet.domain.BonusDetail;
import doubletuck.meet.domain.Competition;
import doubletuck.meet.domain.CompetitionType;
import doubletuck.meet.domain.Discipline;
import doubletuck.meet.domain.DivisionEntrant;
import doubletuck.meet.domain.Medal;
import doubletuck.meet.domain.QualificationResult;
import doubletuck.meet.domain.RankBasis;
import doubletuck.meet.domain.RankStatus;
import doubletuck.meet.domain.Ranking;
import doubletuck.meet.domain.RankingPurpose;
import doubletuck.meet.domain.RankingType;
import doubletuck.meet.domain.Routine;
import doubletuck.meet.domain.Score;
import doubletuck.meet.domain.ScoreStatus;
import doubletuck.meet.domain.TeamScoreRole;
import doubletuck.meet.domain.TitleFormat;
import doubletuck.meet.repository.ApparatusResultRepository;
import doubletuck.meet.repository.ScoreRepository;
import doubletuck.meet.service.CompetitionNaming;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Imports {@code SCORES-<ROUND>-<APP>.csv} files, creating each competition the
 * first time one of its scores appears, then ranks the scores on each apparatus as
 * their rows place them.
 */
@Component
class ScoreImporter {

    // US Championships itemize the bonus FIG prints as one B value
    private static final List<Map.Entry<String, String>> BONUS_BREAKDOWN = List.of(
            Map.entry("D+", "Difficulty bonus"),
            Map.entry("E+", "Execution bonus"),
            Map.entry("S+", "Stick bonus"));

    private static final Pattern MIXED_FILE = Pattern.compile("-SCORES-C\\d-(MAG|WAG)-[A-Z]{2}\\.csv$");

    private final ScoreRepository scoreRepository;
    private final ApparatusResultRepository apparatusResultRepository;

    ScoreImporter(ScoreRepository scoreRepository, ApparatusResultRepository apparatusResultRepository) {
        this.scoreRepository = scoreRepository;
        this.apparatusResultRepository = apparatusResultRepository;
    }

    void importFile(ImportContext context, String fileName) {
        Discipline fileDiscipline = context.isMixed() ? mixedFileDiscipline(fileName) : null;
        for (CsvRow row : CsvRow.read(context.file(fileName))) {
            CompetitionType type = row.requiredCode("Competition", CompetitionType::find);
            Apparatus apparatus = row.requiredCode("Apparatus", Apparatus::find);
            Integer round = row.integer("Round");
            Integer part = row.integer("Part");
            // Optional: one of several contests held side by side, and the competition's published name
            Integer match = row.integer("Match");
            String name = row.text("Competition Name");
            if (row.date("Competition Start Date") == null) {
                throw row.error("'Competition Start Date' is required");
            }
            DivisionEntrant entrant = context.entrant(row);
            if (fileDiscipline != null) {
                if (entrant.getAthlete().getDiscipline() != fileDiscipline) {
                    throw row.error("bib " + entrant.getBibNumber() + " is a "
                            + entrant.getAthlete().getDiscipline() + " gymnast in a " + fileDiscipline + " file");
                }
                if (!CompetitionNaming.apparatusOrder(fileDiscipline).contains(apparatus)) {
                    throw row.error(apparatus + " isn't a " + fileDiscipline + " apparatus");
                }
                // A ranking has no discipline, so the men's and women's floor of one mixed competition
                // would be ranked together
                if (row.text("Rank") != null) {
                    throw row.error("a mixed team's scores leave 'Rank' blank: the men's and women's placings "
                            + "can't be told apart in its apparatus rankings");
                }
            }
            Competition competition = context.competitionForScores(type, apparatus, round, part, match, name,
                    row.date("Competition Start Date"), row);

            Score score = new Score();
            score.setEntrant(entrant);
            score.setCompetition(competition);
            score.setApparatus(apparatus);
            score.setRotation(row.integer("Rotation"));
            // The two-attempt vault shape suffixes each attempt's columns with 1 or 2
            if (row.hasColumn("Status1")) {
                score.setRoutine(routine(row, "1"));
                if (row.text("Status2") != null) {
                    score.setSecondRoutine(routine(row, "2"));
                }
                score.setCombinedBonus(row.decimal("Combined Bonus"));
                score.setCombinedSjPenalty(row.decimal("Combined SJ Penalty"));
                score.setTotalScore(row.decimal("Total"));
            } else {
                score.setRoutine(routine(row, ""));
                score.setTotalScore(score.getRoutine().getScore());
            }
            score = scoreRepository.save(score);
            context.getScores().add(score);
            Integer rank = row.integer("Rank");
            context.getScorePlacings().add(new ImportContext.ScorePlacing(score, rank, rankStatus(row, rank),
                    row.code("Rank Basis", RankBasis::find), row.hasColumn("Medal"), medal(row, rank),
                    row.integer("Qualification Rank"),
                    row.code("Qualification Rank Basis", RankBasis::find), row.code("Qualification", QualificationResult::find),
                    row.location()));
            // Optional: where the file states each score's team role, it isn't worked out from the totals
            TeamScoreRole teamRole = row.code("Team Role", TeamScoreRole::find);
            if (teamRole != null) {
                context.getStatedTeamRoles().put(score, teamRole);
            }
            // Optional: what the score added to its team's total, where that isn't its routine score (a
            // doubled score, a two-vault average)
            Double countedScore = row.decimal("Counted Score");
            if (countedScore != null) {
                if (teamRole != TeamScoreRole.COUNTING) {
                    throw row.error("'Counted Score' is given only on a COUNTING score");
                }
                context.getStatedCountedScores().put(score, countedScore);
            }
            // Optional: which of its NOC's teams the gymnast was on, where a NOC entered two
            if (row.text("Team") != null) {
                context.getStatedTeams().put(score, row.text("Team"));
            }
            context.getReport().count("scores");
        }
    }

    /**
     * A mixed team's scores files name the gymnasts' discipline beside the apparatus, since both
     * disciplines have floor: {@code SCORES-C4-MAG-FX}.
     */
    private static Discipline mixedFileDiscipline(String fileName) {
        Matcher matcher = MIXED_FILE.matcher(fileName);
        if (!matcher.find()) {
            throw new ImportException(fileName + ": a mixed team's scores file is named SCORES-<competition>-"
                    + "<MAG|WAG>-<apparatus>");
        }
        return Discipline.valueOf(matcher.group(1));
    }

    /**
     * Turns the placings printed with the scores into apparatus rankings, one per
     * competition, apparatus and purpose ({@link #rankPurpose}). Where Competition I
     * qualifies for apparatus finals, a non-vault apparatus has one ranking, which
     * decides the final ({@code Qualification Rank}, equal to {@code Rank}); vault has
     * two, the single-vault list ({@code Rank}, every vaulter, on the first vault) and
     * the two-vault list deciding the final ({@code Qualification Rank}, only those who
     * vaulted twice). A ranking is created only where some row places a score in it. The
     * optional {@code Rank Basis} says how the ranks were set, and on that vault
     * {@code Qualification Rank Basis} does for the two-vault list.
     */
    void rankScores(ImportContext context) {
        Map<String, List<ImportContext.ScorePlacing>> groups = new LinkedHashMap<>();
        for (ImportContext.ScorePlacing placing : context.getScorePlacings()) {
            Score score = placing.score();
            groups.computeIfAbsent(score.getCompetition().getId() + " " + score.getApparatus(),
                    key -> new ArrayList<>()).add(placing);
        }
        for (List<ImportContext.ScorePlacing> group : groups.values()) {
            Competition competition = group.getFirst().score().getCompetition();
            Apparatus apparatus = group.getFirst().score().getApparatus();
            RankingPurpose purpose = rankPurpose(context.getDivision().getApparatusFormat(), competition, apparatus);
            boolean qualifiesForFinals = competition.getType() == CompetitionType.C1 && competition.getPart() == null
                    && context.getDivision().getApparatusFormat() == TitleFormat.FINAL;
            if (!qualifiesForFinals) {
                group.stream()
                        .filter(placing -> placing.qualificationRank() != null || placing.qualification() != null)
                        .findFirst()
                        .ifPresent(placing -> {
                            throw new ImportException(placing.location() + ": 'Qualification' or "
                                    + "'Qualification Rank' is filled, but this competition qualifies no one to an "
                                    + "apparatus final (apparatus format " + context.getDivision().getApparatusFormat()
                                    + ")");
                        });
            }
            if (purpose != RankingPurpose.FINAL) {
                group.stream().filter(placing -> placing.medal() != null).findFirst().ifPresent(placing -> {
                    throw new ImportException(placing.location() + ": 'Medal' is filled, but this competition "
                            + "doesn't decide the apparatus title");
                });
            }
            RankBasis basis = rankBasis(group, "Rank Basis", ImportContext.ScorePlacing::rankBasis);
            if (qualifiesForFinals && apparatus == Apparatus.VT) {
                rank(context, group, competition, apparatus, purpose, basis, placing -> true,
                        ImportContext.ScorePlacing::rank, ImportContext.ScorePlacing::rankStatus, placing -> null,
                        placing -> placing.score().getRoutine().getScore());
                rank(context, group, competition, apparatus, RankingPurpose.QUALIFYING,
                        rankBasis(group, "Qualification Rank Basis",
                                ImportContext.ScorePlacing::qualificationRankBasis),
                        placing -> placing.qualificationRank() != null || placing.qualification() != null
                                || placing.score().getSecondRoutine() != null,
                        ImportContext.ScorePlacing::qualificationRank, placing -> null,
                        ImportContext.ScorePlacing::qualification,
                        placing -> placing.score().getTotalScore());
            } else {
                group.stream().filter(placing -> placing.qualificationRankBasis() != null).findFirst()
                        .ifPresent(placing -> {
                            throw new ImportException(placing.location() + ": 'Qualification Rank Basis' is filled, "
                                    + "but only a vault that qualifies for an apparatus final has a second ranking; "
                                    + "use 'Rank Basis'");
                        });
                rank(context, group, competition, apparatus, purpose, basis, placing -> true,
                        placing -> purpose == RankingPurpose.QUALIFYING && placing.qualificationRank() != null
                                ? placing.qualificationRank() : placing.rank(),
                        ImportContext.ScorePlacing::rankStatus, ImportContext.ScorePlacing::qualification,
                        placing -> placing.score().getTotalScore());
            }
        }
    }

    /**
     * The purpose of the ranking a score's own placing ({@code Rank}) belongs to. In an
     * unsplit Competition I it follows the apparatus format: where it qualifies for the
     * apparatus finals, the ranking deciding the final, except on vault, where it is the
     * single-vault list (the first vault, which counts for the all-around); where it
     * decides the apparatus titles itself, the final placings. An apparatus final's
     * placings are final; all others decide nothing (all-around and team finals, a split
     * competition's parts, a meet with no apparatus titles).
     */
    static RankingPurpose rankPurpose(TitleFormat apparatusFormat, Competition competition, Apparatus apparatus) {
        return switch (competition.getType()) {
            case C1 -> competition.getPart() != null ? RankingPurpose.INFORMATIONAL : switch (apparatusFormat) {
                case FINAL -> apparatus == Apparatus.VT ? RankingPurpose.INFORMATIONAL : RankingPurpose.QUALIFYING;
                case C1 -> RankingPurpose.FINAL;
                case NONE -> RankingPurpose.INFORMATIONAL;
            };
            case C3 -> RankingPurpose.FINAL;
            case C2, C4 -> RankingPurpose.INFORMATIONAL;
        };
    }

    private void rank(ImportContext context, List<ImportContext.ScorePlacing> group, Competition competition,
            Apparatus apparatus, RankingPurpose purpose, RankBasis basis, Predicate<ImportContext.ScorePlacing> member,
            Function<ImportContext.ScorePlacing, Integer> rank,
            Function<ImportContext.ScorePlacing, RankStatus> rankStatus,
            Function<ImportContext.ScorePlacing, QualificationResult> qualification,
            Function<ImportContext.ScorePlacing, Double> total) {
        List<ImportContext.ScorePlacing> members = group.stream().filter(member).toList();
        if (members.stream().noneMatch(placing -> rank.apply(placing) != null || qualification.apply(placing) != null)) {
            return;
        }
        Ranking ranking = context.ranking(competition, RankingType.APPARATUS, apparatus, purpose);
        ranking.setRankBasis(basis);
        for (ImportContext.ScorePlacing placing : members) {
            ApparatusResult result = new ApparatusResult();
            result.setRanking(ranking);
            result.setEntrant(placing.score().getEntrant());
            result.setTotalScore(total.apply(placing));
            result.setRank(rank.apply(placing));
            result.setRankStatus(result.getRank() != null ? RankStatus.RANKED
                    : rankStatus.apply(placing));
            if (purpose == RankingPurpose.FINAL) {
                result.setMedal(placing.medalsStated() ? placing.medal() : Medal.ofRank(result.getRank()));
            }
            result.setQualificationResult(purpose == RankingPurpose.QUALIFYING ? qualification.apply(placing) : null);
            apparatusResultRepository.save(result);
        }
    }

    /** The basis a ranking's rows state in an optional column: blank means printed, and the rows must all agree. */
    private static RankBasis rankBasis(List<ImportContext.ScorePlacing> group, String column,
            Function<ImportContext.ScorePlacing, RankBasis> stated) {
        RankBasis first = null;
        for (ImportContext.ScorePlacing placing : group) {
            RankBasis basis = Objects.requireNonNullElse(stated.apply(placing), RankBasis.PRINTED);
            if (first != null && basis != first) {
                throw new ImportException(placing.location() + ": " + column + " " + basis + " differs from " + first
                        + " on an earlier row of the same ranking");
            }
            first = basis;
        }
        return first;
    }

    /**
     * The optional {@code Rank Status}: why a score's {@code Rank} is blank (a third compatriot left out of a
     * final ranking the book prints in full, {@code NOC_LIMIT}). Blank, or {@code RANKED}, where it is ranked.
     */
    private static RankStatus rankStatus(CsvRow row, Integer rank) {
        RankStatus status = row.code("Rank Status", RankStatus::find);
        if (rank != null && status != null && status != RankStatus.RANKED) {
            throw row.error("Rank Status " + status + " is given with rank " + rank);
        }
        return rank != null || status == RankStatus.RANKED ? null : status;
    }

    /** The optional {@code Medal}: the medal the score won on its apparatus, where that isn't its rank's. */
    private static Medal medal(CsvRow row, Integer rank) {
        Medal medal = row.code("Medal", Medal::find);
        if (medal != null && rank == null) {
            throw row.error("Medal " + medal + " is given without a rank");
        }
        return medal;
    }

    private Routine routine(CsvRow row, String attempt) {
        Routine routine = new Routine(row.requiredCode("Status" + attempt, ScoreStatus::find));
        String difficulty = row.text("D" + attempt);
        if (difficulty != null && difficulty.startsWith("!")) {
            routine.setDifficultyInquiry(true);
            difficulty = difficulty.substring(1);
        }
        try {
            routine.setDifficulty(difficulty != null ? Double.valueOf(difficulty) : null);
        } catch (NumberFormatException e) {
            throw row.error("'D" + attempt + "' value '" + difficulty + "' is not valid");
        }
        routine.setExecution(row.decimal("E" + attempt));
        routine.setBonus(row.decimal("B" + attempt));
        routine.setPenalty(row.decimal("Penalty" + attempt));
        routine.setSjPenalty(row.decimal("SJ Penalty" + attempt));
        routine.setScore(row.decimal("Total" + attempt));
        for (Map.Entry<String, String> breakdown : BONUS_BREAKDOWN) {
            Double bonus = row.decimal(breakdown.getKey() + attempt);
            if (bonus != null) {
                routine.addBonusDetail(new BonusDetail(bonus, breakdown.getValue()));
            }
        }
        return routine;
    }
}

package doubletuck.meet.importer;

import doubletuck.meet.domain.AllAroundResult;
import doubletuck.meet.domain.Apparatus;
import doubletuck.meet.domain.ApparatusResult;
import doubletuck.meet.domain.Competition;
import doubletuck.meet.domain.CompetitionType;
import doubletuck.meet.domain.Discipline;
import doubletuck.meet.domain.Medal;
import doubletuck.meet.domain.QualificationResult;
import doubletuck.meet.domain.RankBasis;
import doubletuck.meet.domain.RankStatus;
import doubletuck.meet.domain.Ranking;
import doubletuck.meet.domain.RankingPurpose;
import doubletuck.meet.domain.RankingType;
import doubletuck.meet.domain.TeamResult;
import doubletuck.meet.repository.AllAroundResultRepository;
import doubletuck.meet.repository.ApparatusResultRepository;
import doubletuck.meet.repository.TeamResultRepository;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Imports {@code RANKING-*.csv} files: team standings (rows keyed by NOC),
 * all-around standings (rows keyed by bib), and a split competition's combined
 * apparatus standings (rows keyed by bib and apparatus). Each row names the
 * competition whose routines it ranks ({@code Competition}, {@code Part}) and the
 * ranking's {@code Purpose}: {@code QUALIFYING} in a {@code RANKING-QUAL-*} file,
 * {@code FINAL} in a {@code RANKING-FINAL-*} one, except a split competition's part
 * rows, whose daily standings are {@code INFORMATIONAL}.
 */
@Component
class RankingImporter {

    private final TeamResultRepository teamResultRepository;
    private final AllAroundResultRepository allAroundResultRepository;
    private final ApparatusResultRepository apparatusResultRepository;

    RankingImporter(TeamResultRepository teamResultRepository, AllAroundResultRepository allAroundResultRepository,
            ApparatusResultRepository apparatusResultRepository) {
        this.teamResultRepository = teamResultRepository;
        this.allAroundResultRepository = allAroundResultRepository;
        this.apparatusResultRepository = apparatusResultRepository;
    }

    void importFile(ImportContext context, String fileName) {
        RankingPurpose filePurpose = filePurpose(fileName);
        Map<Ranking, RankBasis> bases = new IdentityHashMap<>();
        for (CsvRow row : CsvRow.read(context.file(fileName))) {
            CompetitionType type = row.requiredCode("Competition", CompetitionType::find);
            Integer round = row.integer("Round");
            Integer part = row.integer("Part");
            List<Competition> competitions = context.competitionsForResults(type, round, part, row.integer("Match"),
                    row);
            RankingPurpose purpose = row.requiredCode("Purpose", RankingPurpose::find);
            RankingPurpose expected = part != null ? RankingPurpose.INFORMATIONAL : filePurpose;
            if (purpose != expected) {
                throw row.error("Purpose " + purpose + " should be " + expected + (part != null
                        ? " on a part's row" : " in a " + fileName.substring(fileName.indexOf("RANKING-"))));
            }
            Ranking ranking;
            if (row.hasColumn("Apparatus")) {
                Apparatus apparatus = row.requiredCode("Apparatus", Apparatus::find);
                ranking = context.ranking(competitions, RankingType.APPARATUS, apparatus, purpose);
                importApparatusResult(context, row, ranking);
            } else if (row.hasColumn("Bib")) {
                ranking = context.ranking(competitions, RankingType.AA, null, purpose);
                importAllAroundResult(context, row, ranking);
            } else {
                ranking = context.ranking(competitions, RankingType.TEAM, null, purpose);
                importTeamResult(context, row, ranking);
            }
            setRankBasis(row, ranking, bases);
        }
    }

    /** The optional {@code Rank Basis}: blank means printed, and a ranking's rows must all agree. */
    private static void setRankBasis(CsvRow row, Ranking ranking, Map<Ranking, RankBasis> bases) {
        RankBasis basis = Objects.requireNonNullElse(row.code("Rank Basis", RankBasis::find), RankBasis.PRINTED);
        RankBasis earlier = bases.putIfAbsent(ranking, basis);
        if (earlier != null && earlier != basis) {
            throw row.error("Rank Basis " + basis + " differs from " + earlier
                    + " on an earlier row of the same ranking");
        }
        ranking.setRankBasis(basis);
    }

    private void importTeamResult(ImportContext context, CsvRow row, Ranking ranking) {
        TeamResult result = new TeamResult();
        result.setRanking(ranking);
        // Optional: a team named apart from its NOC, where a NOC entered two (CAN 1, CAN 2)
        String noc = row.requiredText("NOC Code");
        result.setTeam(context.team(Objects.requireNonNullElse(row.text("Team"), noc), noc));
        result.setTotalScore(row.decimal("Total"));
        result.setSjPenalty(row.decimal("SJ Penalty"));
        result.setRank(row.integer("Rank"));
        result.setRankStatus(rankStatus(row, result.getRank()));
        result.setMedal(medal(row, ranking, result.getRank()));
        result.setQualificationResult(qualification(row, ranking));
        result.setNextCompetition(nextCompetition(context, row, result));
        context.getTeamResults().add(teamResultRepository.save(result));
        context.getReport().count("team results");

        // Not stored: kept to work out which scores counted toward the team total. A mixed team's
        // columns name the discipline too, both having floor: MAG FX Total, WAG FX Total
        for (Discipline discipline : context.isMixed() ? List.of(Discipline.MAG, Discipline.WAG)
                : Collections.<Discipline>singletonList(null)) {
            for (Apparatus apparatus : Apparatus.values()) {
                String column = (discipline != null ? discipline + " " : "") + apparatus.name() + " Total";
                Double total = row.decimal(column);
                if (total != null) {
                    context.getPublishedTeamTotals().add(new ImportContext.PublishedTeamTotal(result, discipline,
                            apparatus, total, row.location()));
                }
            }
        }
    }

    /**
     * The competition the optional {@code Next Round} and {@code Next Match} say the team went on to: a round or
     * match of the team final ({@code C4}). Null where both are blank.
     */
    private static Competition nextCompetition(ImportContext context, CsvRow row, TeamResult result) {
        Integer round = row.integer("Next Round");
        Integer match = row.integer("Next Match");
        if (round == null && match == null) {
            return null;
        }
        if (result.getQualificationResult() != QualificationResult.Q) {
            throw row.error("'Next Round' or 'Next Match' is given for a team that isn't marked Q");
        }
        List<Competition> next = context.competitionsForResults(CompetitionType.C4, round, null, match, row);
        if (next.size() != 1) {
            throw row.error("'Next Round' and 'Next Match' name " + next.size()
                    + " competitions; give the match the team went on to");
        }
        Competition competition = next.getFirst();
        if (result.getRanking().getCompetitions().contains(competition)) {
            throw row.error("'Next Round' and 'Next Match' name the competition this row ranks");
        }
        String noc = result.getTeam().getNoc();
        if (context.getScores().stream().noneMatch(score -> score.getCompetition().equals(competition)
                && score.getEntrant().getNoc().equals(noc))) {
            context.getReport().warn(row.location() + ": " + result.getTeam().getName()
                    + " has no scores in the competition it is said to go on to");
        }
        return competition;
    }

    private void importAllAroundResult(ImportContext context, CsvRow row, Ranking ranking) {
        AllAroundResult result = new AllAroundResult();
        result.setRanking(ranking);
        result.setEntrant(context.entrant(row));
        result.setTotalScore(row.decimal("Total"));
        result.setSjPenalty(row.decimal("SJ Penalty"));
        result.setRank(row.integer("Rank"));
        result.setRankStatus(rankStatus(row, result.getRank()));
        result.setMedal(medal(row, ranking, result.getRank()));
        result.setQualificationResult(qualification(row, ranking));
        context.getAllAroundResults().add(allAroundResultRepository.save(result));
        context.getReport().count("all-around results");
    }

    private void importApparatusResult(ImportContext context, CsvRow row, Ranking ranking) {
        ApparatusResult result = new ApparatusResult();
        result.setRanking(ranking);
        result.setEntrant(context.entrant(row));
        result.setTotalScore(row.decimal("Total"));
        result.setRank(row.integer("Rank"));
        result.setRankStatus(rankStatus(row, result.getRank()));
        result.setMedal(medal(row, ranking, result.getRank()));
        result.setQualificationResult(qualification(row, ranking));
        context.getApparatusResults().add(apparatusResultRepository.save(result));
        context.getReport().count("apparatus results");
    }

    private static RankingPurpose filePurpose(String fileName) {
        if (fileName.contains("-RANKING-QUAL-")) {
            return RankingPurpose.QUALIFYING;
        }
        if (fileName.contains("-RANKING-FINAL-")) {
            return RankingPurpose.FINAL;
        }
        throw new ImportException(fileName + ": a ranking file's name has RANKING-QUAL- or RANKING-FINAL-");
    }

    /** Blank when the row is ranked; otherwise required, saying why it isn't. */
    private static RankStatus rankStatus(CsvRow row, Integer rank) {
        RankStatus status = row.code("Rank Status", RankStatus::find);
        if (rank != null) {
            if (status != null && status != RankStatus.RANKED) {
                throw row.error("Rank Status " + status + " is given with rank " + rank);
            }
            return RankStatus.RANKED;
        }
        if (status == null || status == RankStatus.RANKED) {
            throw row.error("'Rank Status' is required where 'Rank' is blank");
        }
        return status;
    }

    /**
     * The medal the result won: the optional {@code Medal} column where the file has one (blank: none), otherwise
     * the medal of its rank. Only a final ranking gives medals.
     */
    private static Medal medal(CsvRow row, Ranking ranking, Integer rank) {
        boolean isFinal = ranking.getPurpose() == RankingPurpose.FINAL;
        if (!row.hasColumn("Medal")) {
            return isFinal ? Medal.ofRank(rank) : null;
        }
        Medal medal = row.code("Medal", Medal::find);
        if (medal != null && !isFinal) {
            throw row.error("Medal " + medal + " is on a " + ranking.getPurpose()
                    + " ranking; only a final ranking gives medals");
        }
        if (medal != null && rank == null) {
            throw row.error("Medal " + medal + " is given without a rank");
        }
        return medal;
    }

    /** Q/R/NR markers belong only to a ranking that qualifies for a later competition. */
    private static QualificationResult qualification(CsvRow row, Ranking ranking) {
        QualificationResult qualification = row.code("Qualification", QualificationResult::find);
        if (qualification != null && ranking.getPurpose() != RankingPurpose.QUALIFYING) {
            throw row.error("Qualification " + qualification + " is on a " + ranking.getPurpose()
                    + " ranking; only a qualifying ranking can carry qualification markers");
        }
        return qualification;
    }
}

package doubletuck.meet.service;

import doubletuck.meet.domain.Apparatus;
import doubletuck.meet.domain.ApparatusResult;
import doubletuck.meet.domain.CompetitionType;
import doubletuck.meet.domain.Medal;
import doubletuck.meet.domain.QualificationResult;
import doubletuck.meet.domain.RankBasis;
import doubletuck.meet.domain.Ranking;
import doubletuck.meet.domain.RankStatus;
import doubletuck.meet.domain.RankingPurpose;
import doubletuck.meet.domain.RankingType;
import doubletuck.meet.domain.Score;

import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

/**
 * A competition's apparatus rankings, looked up by score: the placing a score is published
 * with on its apparatus, and in qualification the ranking deciding the apparatus final.
 */
public final class ApparatusRanks {

    private record Key(Long entrantId, Apparatus apparatus, RankingPurpose purpose) {
    }

    private final CompetitionType type;
    private final Map<Key, ApparatusResult> results = new HashMap<>();
    private final Map<Apparatus, Map<RankingPurpose, RankBasis>> bases = new EnumMap<>(Apparatus.class);

    /**
     * @param results the results of the competition's apparatus rankings (others are ignored)
     */
    public ApparatusRanks(CompetitionType type, Collection<ApparatusResult> results) {
        this.type = type;
        for (ApparatusResult result : results) {
            Ranking ranking = result.getRanking();
            if (ranking.getType() == RankingType.APPARATUS) {
                this.results.put(new Key(result.getEntrant().getId(), ranking.getApparatus(),
                        ranking.getPurpose()), result);
                bases.computeIfAbsent(ranking.getApparatus(), apparatus -> new EnumMap<>(RankingPurpose.class))
                        .put(ranking.getPurpose(), ranking.getRankBasis());
            }
        }
    }

    /**
     * The placing a score is published with on its apparatus. A competition ranks an apparatus
     * once, except qualification's vault, ranked twice: the single-vault list (every vaulter, on
     * the first vault) gives the placing, and the two-vault list, which decides the final, the
     * {@link #qualificationRank}. Where a book prints no single-vault list (2026 Junior Pan
     * Americans), a vault score has no placing of its own.
     */
    public Integer rank(Score score) {
        ApparatusResult result = placing(score);
        return result == null ? null : result.getRank();
    }

    /**
     * Why the score's {@link #rank} is there or missing, from the same ranking; null where the source
     * doesn't say. The qualifying rank has none: two per country leaves it, marking the qualification NR.
     */
    public RankStatus rankStatus(Score score) {
        ApparatusResult result = placing(score);
        return result == null ? null : result.getRankStatus();
    }

    /** The medal the score won on its apparatus; null unless its {@link #rank} is in a final ranking. */
    public Medal medal(Score score) {
        ApparatusResult result = placing(score);
        return result == null ? null : result.getMedal();
    }

    /** How the apparatus's {@link #rank}s were set; null where its scores have no placing. */
    public RankBasis rankBasis(Apparatus apparatus) {
        Map<RankingPurpose, RankBasis> byPurpose = bases.getOrDefault(apparatus, Map.of());
        if (byPurpose.containsKey(RankingPurpose.FINAL)) {
            return byPurpose.get(RankingPurpose.FINAL);
        }
        if (byPurpose.containsKey(RankingPurpose.INFORMATIONAL)) {
            return byPurpose.get(RankingPurpose.INFORMATIONAL);
        }
        return apparatus == Apparatus.VT ? null : byPurpose.get(RankingPurpose.QUALIFYING);
    }

    /** How the apparatus's {@link #qualificationRank}s were set; null where no ranking decides its final. */
    public RankBasis qualificationRankBasis(Apparatus apparatus) {
        return type == CompetitionType.C1
                ? bases.getOrDefault(apparatus, Map.of()).get(RankingPurpose.QUALIFYING) : null;
    }

    private ApparatusResult placing(Score score) {
        ApparatusResult result = result(score, RankingPurpose.FINAL);
        if (result == null) {
            result = result(score, RankingPurpose.INFORMATIONAL);
        }
        if (result == null && score.getApparatus() != Apparatus.VT) {
            result = result(score, RankingPurpose.QUALIFYING);
        }
        return result;
    }

    public Integer qualificationRank(Score score) {
        ApparatusResult result = qualifying(score);
        return result == null ? null : result.getRank();
    }

    public QualificationResult qualification(Score score) {
        ApparatusResult result = qualifying(score);
        return result == null ? null : result.getQualificationResult();
    }

    private ApparatusResult qualifying(Score score) {
        return type == CompetitionType.C1 ? result(score, RankingPurpose.QUALIFYING) : null;
    }

    private ApparatusResult result(Score score, RankingPurpose purpose) {
        return results.get(new Key(score.getEntrant().getId(), score.getApparatus(), purpose));
    }
}

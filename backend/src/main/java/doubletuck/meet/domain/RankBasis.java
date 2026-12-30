package doubletuck.meet.domain;

import lombok.Getter;

/** How a ranking's ranks were set. */
@Getter
public enum RankBasis {

    PRINTED("Printed"),
    /**
     * At least one comes from another official source, or replaces a printed one: a bronze final's 1 and 2
     * stored as 3 and 4.
     */
    ADJUSTED("Adjusted"),
    /** Worked out from the meet's rules, where no source prints the ranking. */
    CALCULATED("Calculated");

    private final String longName;

    RankBasis(String longName) {
        this.longName = longName;
    }

    public static RankBasis find(String text) {
        if (text != null && !text.isEmpty()) {
            text = text.trim();
            for (RankBasis basis : RankBasis.values()) {
                if (basis.name().equalsIgnoreCase(text) || basis.longName.equalsIgnoreCase(text)) {
                    return basis;
                }
            }
        }
        return null;
    }
}

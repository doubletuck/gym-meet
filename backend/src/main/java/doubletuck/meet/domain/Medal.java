package doubletuck.meet.domain;

import lombok.Getter;
import org.jspecify.annotations.Nullable;

/**
 * The medal a result in a final ranking won. It usually follows from the rank, but where awards are
 * limited per country a third compatriot keeps the rank and the medal goes to the next athlete.
 */
@Getter
public enum Medal {

    GOLD("Gold"),
    SILVER("Silver"),
    BRONZE("Bronze");

    private final String longName;

    Medal(String longName) {
        this.longName = longName;
    }

    /** The medal of a final ranking's place where no limit per country moves it: null below third. */
    public static @Nullable Medal ofRank(@Nullable Integer rank) {
        return rank == null || rank < 1 || rank > 3 ? null : values()[rank - 1];
    }

    public static @Nullable Medal find(@Nullable String text) {
        if (text != null && !text.isEmpty()) {
            text = text.trim();
            for (Medal medal : Medal.values()) {
                if (medal.name().equalsIgnoreCase(text) || medal.longName.equalsIgnoreCase(text)) {
                    return medal;
                }
            }
        }
        return null;
    }
}

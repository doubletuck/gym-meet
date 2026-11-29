import type { Discipline, Standing } from "~/api/types";
import { APPARATUS_ORDER } from "./labels";

/** What made a title's finish worth noting. */
export type Finish =
  | { kind: "tied" } // two shared a medal: two golds, no silver
  | { kind: "tie-break" } // equal scores split by the tie-break rules
  | { kind: "close"; margin: number };

// A finish is close when the winner's margin is under a tenth per apparatus counted
const CLOSE_PER_APPARATUS = 0.1;

/** Whether a final's podium was tied, split on a tie-break or won narrowly; null otherwise. */
export function finishOf(standing: Standing, discipline: Discipline): Finish | null {
  if (standing.purpose !== "FINAL") {
    return null;
  }
  const placings = standing.placings.filter((placing) => placing.score != null);
  for (let i = 1; i < placings.length; i++) {
    const [above, below] = [placings[i - 1], placings[i]];
    if (above.rank === below.rank) {
      return { kind: "tied" };
    }
    if (above.score === below.score) {
      return { kind: "tie-break" };
    }
  }
  const [gold, next] = placings;
  if (gold?.rank !== 1 || next == null) {
    return null;
  }
  const apparatus = standing.type === "APPARATUS" ? 1 : APPARATUS_ORDER[discipline].length;
  const margin = Math.round((gold.score! - next.score!) * 1000) / 1000;
  return margin < CLOSE_PER_APPARATUS * apparatus ? { kind: "close", margin } : null;
}

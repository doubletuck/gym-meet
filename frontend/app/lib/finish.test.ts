import { describe, expect, it } from "vitest";

import type { Standing, StandingPlacing } from "~/api/types";
import { finishOf } from "./finish";

function placing(rank: number, score: number): StandingPlacing {
  return { rank, medal: null, athlete: null, team: `T${rank}`, noc: null, score };
}

function standing(
  type: Standing["type"],
  placings: StandingPlacing[],
  purpose: Standing["purpose"] = "FINAL",
): Standing {
  return { type, apparatus: type === "APPARATUS" ? "BB" : null, purpose, placings };
}

describe("finishOf", () => {
  it("marks equal scores split by the tie-break", () => {
    expect(finishOf(standing("APPARATUS", [placing(1, 14.566), placing(2, 14.566), placing(3, 14.3)]), "WAG")).toEqual({
      kind: "tie-break",
    });
    // Silver and bronze on the same score (2026 Worlds MAG high bar)
    expect(finishOf(standing("APPARATUS", [placing(1, 14.966), placing(2, 14.8), placing(3, 14.8)]), "MAG")).toEqual({
      kind: "tie-break",
    });
  });

  it("marks a shared medal", () => {
    expect(finishOf(standing("APPARATUS", [placing(1, 14.5), placing(1, 14.5), placing(3, 14.1)]), "WAG")).toEqual({
      kind: "tied",
    });
  });

  it("marks a win by under a tenth per apparatus counted", () => {
    expect(finishOf(standing("APPARATUS", [placing(1, 14.633), placing(2, 14.6)]), "MAG")).toEqual({
      kind: "close",
      margin: 0.033,
    });
    // A WAG team final counts four apparatus: 0.233 is close
    expect(finishOf(standing("TEAM", [placing(1, 165.764), placing(2, 165.531)]), "WAG")).toEqual({
      kind: "close",
      margin: 0.233,
    });
    expect(finishOf(standing("AA", [placing(1, 55.733), placing(2, 55.199)]), "WAG")).toBeNull();
    expect(finishOf(standing("APPARATUS", [placing(1, 15.333), placing(2, 14.833)]), "WAG")).toBeNull();
  });

  it("notes nothing about a qualifying ranking or a lone medallist", () => {
    expect(finishOf(standing("AA", [placing(1, 55.999)], "QUALIFYING"), "WAG")).toBeNull();
    expect(finishOf(standing("AA", [placing(3, 55.032)]), "WAG")).toBeNull();
  });
});

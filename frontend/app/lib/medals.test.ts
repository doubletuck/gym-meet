import { describe, expect, it } from "vitest";

import { medalTable } from "./medals";

describe("medalTable", () => {
  it("adds up divisions and ranks by golds, then silvers, then bronzes", () => {
    const rows = medalTable([
      {
        medals: [
          { noc: "USA", gold: 2, silver: 3, bronze: 2 },
          { noc: "ALG", gold: 2, silver: 0, bronze: 0 },
        ],
      },
      {
        medals: [
          { noc: "USA", gold: 1, silver: 0, bronze: 0 },
          { noc: "CHN", gold: 2, silver: 1, bronze: 1 },
        ],
      },
    ]);

    expect(rows.map((row) => [row.noc, row.gold, row.silver, row.bronze, row.total, row.rank])).toEqual([
      ["USA", 3, 3, 2, 8, 1],
      ["CHN", 2, 1, 1, 4, 2],
      ["ALG", 2, 0, 0, 2, 3],
    ]);
  });

  it("gives nations with the same medals the same rank", () => {
    const rows = medalTable([
      {
        medals: [
          { noc: "GRE", gold: 0, silver: 1, bronze: 0 },
          { noc: "BRA", gold: 1, silver: 0, bronze: 0 },
          { noc: "ITA", gold: 0, silver: 1, bronze: 0 },
          { noc: "NOR", gold: 0, silver: 0, bronze: 1 },
        ],
      },
    ]);

    expect(rows.map((row) => [row.noc, row.rank, row.tied])).toEqual([
      ["BRA", 1, false],
      ["GRE", 2, true],
      ["ITA", 2, true],
      ["NOR", 4, false],
    ]);
  });
});

import type { MedalCount } from "~/api/types";

export type MedalRow = MedalCount & { total: number; rank: number; tied: boolean };

/**
 * Medal counts added up across divisions and ranked: most golds, then silvers, then bronzes.
 * Nations with the same counts share a rank.
 */
export function medalTable(divisions: { medals: MedalCount[] }[]): MedalRow[] {
  const counts = new Map<string, MedalCount>();
  for (const { medals } of divisions) {
    for (const medal of medals) {
      const sum = counts.get(medal.noc) ?? { noc: medal.noc, gold: 0, silver: 0, bronze: 0 };
      counts.set(medal.noc, {
        noc: medal.noc,
        gold: sum.gold + medal.gold,
        silver: sum.silver + medal.silver,
        bronze: sum.bronze + medal.bronze,
      });
    }
  }
  const sorted = [...counts.values()].sort(
    (a, b) => b.gold - a.gold || b.silver - a.silver || b.bronze - a.bronze || a.noc.localeCompare(b.noc),
  );
  const same = (a: MedalCount, b: MedalCount | undefined) =>
    b != null && a.gold === b.gold && a.silver === b.silver && a.bronze === b.bronze;
  return sorted.map((count, index) => {
    const first = sorted.findIndex((other) => same(count, other));
    return {
      ...count,
      total: count.gold + count.silver + count.bronze,
      rank: first + 1,
      tied: same(count, sorted[index - 1]) || same(count, sorted[index + 1]),
    };
  });
}

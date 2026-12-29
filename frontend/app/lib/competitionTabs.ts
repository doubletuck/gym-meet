import type { Apparatus, CompetitionSummary, DivisionCompetitions } from "~/api/types";

/** One competition (or ranking) a tab opens: an apparatus's final, a round, a match, a part, or the tab's only one. */
export type TabMember = {
  slug: string;
  /** The apparatus, for an apparatus final or an apparatus-format meet's qualification */
  apparatus: Apparatus | null;
  /** "Round 1", "2 vs 5", "Part 2", "Combined"; empty for an apparatus, shown by its code, or a tab's only member */
  label: string;
};

/**
 * A tab on a division's results: a competition, or competitions read as one, each held on its own
 * apparatus (the apparatus finals), round (a mixed team final), match (a knockout) or part (a two-day final).
 */
export type CompetitionTab = {
  /** The same in every division that holds it ("qualification", "C3-apparatus"), to keep the tab on switching */
  key: string;
  label: string;
  members: TabMember[];
  startDate: string;
  endDate: string | null;
};

const SUFFIX_SLUG = /(-round-\d+)?(-part-\d+)?(-match-\d+)?$/;
// A stage with a name of its own is a tab apart from the other rounds
const MATCH_SLUG = /(-part-\d+)?(-match-\d+)?$/;
const SUFFIX_NAME = /(, Round \d+)?(, Part \d+)?(, Match \d+)?$/;

/**
 * "Qualification" for a Competition I named for the titles it decided and qualified
 * ("All-Around Final · Team and Apparatus Qualification"), else its name.
 */
function tabLabel(name: string, shortName: string): string {
  const base = name.replace(SUFFIX_NAME, "");
  return base.includes(" · ") ? shortName.replace(SUFFIX_NAME, "") : base;
}

/** What tells a competition apart within its tab. A named stage's round is the tab itself. */
function memberLabel({ stage, round, part, match, matchName }: CompetitionSummary): string {
  return [
    round != null && stage == null ? `Round ${round}` : null,
    part != null ? `Part ${part}` : null,
    match != null ? (matchName ?? `Match ${match}`) : null,
  ]
    .filter(Boolean)
    .join(", ");
}

/**
 * A division's results as tabs, in the order they're held: a ranking with no competition of its
 * own first (a mixed team's qualification), then each competition, with a meet's apparatus finals
 * (or apparatus-format qualification) as one tab, and a competition's rounds, matches or parts as one tab.
 * A stage the meet named (the Swiss Cup's "Semi-finals") has a tab of its own, under that name. A
 * split competition's combined standings, a ranking named like its parts, lead its parts' tab.
 */
export function competitionTabs(division: Pick<DivisionCompetitions, "rankings" | "competitions">): CompetitionTab[] {
  const tabs = new Map<string, CompetitionTab>();
  const add = (key: string, label: string, member: TabMember, startDate: string, endDate: string | null) => {
    const tab = tabs.get(key) ?? { key, label, members: [], startDate, endDate: null };
    tabs.set(key, tab);
    tab.members.push(member);
    const last = [tab.endDate ?? tab.startDate, endDate ?? startDate].sort().at(-1)!;
    tab.startDate = [tab.startDate, startDate].sort()[0];
    tab.endDate = last > tab.startDate ? last : null;
  };

  for (const competition of division.competitions) {
    const { slug, name, shortName, type, apparatus, stage, startDate, endDate } = competition;
    if (apparatus) {
      // Named for the apparatus as a whole, not its first ("Vault Qualification")
      const label = type === "C3" ? "Apparatus Finals" : shortName.replace(SUFFIX_NAME, "");
      add(`${type}-apparatus`, label, { slug, apparatus, label: "" }, startDate, endDate);
    } else {
      add(
        slug.replace(stage != null ? MATCH_SLUG : SUFFIX_SLUG, ""),
        // Matches whose names share no words are named for the title they're for ("Team Final")
        stage ?? tabLabel(competition.match != null ? shortName : name, shortName),
        { slug, apparatus: null, label: memberLabel(competition) },
        startDate,
        endDate,
      );
    }
  }
  const own: CompetitionTab[] = [];
  for (const ranking of division.rankings) {
    const member = { slug: ranking.slug, apparatus: null, label: "" };
    const parts = tabs.get(ranking.slug);
    if (parts) {
      parts.members.unshift({ ...member, label: "Combined" });
    } else {
      own.push({
        key: `ranking-${ranking.slug}`,
        label: ranking.name,
        members: [member],
        startDate: ranking.startDate,
        endDate: ranking.endDate,
      });
    }
  }
  return [...own, ...tabs.values()];
}

/** The tab holding the competition. */
export function tabOf(tabs: CompetitionTab[], slug: string): CompetitionTab | undefined {
  return tabs.find((tab) => tab.members.some((member) => member.slug === slug));
}

/**
 * The member a tab opens on: the apparatus the reader is viewing, so qualification's UB view opens
 * the uneven bars final, else the tab's first.
 */
export function memberFor(tab: CompetitionTab, view: string | null): TabMember {
  return tab.members.find((member) => member.apparatus != null && member.apparatus === view) ?? tab.members[0];
}

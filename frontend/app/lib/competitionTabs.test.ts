import { describe, expect, it } from "vitest";

import type { CompetitionSummary } from "~/api/types";
import { competition, division, ranking } from "~/test/fixtures";
import { competitionTabs, memberFor, tabOf } from "./competitionTabs";

const finals = (["VT", "UB", "BB", "FX"] as const).map((apparatus, index) =>
  competition({
    slug: `${apparatus.toLowerCase()}-final`,
    name: `${apparatus} Final`,
    shortName: "Final",
    type: "C3",
    apparatus,
    startDate: index < 2 ? "2026-10-24" : "2026-10-25",
  }),
);

describe("competitionTabs", () => {
  it("makes a tab of each competition, and one of the apparatus finals", () => {
    const tabs = competitionTabs(
      division([
        competition({ slug: "qualification", name: "Qualification", startDate: "2026-10-18", endDate: "2026-10-19" }),
        competition({ slug: "team-final", name: "Team Final", type: "C4", startDate: "2026-10-21" }),
        competition({
          slug: "all-around-final",
          name: "All-Around Final",
          shortName: "AA Final",
          type: "C2",
          startDate: "2026-10-23",
        }),
        ...finals,
      ]),
    );

    expect(tabs.map((tab) => tab.label)).toEqual([
      "Qualification",
      "Team Final",
      "All-Around Final",
      "Apparatus Finals",
    ]);
    expect(tabs[0]).toMatchObject({ key: "qualification", startDate: "2026-10-18", endDate: "2026-10-19" });
    expect(tabs[3]).toMatchObject({ key: "C3-apparatus", startDate: "2026-10-24", endDate: "2026-10-25" });
    expect(tabs[3].members.map((member) => member.apparatus)).toEqual(["VT", "UB", "BB", "FX"]);
  });

  it("calls a Competition I named for its titles qualification", () => {
    const [tab] = competitionTabs(
      division([
        competition({
          slug: "qualification",
          name: "All-Around Final · Team and Apparatus Qualification",
          shortName: "Qualification",
        }),
      ]),
    );

    expect(tab.label).toBe("Qualification");
  });

  it("makes one tab of an apparatus-format meet's qualifications", () => {
    const tabs = competitionTabs(
      division([
        competition({
          slug: "vault-qualification",
          name: "Vault Qualification",
          shortName: "Qualification",
          apparatus: "VT",
        }),
        competition({
          slug: "beam-qualification",
          name: "Balance Beam Qualification",
          shortName: "Qualification",
          apparatus: "BB",
        }),
        ...finals,
      ]),
    );

    expect(tabs.map((tab) => [tab.label, tab.members.length])).toEqual([
      ["Qualification", 2],
      ["Apparatus Finals", 4],
    ]);
  });

  it("puts a mixed team's qualification first and its final's rounds in one tab", () => {
    const qualification = ranking({
      slug: "qualification",
      name: "Qualification",
      discipline: "MIX",
      ageCategory: "JR",
      type: "TEAM",
      purpose: "QUALIFYING",
      startDate: "2026-11-07",
      endDate: "2026-11-08",
    });
    const rounds = [1, 2, 3].map((round) =>
      competition({
        slug: `team-final-round-${round}`,
        name: `Team Final, Round ${round}`,
        type: "C4",
        round,
        startDate: "2026-11-11",
      }),
    );

    const tabs = competitionTabs(division(rounds, [qualification], { discipline: "MIX", ageCategory: "JR" }));

    expect(tabs.map((tab) => tab.label)).toEqual(["Qualification", "Team Final"]);
    expect(tabs[1].members.map((member) => member.label)).toEqual(["Round 1", "Round 2", "Round 3"]);
    expect(tabs[1].endDate).toBeNull();
  });

  const round = (fields: Partial<CompetitionSummary> & Pick<CompetitionSummary, "slug" | "name">) =>
    competition({ type: "C4", discipline: "MIX", ...fields });

  it("gives each stage the meet named a tab, a round's matches in one", () => {
    const tabs = competitionTabs(
      division([
        competition({ slug: "qualification", name: "Preliminary Rounds", stage: "Preliminary Rounds" }),
        ...["2 vs 5", "3 vs 4"].map((matchName, index) =>
          round({
            slug: `team-final-round-1-match-${index + 1}`,
            name: `Knockout Round ${matchName}`,
            shortName: `Team Final, Round 1, Match ${index + 1}`,
            round: 1,
            match: index + 1,
            stage: "Knockout Round",
            matchName,
          }),
        ),
        round({ slug: "team-final-round-2", name: "Semi-finals", round: 2, stage: "Semi-finals" }),
        round({ slug: "team-final-round-3", name: "Final", round: 3, stage: "Final" }),
      ]),
    );

    expect(tabs.map((tab) => [tab.label, tab.members.map((member) => member.label)])).toEqual([
      ["Preliminary Rounds", [""]],
      ["Knockout Round", ["2 vs 5", "3 vs 4"]],
      ["Semi-finals", [""]],
      ["Final", [""]],
    ]);
  });

  it("names a tab for the title where its matches' names share no words", () => {
    const tabs = competitionTabs(
      division([
        round({
          slug: "team-final-match-1",
          name: "Gold",
          shortName: "Team Final, Match 1",
          match: 1,
          matchName: "Gold",
        }),
        round({ slug: "team-final-match-2", name: "Team Final, Match 2", shortName: "Team Final, Match 2", match: 2 }),
      ]),
    );

    expect(tabs.map((tab) => [tab.label, tab.members.map((member) => member.label)])).toEqual([
      ["Team Final", ["Gold", "Match 2"]],
    ]);
  });

  it("puts a split competition's combined standings before its parts, in their tab", () => {
    const name = "All-Around and Apparatus Final";
    const tabs = competitionTabs(
      division(
        [
          competition({ slug: "qualification", name: "Qualification", startDate: "2026-08-05" }),
          competition({
            slug: "all-around-and-apparatus-final-part-1",
            name: `${name}, Part 1`,
            part: 1,
            startDate: "2026-08-07",
          }),
          competition({
            slug: "all-around-and-apparatus-final-part-2",
            name: `${name}, Part 2`,
            part: 2,
            startDate: "2026-08-09",
          }),
        ],
        [ranking({ slug: "all-around-and-apparatus-final", name, startDate: "2026-08-07", endDate: "2026-08-09" })],
      ),
    );

    expect(tabs.map((tab) => tab.label)).toEqual(["Qualification", name]);
    expect(tabs[1].members.map((member) => [member.slug, member.label])).toEqual([
      ["all-around-and-apparatus-final", "Combined"],
      ["all-around-and-apparatus-final-part-1", "Part 1"],
      ["all-around-and-apparatus-final-part-2", "Part 2"],
    ]);
    expect(tabs[1]).toMatchObject({ startDate: "2026-08-07", endDate: "2026-08-09" });
  });
});

describe("tabOf and memberFor", () => {
  const tabs = competitionTabs(division([competition({ slug: "qualification", name: "Qualification" }), ...finals]));

  it("finds the tab holding a competition", () => {
    expect(tabOf(tabs, "bb-final")?.label).toBe("Apparatus Finals");
    expect(tabOf(tabs, "nothing")).toBeUndefined();
  });

  it("opens a tab on the apparatus being viewed, else its first", () => {
    expect(memberFor(tabs[1], "BB").slug).toBe("bb-final");
    expect(memberFor(tabs[1], "teams").slug).toBe("vt-final");
    expect(memberFor(tabs[0], "BB").slug).toBe("qualification");
  });
});

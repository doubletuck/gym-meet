import { render, screen, within } from "@testing-library/react";
import { MemoryRouter } from "react-router";
import { describe, expect, it } from "vitest";

import type { CompetitionOutcome, Standing, StandingPlacing } from "~/api/types";
import { competition, division, ranking } from "~/test/fixtures";
import { DivisionCard, participationText } from "./DivisionCard";

const MEDALS = ["GOLD", "SILVER", "BRONZE"] as const;

function athlete(
  rank: number,
  id: number,
  surname: string,
  noc: string,
  score: number,
  medal: StandingPlacing["medal"] = MEDALS[rank - 1] ?? null,
): StandingPlacing {
  return { rank, medal, athlete: { id, surname, givenName: "A" }, team: null, noc, score };
}

function outcome(competitionId: number, standings: Standing[], athletes = 0): CompetitionOutcome {
  return { competitionId, participation: { athletes, nations: 70, teams: 24, routines: 881 }, standings };
}

const qualification = competition({ slug: "qualification", name: "Qualification" });
const teamFinal = competition({ slug: "team-final", name: "Team Final", type: "C4" });
const beamFinal = competition({ slug: "beam-final", name: "Balance Beam Final", type: "C3", apparatus: "BB" });

const wag = division([qualification, teamFinal, beamFinal], [], {
  participation: { athletes: 199, nations: 70, teams: 24, routines: 881 },
  outcomes: [
    outcome(
      qualification.id,
      [
        {
          type: "TEAM",
          apparatus: null,
          purpose: "QUALIFYING",
          placings: [{ rank: 1, medal: null, athlete: null, team: "CHN", noc: "CHN", score: 164.996 }],
        },
        {
          type: "AA",
          apparatus: null,
          purpose: "QUALIFYING",
          placings: [athlete(1, 5, "Nemour", "ALG", 55.999, null)],
        },
      ],
      199,
    ),
    outcome(teamFinal.id, [
      {
        type: "TEAM",
        apparatus: null,
        purpose: "FINAL",
        placings: [
          { rank: 1, medal: "GOLD", athlete: null, team: "CHN", noc: "CHN", score: 165.764 },
          { rank: 2, medal: "SILVER", athlete: null, team: "USA", noc: "USA", score: 165.531 },
          { rank: 3, medal: "BRONZE", athlete: null, team: "JPN", noc: "JPN", score: 164.063 },
        ],
      },
    ]),
    outcome(beamFinal.id, [
      {
        type: "APPARATUS",
        apparatus: "BB",
        purpose: "FINAL",
        placings: [
          athlete(1, 5, "Nemour", "ALG", 14.566),
          athlete(2, 6, "Zhang", "CHN", 14.566),
          athlete(3, 7, "Saraiva", "BRA", 14.3),
        ],
      },
    ]),
  ],
});

function rowOf(name: string) {
  return screen.getByRole("link", { name }).closest("li")!;
}

describe("DivisionCard", () => {
  it("explains how the division was run, where that's recorded, linking to the published rules", () => {
    const rules = "Scores reset every round. Source: https://example.org/rules.pdf (section 7.4)";
    const { rerender } = render(<DivisionCard eventSlug="e" division={{ ...wag, rules }} />, { wrapper: MemoryRouter });

    expect(screen.getByText("Scores reset every round.")).toBeInTheDocument();
    const source = screen.getByRole("link", { name: "Read the published rules" });
    expect(source).toHaveAttribute("href", "https://example.org/rules.pdf");
    expect(source.closest("p")).toHaveTextContent("(section 7.4)");

    rerender(<DivisionCard eventSlug="e" division={wag} />);
    expect(screen.queryByText("How this competition works")).not.toBeInTheDocument();
  });

  it("counts who competed in the division", () => {
    render(
      <MemoryRouter>
        <DivisionCard eventSlug="2026-world-championships" division={wag} />
      </MemoryRouter>,
    );

    expect(screen.getByText("199 athletes · 70 nations · 24 teams")).toBeInTheDocument();
  });

  it("shows qualification's field and leaders", () => {
    render(
      <MemoryRouter>
        <DivisionCard eventSlug="2026-world-championships" division={wag} />
      </MemoryRouter>,
    );

    const row = within(rowOf("Qualification"));
    expect(row.getByText("199 athletes · 70 nations · 24 teams · 881 routines")).toBeInTheDocument();
    expect(row.getByText(/Top team/)).toHaveTextContent("Top team:China164.996");
    expect(row.getByRole("link", { name: "A Nemour" })).toHaveAttribute("href", "/athletes/5");
  });

  it("gives the bronze to the athlete ranked fourth, where awards are limited per country", () => {
    const podium: Standing = {
      type: "AA",
      apparatus: null,
      purpose: "FINAL",
      placings: [
        athlete(1, 1, "Shaarawy", "EGY", 74.532),
        athlete(2, 2, "Elsayed", "EGY", 71.797),
        athlete(4, 3, "Davies Vaneetvelde", "RSA", 70.164, "BRONZE"),
      ],
    };
    render(
      <MemoryRouter>
        <DivisionCard
          eventSlug="e"
          division={division([qualification], [], { outcomes: [outcome(qualification.id, [podium])] })}
        />
      </MemoryRouter>,
    );

    const medallists = within(rowOf("Qualification")).getAllByRole("listitem");
    expect(medallists[2]).toHaveTextContent("4, bronze medal");
    expect(medallists[2]).toHaveTextContent("Davies Vaneetvelde");
  });

  it("shows a final's podium, marking a close win", () => {
    render(
      <MemoryRouter>
        <DivisionCard eventSlug="2026-world-championships" division={wag} />
      </MemoryRouter>,
    );

    const row = within(rowOf("Team Final"));
    expect(row.getByText("Won by 0.233")).toBeInTheDocument();
    expect(row.getAllByTitle(/medal$/).map((medal) => medal.title)).toEqual([
      "Gold medal",
      "Silver medal",
      "Bronze medal",
    ]);
    expect(row.getByText("165.764")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Team Final" })).toHaveAttribute(
      "href",
      "/events/2026-world-championships/wag/sr/team-final",
    );
  });

  it("marks a tie-break", () => {
    render(
      <MemoryRouter>
        <DivisionCard eventSlug="2026-world-championships" division={wag} />
      </MemoryRouter>,
    );

    expect(within(rowOf("Balance Beam Final")).getByText("Tie-break")).toBeInTheDocument();
  });

  it("lists each title's winner where a competition decided several", () => {
    const final = competition({ slug: "team-and-all-around-final", name: "Team and All-Around Final" });
    const oceania = division([final], [], {
      outcomes: [
        outcome(
          final.id,
          [
            {
              type: "TEAM",
              apparatus: null,
              purpose: "FINAL",
              placings: [{ rank: 1, medal: "GOLD", athlete: null, team: "AUS", noc: "AUS", score: 156.497 }],
            },
            { type: "AA", apparatus: null, purpose: "FINAL", placings: [athlete(1, 9, "Whitehead", "AUS", 50.998)] },
          ],
          10,
        ),
      ],
    });
    render(
      <MemoryRouter>
        <DivisionCard eventSlug="2026-oceania-championships-sr" division={oceania} />
      </MemoryRouter>,
    );

    const lines = within(rowOf("Team and All-Around Final")).getAllByRole("listitem");
    expect(lines.map((line) => line.textContent)).toEqual([
      "Team1, gold medalAustralia156.497",
      "AA1, gold medalA WhiteheadAUSAustralia50.998",
    ]);
  });
});

describe("participationText", () => {
  it("leaves out the nation where everyone shares it, and teams where none were ranked", () => {
    expect(participationText({ athletes: 51, nations: 1, teams: 0, routines: 475 })).toBe("51 athletes");
    expect(participationText({ athletes: 1, nations: 2, teams: 1, routines: 4 })).toBe(
      "1 athlete · 2 nations · 1 team",
    );
  });
});

describe("DivisionCard's rankings and titles", () => {
  it("lists a split competition's combined standings before its parts, with their field and podium", () => {
    const name = "All-Around and Apparatus Final";
    const part1 = competition({ slug: "final-part-1", name: `${name}, Part 1`, part: 1, startDate: "2026-08-06" });
    const part2 = competition({ slug: "final-part-2", name: `${name}, Part 2`, part: 2, startDate: "2026-08-08" });
    const combined = ranking({ slug: "final", name, startDate: "2026-08-06", endDate: "2026-08-08" });
    const us = division([part1, part2], [combined], {
      rankingOutcomes: [
        {
          rankingId: combined.id,
          participation: { athletes: 30, nations: 1, teams: 0, routines: 340 },
          standings: [
            {
              type: "AA",
              apparatus: null,
              purpose: "FINAL",
              placings: [
                athlete(1, 1, "Richard", "USA", 170.015),
                athlete(2, 2, "Malone", "USA", 168.2),
                athlete(3, 3, "Juda", "USA", 166.1),
              ],
            },
          ],
        },
      ],
    });
    render(
      <MemoryRouter>
        <DivisionCard eventSlug="2026-us-championships" division={us} />
      </MemoryRouter>,
    );

    expect(screen.getAllByRole("link", { name: /Final/ }).map((link) => link.textContent)).toEqual([
      name,
      `${name}, Part 1`,
      `${name}, Part 2`,
    ]);
    const row = within(rowOf(name));
    expect(row.getByText("30 athletes · 340 routines")).toBeInTheDocument();
    expect(row.getAllByTitle(/medal$/)).toHaveLength(3);
    expect(row.getByText("170.015")).toBeInTheDocument();
    expect(screen.getByRole("link", { name })).toHaveAttribute("href", "/events/2026-us-championships/wag/sr/final");
  });

  it("shows the division's own title where it isn't the event's", () => {
    render(
      <MemoryRouter>
        <DivisionCard
          eventSlug="2026-european-championships"
          eventTitle="2026 European Championships"
          division={{ ...wag, title: "37th Senior European Championships" }}
        />
        <DivisionCard
          eventSlug="2026-european-championships"
          eventTitle="2026 European Championships"
          division={{ ...wag, title: "2026 European Championships" }}
        />
      </MemoryRouter>,
    );

    expect(screen.getAllByText(/European Championships/).map((title) => title.textContent)).toEqual([
      "37th Senior European Championships",
    ]);
  });
});

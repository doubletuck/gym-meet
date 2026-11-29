import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import type { DivisionHighlights, MedalCount } from "~/api/types";
import { MedalSummary } from "./MedalSummary";

function division(discipline: DivisionHighlights["discipline"], medals: MedalCount[]): DivisionHighlights {
  return { discipline, ageCategory: "SR", medals, apparatus: [] };
}

const nations = ["USA", "CHN", "JPN", "ARM", "ALG", "BRA", "TPE", "RUS", "GBR", "ITA"];

describe("MedalSummary", () => {
  it("ranks the event's nations, top eight first", () => {
    render(
      <MedalSummary
        divisions={[
          division(
            "MAG",
            nations.map((noc, index) => ({ noc, gold: 10 - index, silver: 0, bronze: 0 })),
          ),
          division("WAG", [{ noc: "ITA", gold: 0, silver: 1, bronze: 0 }]),
        ]}
      />,
    );

    expect(screen.getAllByRole("row")).toHaveLength(9);
    fireEvent.click(screen.getByRole("button", { name: "Show all 10 nations" }));
    expect(screen.getAllByRole("row")).toHaveLength(11);
    expect(screen.getAllByRole("row")[10]).toHaveTextContent("10Italy1102");
  });

  it("shows one division's medals", () => {
    render(
      <MedalSummary
        divisions={[
          division("MAG", [{ noc: "JPN", gold: 2, silver: 1, bronze: 0 }]),
          division("WAG", [
            { noc: "USA", gold: 2, silver: 3, bronze: 2 },
            { noc: "ALG", gold: 2, silver: 0, bronze: 0 },
          ]),
        ]}
      />,
    );

    fireEvent.click(screen.getByRole("button", { name: "WAG" }));
    expect(screen.getByRole("button", { name: "WAG" })).toHaveAttribute("aria-pressed", "true");
    expect(
      screen
        .getAllByRole("row")
        .slice(1)
        .map((row) => row.textContent),
    ).toEqual(["1United States2327", "2Algeria2002"]);
  });

  it("is left out where one nation won every medal", () => {
    const { container } = render(
      <MedalSummary divisions={[division("MAG", [{ noc: "USA", gold: 7, silver: 7, bronze: 7 }])]} />,
    );

    expect(container).toBeEmptyDOMElement();
  });
});

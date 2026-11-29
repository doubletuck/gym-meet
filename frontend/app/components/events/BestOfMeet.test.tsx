import { render, screen, within } from "@testing-library/react";
import { MemoryRouter } from "react-router";
import { describe, expect, it } from "vitest";

import type { DivisionHighlights, Spread } from "~/api/types";
import { BestOfMeet, scaleOf } from "./BestOfMeet";

function spread(fields: Partial<Spread> = {}): Spread {
  return { count: 199, min: 3.0, q1: 4.6, median: 5.0, q3: 5.4, max: 6.0, values: null, ...fields };
}

const wag: DivisionHighlights = {
  discipline: "WAG",
  ageCategory: "SR",
  medals: [],
  apparatus: [
    {
      apparatus: "FX",
      score: {
        value: 13.266,
        athletes: [
          { athlete: { id: 1, surname: "Ke", givenName: "Qinqin" }, noc: "CHN" },
          { athlete: { id: 2, surname: "Nemour", givenName: "Kaylia" }, noc: "ALG" },
        ],
      },
      difficulty: { value: 5.3, athletes: [{ athlete: { id: 1, surname: "Ke", givenName: "Qinqin" }, noc: "CHN" }] },
      execution: null,
      difficultySpread: spread(),
      executionSpread: spread({
        count: 3,
        min: 7.0,
        q1: 7.25,
        median: 7.5,
        q3: 7.75,
        max: 8.0,
        values: [7.0, 7.5, 8.0],
      }),
    },
  ],
};

describe("BestOfMeet", () => {
  it("shows each apparatus' best, naming the first of those tied and counting the rest", () => {
    render(
      <MemoryRouter>
        <BestOfMeet divisions={[wag]} />
      </MemoryRouter>,
    );

    const cells = within(screen.getByRole("table")).getAllByRole("cell");
    expect(cells[0]).toHaveTextContent("13.266");
    expect(within(cells[0]).getByRole("link", { name: "Qinqin Ke" })).toHaveAttribute("href", "/athletes/1");
    expect(within(cells[0]).getByTitle("Kaylia Nemour (ALG)")).toHaveTextContent("+1 more");
    expect(cells[1]).toHaveTextContent("5.3");
    expect(cells[2]).toHaveTextContent("–");
  });

  it("draws a box for a large field and dots for a small one", () => {
    const { container } = render(
      <MemoryRouter>
        <BestOfMeet divisions={[wag]} />
      </MemoryRouter>,
    );

    const [d, e] = screen.getAllByRole("img");
    expect(d).toHaveAccessibleName(
      "D score: lowest 3.000, middle half 4.600 to 5.400, median 5.000, highest 6.000, from 199 routines",
    );
    expect(d.querySelectorAll(".rounded-full")).toHaveLength(0);
    expect(e.querySelectorAll(".rounded-full")).toHaveLength(3);
    expect(container).toHaveTextContent("Spread of D and E scores in qualification");
  });

  it("shows nothing for an event without routines", () => {
    const { container } = render(<BestOfMeet divisions={[{ ...wag, apparatus: [] }]} />);

    expect(container).toBeEmptyDOMElement();
  });
});

describe("scaleOf", () => {
  it("spans whole points around every value", () => {
    expect(scaleOf([spread({ min: 2.9, max: 7.1 }), spread({ min: 3.2, max: 6.4 })])).toEqual({
      low: 2,
      high: 8,
      ticks: [2, 3, 4, 5, 6, 7, 8],
    });
  });

  it("ticks every other point over a wide range", () => {
    expect(scaleOf([spread({ min: 0.5, max: 9.9 })]).ticks).toEqual([0, 2, 4, 6, 8, 10]);
  });
});

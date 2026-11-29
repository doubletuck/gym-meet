import { fireEvent, render, screen, within } from "@testing-library/react";
import type { ReactElement } from "react";
import { MemoryRouter } from "react-router";
import { describe, expect, it, vi } from "vitest";

import type { AthleteSummary } from "~/api/types";
import type { AthleteFilters } from "~/lib/athleteFilters";
import { AthleteFilterBar } from "./AthleteFilterBar";
import { AthleteList } from "./AthleteList";
import { CountryFacets } from "./CountryFacets";
import { CountryGrid } from "./CountryGrid";

const inRouter = (ui: ReactElement) => render(<MemoryRouter>{ui}</MemoryRouter>);

const NO_FILTERS: AthleteFilters = { q: "", noc: null, discipline: null };

const countries = [
  { noc: "GBR", mag: 6, wag: 0 },
  { noc: "ALG", mag: 12, wag: 11 },
];

const nemour: AthleteSummary = {
  id: 7,
  surname: "Nemour",
  givenName: "Kaylia",
  discipline: "WAG",
  birthYear: 2006,
  noc: "ALG",
  otherNocs: ["FRA"],
  latestEvent: {
    slug: "2026-world-championships",
    title: "54th Artistic Gymnastics World Championships",
    shortName: "Worlds 2026",
    startDate: "2026-10-17",
    endDate: "2026-10-25",
  },
};

const jarman: AthleteSummary = {
  id: 8,
  surname: "Jarman",
  givenName: "Jake",
  discipline: "MAG",
  birthYear: null,
  noc: "GBR",
  otherNocs: [],
  latestEvent: null,
};

describe("CountryGrid", () => {
  it("opens each country's athletes, keeping the discipline, with how many it has", () => {
    inRouter(<CountryGrid countries={countries} filters={NO_FILTERS} />);

    const links = within(screen.getByRole("region", { name: "Browse by country" })).getAllByRole("link");
    expect(links.map((link) => link.textContent)).toEqual(["AlgeriaMAG 12 · WAG 11", "Great BritainMAG 6 · WAG 0"]);
    expect(links[0]).toHaveAttribute("href", "/?noc=alg");
  });

  it("shows only the countries with athletes in the discipline picked", () => {
    inRouter(<CountryGrid countries={countries} filters={{ ...NO_FILTERS, discipline: "WAG" }} />);

    const links = screen.getAllByRole("link");
    expect(links.map((link) => link.textContent)).toEqual(["AlgeriaWAG 11"]);
    expect(links[0]).toHaveAttribute("href", "/?noc=alg&d=wag");
  });
});

describe("AthleteList", () => {
  it("lists athletes of both disciplines together, each linking to their page", () => {
    inRouter(<AthleteList athletes={[nemour, jarman]} />);

    const links = screen.getAllByRole("link");
    expect(links.map((link) => link.getAttribute("href"))).toEqual(["/athletes/7", "/athletes/8"]);
    expect(links[0]).toHaveTextContent(
      "Kaylia NemourAlgeria, also France · WAGWomen's Artistic Gymnastics · b. 2006 · Worlds 2026",
    );
    // No birth year or meet known: only what is
    expect(links[1]).toHaveTextContent("Jake JarmanGreat Britain · MAGMen's Artistic Gymnastics");
    expect(links[1]).not.toHaveTextContent(/b\. |·.*·/);
  });
});

describe("AthleteFilterBar", () => {
  const bar = (filters: AthleteFilters, onChange = vi.fn(), hint?: string) =>
    render(<AthleteFilterBar text="" onTextChange={() => {}} hint={hint} filters={filters} onChange={onChange} />);

  it("changes the discipline", () => {
    const onChange = vi.fn();
    bar(NO_FILTERS, onChange);

    fireEvent.click(screen.getByRole("button", { name: "WAG" }));
    expect(onChange).toHaveBeenLastCalledWith({ ...NO_FILTERS, discipline: "WAG" });
  });

  it("shows the country picked beside the disciplines, and clears it when clicked", () => {
    const onChange = vi.fn();
    bar({ ...NO_FILTERS, noc: "GBR", discipline: "MAG" }, onChange);

    fireEvent.click(screen.getByRole("button", { name: "Clear country: Great Britain" }));
    expect(onChange).toHaveBeenLastCalledWith({ ...NO_FILTERS, discipline: "MAG" });
  });

  it("shows no country without one picked", () => {
    bar(NO_FILTERS);

    expect(screen.queryByRole("button", { name: /Clear country/ })).not.toBeInTheDocument();
    expect(screen.queryByRole("combobox")).not.toBeInTheDocument();
  });

  it("describes the search box with the hint beneath it", () => {
    bar(NO_FILTERS, vi.fn(), "Type at least 2 letters of a name, or pick a country below.");

    expect(screen.getByRole("searchbox", { name: "Search by name" })).toHaveAccessibleDescription(
      "Type at least 2 letters of a name, or pick a country below.",
    );
  });
});

describe("CountryFacets", () => {
  const countries = ["USA", "CHN", "KOR", "GBR", "JPN", "AUS", "BRA", "CAN"].map((noc, i) => ({ noc, count: 8 - i }));

  it("narrows to a country, showing the first six until asked for more", () => {
    const onPick = vi.fn();
    render(<CountryFacets countries={countries} onPick={onPick} />);

    const group = screen.getByRole("group", { name: "Narrow to a country" });
    expect(
      within(group)
        .getAllByRole("button")
        .map((button) => button.textContent),
    ).toEqual(["United States 8", "China 7", "Korea 6", "Great Britain 5", "Japan 4", "Australia 3", "+2 more"]);
    fireEvent.click(screen.getByRole("button", { name: "+2 more" }));
    expect(within(group).getAllByRole("button")).toHaveLength(8);
    fireEvent.click(screen.getByRole("button", { name: "Canada 1" }));
    expect(onPick).toHaveBeenCalledWith("CAN");
  });
});

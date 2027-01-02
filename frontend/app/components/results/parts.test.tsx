import { render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router";
import { describe, expect, it } from "vitest";

import type { Medal } from "~/api/types";
import { Country, Gymnast, MedalLimitNote, SourceNote, TeamName } from "./parts";

describe("Gymnast", () => {
  it("links the name to the athlete's page", () => {
    render(
      <MemoryRouter>
        <Gymnast athlete={{ id: 7, surname: "Nemour", givenName: "Kaylia" }} noc="ALG" />
      </MemoryRouter>,
    );

    expect(screen.getByRole("link", { name: "Kaylia Nemour" })).toHaveAttribute("href", "/athletes/7");
  });
});

describe("Country", () => {
  it("names the country after its flag", () => {
    const { container } = render(<Country noc="USA" />);

    expect(container).toHaveTextContent("United States");
    expect(container.querySelector("img")).toHaveAttribute("alt", "");
  });

  it("names the club in place of the country, which the flag stands for", () => {
    const { container } = render(<Country noc="USA" club="U of Michigan" />);

    expect(container).toHaveTextContent(/^U of Michigan$/);
    expect(screen.getByRole("img", { name: "United States" })).toHaveAttribute("title", "United States");
  });

  it("names the country after the club when there's no flag to stand for it", () => {
    const { container } = render(<Country noc="AIN1" club="Club X" />);

    expect(container).toHaveTextContent("Club X · Individual Neutral Athletes (AIN1)");
  });
});

describe("TeamName", () => {
  it("names a country's team by its country", () => {
    const { container } = render(<TeamName noc="JPN" team="JPN" />);

    expect(container).toHaveTextContent(/^Japan$/);
  });

  it("numbers a team where its country entered more than one, the flag standing for the country", () => {
    const { container } = render(<TeamName noc="CAN" team="CAN 2" />);

    expect(container).toHaveTextContent(/^Canada 2$/);
    expect(screen.getByRole("img", { name: "Canada" })).toBeInTheDocument();
  });

  it("names a team the organiser named otherwise as printed", () => {
    const { container } = render(<TeamName noc="CAN" team="Gymnix Club" />);

    expect(container).toHaveTextContent(/^Gymnix Club$/);
  });
});

describe("SourceNote", () => {
  it("says the ranks are as printed only when they are", () => {
    const { rerender, container } = render(<SourceNote eventTitle="DTB Cup" rankBasis="PRINTED" />);
    expect(container).toHaveTextContent("Ranks, ties and totals are shown as printed, not recalculated");

    rerender(<SourceNote eventTitle="DTB Cup" rankBasis="ADJUSTED" />);
    expect(container).toHaveTextContent("Not every rank is as printed");

    rerender(<SourceNote eventTitle="DTB Cup" rankBasis="CALCULATED" />);
    expect(container).toHaveTextContent("the ranks were calculated from the printed scores");
    expect(container).not.toHaveTextContent("as printed");
  });

  it("says nothing of ranks where the view has none", () => {
    const { container } = render(<SourceNote eventTitle="DTB Cup" rankBasis={null} />);
    expect(container).toHaveTextContent("Scores are shown as printed, not recalculated.");
    expect(container).not.toHaveTextContent(/ranks/i);
  });
});

describe("MedalLimitNote", () => {
  const text = /Medals were limited to two per country/;
  const placed = (...medals: (Medal | null)[]) => medals.map((medal, i) => ({ rank: i + 1, medal }));

  it("shows where the bronze went to a lower rank, or to no one", () => {
    const { rerender } = render(<MedalLimitNote rows={placed("GOLD", "SILVER", null, "BRONZE")} />);
    expect(screen.getByText(text)).toBeInTheDocument();

    rerender(<MedalLimitNote rows={placed("GOLD", "SILVER", null)} />);
    expect(screen.getByText(text)).toBeInTheDocument();
  });

  it("is left out where the first three ranks won the medals, tied or not, and where there are none", () => {
    const { rerender } = render(<MedalLimitNote rows={placed("GOLD", "SILVER", "BRONZE", null)} />);
    expect(screen.queryByText(text)).not.toBeInTheDocument();

    rerender(
      <MedalLimitNote
        rows={[
          { rank: 1, medal: "GOLD" },
          { rank: 2, medal: "SILVER" },
          { rank: 2, medal: "SILVER" },
          { rank: 4, medal: null },
          { rank: null, medal: null },
        ]}
      />,
    );
    expect(screen.queryByText(text)).not.toBeInTheDocument();

    rerender(<MedalLimitNote rows={placed(null, null, null)} />);
    expect(screen.queryByText(text)).not.toBeInTheDocument();
  });
});

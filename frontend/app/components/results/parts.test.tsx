import { render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router";
import { describe, expect, it } from "vitest";

import { Country, Gymnast, SourceNote, TeamName } from "./parts";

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
    const { rerender, container } = render(<SourceNote eventTitle="DTB Cup" />);
    expect(container).toHaveTextContent("shown as printed, not recalculated");

    rerender(<SourceNote eventTitle="DTB Cup" rankBasis="ADJUSTED" />);
    expect(container).toHaveTextContent("the ranks here are the final places those matches decided");

    rerender(<SourceNote eventTitle="DTB Cup" rankBasis="CALCULATED" />);
    expect(container).toHaveTextContent("were calculated from the printed scores");
    expect(container).not.toHaveTextContent("as printed");
  });
});

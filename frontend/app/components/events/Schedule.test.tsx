import { render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router";
import { describe, expect, it } from "vitest";

import { competition, division, event } from "~/test/fixtures";
import { Schedule } from "./Schedule";

describe("Schedule", () => {
  it("links each day's sessions, apparatus finals by apparatus", () => {
    render(
      <MemoryRouter>
        <Schedule
          event={event(
            [
              division([
                competition({ slug: "qualification", name: "Qualification", startDate: "2026-10-18" }),
                competition({
                  slug: "vault-final",
                  name: "Vault Final",
                  type: "C3",
                  apparatus: "VT",
                  startDate: "2026-10-24",
                }),
                competition({
                  slug: "bars-final",
                  name: "Bars Final",
                  type: "C3",
                  apparatus: "UB",
                  startDate: "2026-10-24",
                }),
              ]),
            ],
            { startDate: "2026-10-18", endDate: "2026-10-24" },
          )}
        />
      </MemoryRouter>,
    );

    const days = screen.getAllByRole("listitem");
    expect(days).toHaveLength(7);
    expect(days[1]).toHaveTextContent("Rest day");
    expect(screen.getByRole("link", { name: "Qualification" })).toHaveAttribute(
      "href",
      "/events/2026-world-championships/wag/sr/qualification",
    );
    expect(screen.getByRole("link", { name: "Uneven Bars" })).toHaveAttribute(
      "href",
      "/events/2026-world-championships/wag/sr/bars-final",
    );
  });

  it("is left out for a short meet", () => {
    const { container } = render(<Schedule event={event([], { startDate: "2026-05-08", endDate: "2026-05-10" })} />);

    expect(container).toBeEmptyDOMElement();
  });
});

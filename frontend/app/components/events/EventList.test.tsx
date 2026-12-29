import { fireEvent, render, screen, within } from "@testing-library/react";
import { MemoryRouter } from "react-router";
import { describe, expect, it, vi } from "vitest";

import { type EventFilters, NO_FILTERS } from "~/lib/eventFilters";
import { eventSummary } from "~/test/fixtures";
import { EventFilterBar } from "./EventFilterBar";
import { EventList } from "./EventList";

const worlds = eventSummary({ slug: "worlds", title: "World Championships" });
const baku = eventSummary({
  slug: "baku",
  title: "Apparatus World Cup",
  startDate: "2026-03-12",
  endDate: "2026-03-15",
  city: "Baku",
  countryCode: "AZE",
  level: "WORLD_CUP",
  divisions: [{ discipline: "WAG", ageCategory: "SR" }],
});

function list(filters: EventFilters, onClear = () => {}) {
  render(
    <MemoryRouter>
      <EventList events={[worlds, baku]} year={2026} filters={filters} onClear={onClear} />
    </MemoryRouter>,
  );
}

describe("EventList", () => {
  it("lists the year's events under the month they start in, each linking to its divisions' results", () => {
    list(NO_FILTERS);

    expect(screen.getByText("2 meets")).toBeInTheDocument();
    const october = screen.getByRole("region", { name: "October" });
    expect(within(october).getByRole("link", { name: "World Championships" })).toHaveAttribute(
      "href",
      "/events/worlds",
    );
    expect(within(october).getByRole("link", { name: /Men.s Artistic Gymnastics Senior/ })).toHaveAttribute(
      "href",
      "/events/worlds/mag/sr",
    );
    expect(within(screen.getByRole("region", { name: "March" })).getByText("Apparatus World Cup")).toBeInTheDocument();
  });

  it("shows how many events the filters leave, with a way to clear them", () => {
    const onClear = vi.fn();
    list({ ...NO_FILTERS, tiers: ["world-cup"] }, onClear);

    expect(screen.getByText("1 of 2 meets")).toBeInTheDocument();
    expect(screen.queryByRole("region", { name: "October" })).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole("button", { name: "Clear filters" }));
    expect(onClear).toHaveBeenCalled();
  });

  it("says which filters hide every event", () => {
    list({ ...NO_FILTERS, tiers: ["world-cup"], discipline: "MAG" });

    expect(screen.getByText("No meets in 2026 match these filters.")).toBeInTheDocument();
    expect(screen.getByText("Without the level filter, 1 meet would show.")).toBeInTheDocument();
    expect(screen.getByText("Without the MAG filter, 1 meet would show.")).toBeInTheDocument();
  });
});

describe("EventFilterBar", () => {
  function bar(filters: EventFilters) {
    const onChange = vi.fn();
    const onYearChange = vi.fn();
    const onTextChange = vi.fn();
    render(
      <EventFilterBar
        years={[2026, 2025]}
        year={2026}
        onYearChange={onYearChange}
        filters={filters}
        onChange={onChange}
        onTextChange={onTextChange}
        tierCounts={{ global: 1, continental: 0, "world-cup": 3, international: 0, national: 0 }}
      />,
    );
    return { onChange, onYearChange, onTextChange };
  }

  it("adds and removes level tiers, showing each one's count", () => {
    const { onChange } = bar({ ...NO_FILTERS, tiers: ["global"] });
    const levels = within(screen.getByRole("group", { name: "Level" }));

    expect(levels.getByRole("button", { name: "Global 1" })).toHaveAttribute("aria-pressed", "true");
    fireEvent.click(levels.getByRole("button", { name: "World Cup series 3" }));
    expect(onChange).toHaveBeenLastCalledWith({ ...NO_FILTERS, tiers: ["global", "world-cup"] });
    fireEvent.click(levels.getByRole("button", { name: "Global 1" }));
    expect(onChange).toHaveBeenLastCalledWith({ ...NO_FILTERS, tiers: [] });
  });

  it("offers mixed team events as MIXED", () => {
    const { onChange } = bar(NO_FILTERS);

    fireEvent.click(screen.getByRole("button", { name: "MIXED" }));

    expect(onChange).toHaveBeenLastCalledWith({ ...NO_FILTERS, discipline: "MIX" });
  });

  it("sets one discipline and age at a time, All turning them off", () => {
    const { onChange } = bar({ ...NO_FILTERS, discipline: "WAG" });

    const discipline = within(screen.getByRole("group", { name: "Discipline" }));
    expect(discipline.getByRole("button", { name: "WAG" })).toHaveAttribute("aria-pressed", "true");
    fireEvent.click(discipline.getByRole("button", { name: "All" }));
    expect(onChange).toHaveBeenLastCalledWith(NO_FILTERS);
    fireEvent.click(within(screen.getByRole("group", { name: "Age" })).getByRole("button", { name: "Junior" }));
    expect(onChange).toHaveBeenLastCalledWith({ ...NO_FILTERS, discipline: "WAG", age: "JR" });
  });

  it("changes the year and the search", () => {
    const { onYearChange, onTextChange } = bar(NO_FILTERS);

    fireEvent.change(screen.getByRole("combobox", { name: "Year" }), { target: { value: "2025" } });
    expect(onYearChange).toHaveBeenCalledWith(2025);
    fireEvent.change(screen.getByRole("searchbox", { name: "Search by name or place" }), {
      target: { value: "baku" },
    });
    expect(onTextChange).toHaveBeenCalledWith("baku");
  });
});

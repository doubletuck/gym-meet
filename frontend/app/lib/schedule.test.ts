import { describe, expect, it } from "vitest";

import { competition, division, event } from "~/test/fixtures";
import { daysBetween, scheduleOf } from "./schedule";

describe("scheduleOf", () => {
  const worlds = event(
    [
      division(
        [
          competition({ slug: "qualification", name: "Qualification", discipline: "MAG", startDate: "2026-10-17" }),
          competition({
            slug: "team-final",
            name: "Team Final",
            discipline: "MAG",
            type: "C4",
            startDate: "2026-10-20",
          }),
          competition({
            slug: "fx",
            name: "FX Final",
            discipline: "MAG",
            type: "C3",
            apparatus: "FX",
            startDate: "2026-10-24",
          }),
          competition({
            slug: "ph",
            name: "PH Final",
            discipline: "MAG",
            type: "C3",
            apparatus: "PH",
            startDate: "2026-10-24",
          }),
          competition({
            slug: "vt",
            name: "VT Final",
            discipline: "MAG",
            type: "C3",
            apparatus: "VT",
            startDate: "2026-10-25",
          }),
        ],
        [],
        { discipline: "MAG" },
      ),
      division([
        competition({ slug: "qualification", name: "Qualification", startDate: "2026-10-18" }),
        competition({ slug: "ub", name: "UB Final", type: "C3", apparatus: "UB", startDate: "2026-10-24" }),
      ]),
    ],
    { startDate: "2026-10-17", endDate: "2026-10-25" },
  );

  it("lists every day of the event, with nothing on a rest day", () => {
    const days = scheduleOf(worlds)!;

    expect(days.map((day) => day.day)).toEqual(daysBetween("2026-10-17", "2026-10-25"));
    expect(days.map((day) => day.items.length)).toEqual([1, 1, 0, 1, 0, 0, 0, 2, 1]);
  });

  it("groups a division's apparatus finals on a day", () => {
    const [mag, wag] = scheduleOf(worlds)![7].items;

    expect([mag.discipline, mag.label, mag.byApparatus]).toEqual(["MAG", "Finals", true]);
    expect(mag.competitions.map((c) => c.apparatus)).toEqual(["FX", "PH"]);
    expect([wag.discipline, wag.competitions.length]).toEqual(["WAG", 1]);
  });

  it("lists a split competition's parts, each on its day", () => {
    const us = event(
      [
        division([
          competition({ slug: "final-part-1", name: "All-Around Final, Part 1", part: 1, startDate: "2026-08-07" }),
          competition({ slug: "final-part-2", name: "All-Around Final, Part 2", part: 2, startDate: "2026-08-09" }),
        ]),
      ],
      { startDate: "2026-08-06", endDate: "2026-08-09" },
    );

    expect(scheduleOf(us)!.flatMap((day) => day.items.map((item) => item.label))).toEqual([
      "All-Around Final, Part 1",
      "All-Around Final, Part 2",
    ]);
  });

  it("leaves out a meet of three days or fewer", () => {
    expect(scheduleOf(event([], { startDate: "2026-05-08", endDate: "2026-05-10" }))).toBeNull();
  });
});

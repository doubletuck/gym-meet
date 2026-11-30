import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";

import { ApparatusTag } from "./ApparatusTag";

describe("ApparatusTag", () => {
  it("reads as the apparatus, the drawing beside its code left out", () => {
    const { container } = render(<ApparatusTag apparatus="PH" />);

    expect(screen.getByText("Pommel Horse")).toHaveClass("sr-only");
    expect(container.querySelector("svg")).toHaveAttribute("aria-hidden");
    expect(container.firstElementChild).toHaveClass("bg-app-ph");
  });

  it("shows the code it's given in place of the apparatus's own", () => {
    render(<ApparatusTag apparatus="FX">M FX</ApparatusTag>);

    expect(screen.getByText("M FX")).toBeInTheDocument();
  });
});

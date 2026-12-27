import { describe, expect, it } from "vitest";
import { isNavigationActive } from "./navigation";

describe("navigation active state", () => {
  it("activates only the overview link on the root route", () => {
    expect(isNavigationActive("/", "/")).toBe(true);
    expect(isNavigationActive("/issues", "/")).toBe(false);
  });

  it("keeps a section active for its nested routes without matching siblings", () => {
    expect(isNavigationActive("/issues/123/edit", "/issues")).toBe(true);
    expect(isNavigationActive("/issues-extra", "/issues")).toBe(false);
  });
});

import { describe, expect, it } from "vitest";
import { parseThemePreference, resolveTheme } from "../../src/utils/theme";
describe("appearance preferences", () => {
  it("defaults absent and invalid saved choices to light", () => {
    expect(parseThemePreference(null)).toBe("light");
    expect(parseThemePreference("invalid")).toBe("light");
    expect(parseThemePreference("dark")).toBe("dark");
    expect(parseThemePreference("system")).toBe("system");
  });
  it("respects explicit choices independently of the device", () => {
    expect(resolveTheme("light", true)).toBe("light");
    expect(resolveTheme("dark", false)).toBe("dark");
  });
  it("tracks the device only when system is selected", () => {
    expect(resolveTheme("system", true)).toBe("dark");
    expect(resolveTheme("system", false)).toBe("light");
  });
});

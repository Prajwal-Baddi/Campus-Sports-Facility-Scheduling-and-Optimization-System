export type ThemePreference = "light" | "dark" | "system";
export type Theme = "light" | "dark";
export const THEME_KEY = "campus-sport-theme";
export function parseThemePreference(value: string | null): ThemePreference {
  return value === "dark" || value === "system" ? value : "light";
}
export function resolveTheme(
  preference: ThemePreference,
  systemDark: boolean,
): Theme {
  return preference === "system" ? (systemDark ? "dark" : "light") : preference;
}

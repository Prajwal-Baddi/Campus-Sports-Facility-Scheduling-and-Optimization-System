import { Monitor, Moon, Sun } from "lucide-react";
import { useTheme } from "../context/ThemeContext";
const choices = [
  { value: "light", label: "Light", icon: Sun },
  { value: "dark", label: "Dark", icon: Moon },
  { value: "system", label: "System", icon: Monitor },
] as const;
export function ThemeSettings() {
  const { preference, setPreference } = useTheme();
  return (
    <section className="panel appearance-settings">
      <h2>Appearance</h2>
      <p>Choose how Campus Sport looks on this browser.</p>
      <fieldset>
        <legend className="sr-only">Color theme</legend>
        <div className="theme-options">
          {choices.map((choice) => (
            <label
              key={choice.value}
              className={`theme-option ${preference === choice.value ? "selected" : ""}`}
            >
              <input
                type="radio"
                name="color-theme"
                value={choice.value}
                checked={preference === choice.value}
                onChange={() => setPreference(choice.value)}
              />
              <choice.icon size={20} />
              <span>{choice.label}</span>
            </label>
          ))}
        </div>
      </fieldset>
      <p className="small-copy">
        System follows your device’s appearance. Your preference applies to the
        sign-in screens too.
      </p>
    </section>
  );
}

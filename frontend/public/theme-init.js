// Apply the saved appearance before React and the styles load.
(() => {
  let preference = "light";
  try {
    const saved = localStorage.getItem("campus-sport-theme");
    if (saved === "dark" || saved === "system") preference = saved;
  } catch {
    /* Storage may be disabled; keep the default appearance. */
  }
  const dark =
    preference === "dark" ||
    (preference === "system" &&
      window.matchMedia("(prefers-color-scheme: dark)").matches);
  document.documentElement.dataset.theme = dark ? "dark" : "light";
  document.documentElement.style.colorScheme = dark ? "dark" : "light";
})();

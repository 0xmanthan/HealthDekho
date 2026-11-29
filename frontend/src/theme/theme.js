// Light / dark theme. The choice is saved in localStorage; with no saved choice the
// operating system's setting (prefers-color-scheme) decides. index.html applies the theme
// before React loads so the page never flashes the wrong colours.
export const THEME_KEY = 'healthdekho.theme';

/** Saved choice wins; otherwise follow the system. Anything unexpected falls back to light. */
export function resolveTheme(saved, systemPrefersDark) {
  if (saved === 'light' || saved === 'dark') return saved;
  return systemPrefersDark ? 'dark' : 'light';
}

export function currentTheme() {
  return document.documentElement.dataset.theme === 'dark' ? 'dark' : 'light';
}

export function applyTheme(theme) {
  document.documentElement.dataset.theme = theme;
  try {
    localStorage.setItem(THEME_KEY, theme);
  } catch {
    // storage blocked (private mode): the theme still applies for this page
  }
}

export type Product = "server" | "extension";

export interface ReleaseNote {
  version: string;
  date: string | null;
  zh: string;
  en: string;
  prerelease?: boolean;
}

export function versionNumber(value?: string): string {
  return value?.trim().match(/^v?(\d+\.\d+\.\d+)$/)?.[1] || "";
}

export function compareVersions(a: string, b: string): number {
  return a.localeCompare(b, "en", { numeric: true });
}

export const seenVersionKey = "huntly.lastViewedVersion";

export function updateVersionNotice(version: string, viewingAbout: boolean): boolean {
  const current = versionNumber(version);
  if (!current) return false;
  try {
    const seen = versionNumber(localStorage.getItem(seenVersionKey));
    if (seen && compareVersions(current, seen) <= 0) return false;
    if (seen && !viewingAbout) return true;
    localStorage.setItem(seenVersionKey, current);
  } catch {
    // Private browsing may disable storage.
  }
  return false;
}

const prefixes = { server: "v", extension: "ext/v" };

export function releaseUrl(product: Product, version: string) {
  return "https://github.com/lcomplete/huntly/releases/tag/" + prefixes[product] + version;
}

interface GitHubRelease {
  tag_name: string;
  prerelease: boolean;
  draft: boolean;
}

async function getReleaseData<T>(url: string): Promise<T> {
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), 12000);
  try {
    const response = await fetch(url, {
      credentials: "omit", referrerPolicy: "no-referrer", cache: "no-cache", signal: controller.signal
    });
    if (!response.ok) throw new Error(String(response.status));
    return await response.json();
  } finally {
    clearTimeout(timeout);
  }
}

export async function checkRelease(product: Product): Promise<string> {
  const releases = await getReleaseData<GitHubRelease[]>("https://api.github.com/repos/lcomplete/huntly/releases?per_page=100");
  const prefix = prefixes[product];
  const versions = releases
    .filter(r => !r.draft && !r.prerelease && r.tag_name.startsWith(prefix))
    .map(r => versionNumber(r.tag_name.slice(prefix.length)))
    .filter(Boolean);
  if (!versions.length) throw new Error("No stable release found");
  return versions.sort(compareVersions).pop();
}

// Extension releases can ship independently of the website's bundled history.
export async function newerNotes(product: Product, latest: string, bundled: string): Promise<ReleaseNote[]> {
  const tag = prefixes[product] + latest;
  const catalog = await getReleaseData<Record<Product, ReleaseNote[]>>(
    `https://raw.githubusercontent.com/lcomplete/huntly/refs/tags/${tag}/app/client/src/pages/settings/releaseNotes.json`
  );
  return catalog[product].filter(note =>
    typeof note.version === "string" && !!versionNumber(note.version) &&
    compareVersions(note.version, bundled) > 0 && compareVersions(note.version, latest) <= 0 &&
    typeof note.en === "string" && typeof note.zh === "string" && typeof note.date === "string");
}

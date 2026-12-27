import { checkRelease, compareVersions, newerNotes, seenVersionKey, updateVersionNotice, versionNumber } from "./releases";
import notes from "../pages/settings/releaseNotes.json";

const originalFetch = global.fetch;
afterEach(() => {
  global.fetch = originalFetch;
  localStorage.removeItem(seenVersionKey);
});

test("first visit establishes a baseline and only About acknowledges an upgrade", () => {
  expect(updateVersionNotice("v0.6.9", false)).toBe(false);
  expect(updateVersionNotice("0.6.10", false)).toBe(true);
  expect(updateVersionNotice("v0.6.10", false)).toBe(true);
  expect(localStorage.getItem(seenVersionKey)).toBe("0.6.9");
  expect(updateVersionNotice("v0.6.10", true)).toBe(false);
  expect(updateVersionNotice("v0.6.10", false)).toBe(false);
  expect(updateVersionNotice("v0.6.8", true)).toBe(false);
  expect(updateVersionNotice("v.dev", false)).toBe(false);
  expect(localStorage.getItem(seenVersionKey)).toBe("0.6.10");
});

test("stable checks compare numbers and keep extension and server tags separate", async () => {
  const data = [
    { tag_name: "v2.0.0", prerelease: true }, { tag_name: "ext/v3.1.1", draft: true },
    { tag_name: "v1.2.10" }, { tag_name: "v1.2.9" }, { tag_name: "ext/v0.7.9" },
    { tag_name: "ext/v0.8.1-beta" }, { tag_name: "tauri/v2.0.0" }
  ];
  global.fetch = jest.fn().mockResolvedValue({ ok: true, json: async () => data });
  expect(await checkRelease("server")).toBe("1.2.10");
  expect(await checkRelease("extension")).toBe("0.7.9");
});

test("an unavailable feed or a missing product does not claim the installed build is current", async () => {
  global.fetch = jest.fn().mockResolvedValueOnce({ ok: false, status: 403 })
    .mockResolvedValueOnce({ ok: true, json: async () => [{ tag_name: "v0.7.1" }] });
  await expect(checkRelease("server")).rejects.toThrow();
  await expect(checkRelease("extension")).rejects.toThrow();
});

test("a newer extension tag adds only the missing bilingual entries for that product", async () => {
  const next = { ...notes.extension[0], version: "0.8.0" };
  const existing = { ...notes.extension[0], version: "0.7.0" };
  const future = { ...notes.extension[0], version: "0.9.0" };
  global.fetch = jest.fn().mockResolvedValue({ ok: true, json: async () => ({
    extension: [future, next, existing], server: [next]
  }) });
  expect(await newerNotes("extension", "0.8.0", "0.7.0")).toEqual([next]);
  expect(global.fetch).toHaveBeenCalledWith(expect.stringContaining("/refs/tags/ext/v0.8.0/"), expect.anything());
});

test("each product has bilingual notes in decreasing version order", () => {
  for (const entries of [notes.server, notes.extension]) {
    entries.forEach((note, index) => {
      expect(versionNumber(note.version)).toBe(note.version);
      expect(note.zh).toMatch(/[\u4e00-\u9fff]/);
      expect(note.en).toMatch(/[a-z]/i);
      if (index) expect(compareVersions(entries[index - 1].version, note.version)).toBeGreaterThan(0);
    });
  }
});

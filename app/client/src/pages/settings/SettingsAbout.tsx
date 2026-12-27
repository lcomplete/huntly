import { useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { useQuery } from "@tanstack/react-query";
import { Alert, Button, Tab, Tabs, TextField } from "@mui/material";
import InfoOutlinedIcon from "@mui/icons-material/InfoOutlined";
import ExtensionOutlinedIcon from "@mui/icons-material/ExtensionOutlined";
import OpenInNewIcon from "@mui/icons-material/OpenInNew";
import RefreshIcon from "@mui/icons-material/Refresh";
import MainContainer from "../../components/MainContainer";
import SubHeader from "../../components/SubHeader";
import { APP_VERSION } from "../../env";
import { checkRelease, compareVersions, newerNotes, Product, ReleaseNote, releaseUrl, versionNumber } from "../../domain/releases";
import notes from "./releaseNotes.json";
import "../../styles/settings.css";

const store = "https://chromewebstore.google.com/detail/huntly/cphlcmmpbdkadofgcedjgfblmiklbokm";

function installedExtension() {
  return versionNumber(document.querySelector<HTMLMetaElement>("meta[data-huntly='1']")?.dataset.extensionVersion);
}

function VersionPanel({ product }: { product: Product }) {
  const { t, i18n } = useTranslation("settings");
  const [detected, setDetected] = useState(installedExtension);
  const [manual, setManual] = useState("");
  const [showAll, setShowAll] = useState(false);
  const extension = product === "extension";
  const current = extension ? detected || versionNumber(manual) : versionNumber(APP_VERSION);
  const language = i18n.language.toLowerCase().startsWith("zh") ? "zh" : "en";
  const check = useQuery(["release", product], () => checkRelease(product), { enabled: false, retry: false });
  const latest = check.data;
  const available = current && latest && compareVersions(latest, current) > 0;
  const bundled = notes[product][0].version;
  const updates = useQuery(["release-notes", product, latest], () => newerNotes(product, latest, bundled), {
    enabled: !!latest && compareVersions(latest, bundled) > 0, retry: false, staleTime: Infinity
  });
  const history: ReleaseNote[] = [...(updates.data || []), ...notes[product]];

  useEffect(() => {
    if (!extension) return;
    const read = () => setDetected(installedExtension());
    read();
    window.addEventListener("huntly:extension-version", read);
    return () => window.removeEventListener("huntly:extension-version", read);
  }, [extension]);

  return <section role="tabpanel">
    <div className="flex flex-col gap-4 py-6 sm:flex-row sm:items-center sm:justify-between">
      <div className="flex items-center gap-3">
        {extension ? <ExtensionOutlinedIcon className="text-blue-500" sx={{ fontSize: 44 }} /> :
          <img src="/android-chrome-192x192.png" width={44} height={44} alt="" />}
        <div>
          <h2 className="m-0 text-lg font-semibold text-slate-800">
            {extension ? t("huntlyExtension") : "Huntly"} {current ? "v" + current : !extension && APP_VERSION}
          </h2>
          <a className="inline-flex items-center gap-1 text-sm text-blue-600 hover:underline" target="_blank"
            rel="noopener noreferrer" href={extension ? store : "https://github.com/lcomplete/huntly"}>
            {extension ? "Chrome Web Store" : "GitHub"} <OpenInNewIcon sx={{ fontSize: 14 }} />
          </a>
        </div>
      </div>
      <Button variant="outlined" startIcon={<RefreshIcon />} disabled={check.isFetching}
        onClick={() => check.refetch()}>
        {t(check.isFetching ? "checkingUpdates" : "checkUpdates")}
      </Button>
    </div>
    {extension && !detected && <div className="mb-4 flex flex-col gap-3 sm:flex-row sm:items-center">
      <p className="m-0 flex-1 text-sm leading-relaxed text-slate-600">{t("extensionUnknown")}</p>
      <TextField size="small" label={t("installedVersion")} value={manual} placeholder="0.6.1"
        onChange={e => setManual(e.target.value)} error={!!manual && !current} />
    </div>}
    {check.isError ? <Alert severity="warning">{t("updateCheckFailed")}</Alert> :
      latest && <Alert severity={available || !current ? "info" : "success"} role="status">
        {t(!current ? "latestRelease" : available ? "updateAvailable" : "noUpdates", { version: latest })}{" "}
        <a className="underline" href={releaseUrl(product, latest)} target="_blank" rel="noopener noreferrer">
          {t("viewRelease")}
        </a>
      </Alert>}
    <h3 className="mt-3 mb-1 text-base font-semibold text-slate-800">{t("releaseNotes")}</h3>
    {(showAll ? history : history.slice(0, 5)).map(note =>
      <article key={note.version} className="border-b border-slate-100 py-4">
        <div className="flex flex-wrap items-center gap-2">
          {note.date ? <a href={releaseUrl(product, note.version)} target="_blank" rel="noopener noreferrer"
            className="inline-flex items-center gap-1 font-semibold text-blue-600 hover:underline">
            v{note.version} <OpenInNewIcon sx={{ fontSize: 14 }} />
          </a> : <span className="font-semibold text-slate-800">v{note.version}</span>}
          {current === note.version && <span className="rounded bg-blue-50 px-2 py-1 text-xs text-blue-700">{t("currentVersion")}</span>}
          {note.prerelease && <span className="text-xs text-slate-500">{t("prerelease")}</span>}
          {note.date ? <time className="ml-auto text-xs text-slate-500" dateTime={note.date}>
            {new Date(note.date).toLocaleDateString(language === "zh" ? "zh-CN" : "en-US",
              { year: "numeric", month: "short", day: "numeric", timeZone: "UTC" })}
          </time> : <span className="ml-auto text-xs text-slate-500">{t("unreleased")}</span>}
        </div>
        <p className="mt-2 mb-0 text-sm leading-relaxed text-slate-600">{note[language]}</p>
      </article>
    )}
    {history.length > 5 && <div className="mt-3 text-center">
      <Button sx={{ textTransform: "none" }} onClick={() => setShowAll(!showAll)}>
        {showAll ? t("showRecentReleases") : t("allReleases", { count: history.length })}
      </Button>
    </div>}
  </section>;
}

export default function SettingsAbout() {
  const { t } = useTranslation("settings");
  const [product, setProduct] = useState<Product>("server");
  return (
    <MainContainer>
      <SubHeader documentTitle={t("about")} navLabel={{ labelText: t("about"), labelIcon: InfoOutlinedIcon }}
        buttonOptions={{ markRead: false }} />
      <div className="settings-page-content p-6 max-w-4xl">
        <div className="settings-card">
          <Tabs value={product} onChange={(_, value) => setProduct(value)} aria-label={t("about")}
            sx={{ borderBottom: 1, borderColor: "divider", "& .MuiTab-root": { textTransform: "none" } }}>
            <Tab value="server" label="Huntly" />
            <Tab value="extension" label={t("browserExtension")} />
          </Tabs>
          <VersionPanel key={product} product={product} />
        </div>
      </div>
    </MainContainer>
  );
}

import { useRef } from "react";
import { Button } from "@mui/material";
import ChatOutlinedIcon from "@mui/icons-material/ChatOutlined";
import ContentCopyIcon from "@mui/icons-material/ContentCopy";
import OpenInNewIcon from "@mui/icons-material/OpenInNew";
import { useSnackbar } from "notistack";
import { useTranslation } from "react-i18next";
import SettingSectionTitle from "./SettingSectionTitle";

export default function AiAccessGuide() {
  const { t } = useTranslation(["settings", "common"]);
  const { enqueueSnackbar } = useSnackbar();
  const example = useRef<HTMLParagraphElement>(null);
  const url = new URL("/ai", window.location.origin).href;
  const prompt = t("settings:aiPrompt", { url });

  async function copyPrompt() {
    try {
      if (navigator.clipboard) {
        await navigator.clipboard.writeText(prompt);
      } else {
        // The Clipboard API is unavailable on plain HTTP LAN addresses.
        const selection = window.getSelection();
        if (!selection || !example.current) throw new Error();
        selection.selectAllChildren(example.current);
        if (!document.execCommand("copy")) throw new Error();
        selection.removeAllRanges();
      }
      enqueueSnackbar(t("common:copySuccess"), { variant: "success" });
    } catch {
      enqueueSnackbar(t("common:copyFailed"), { variant: "error" });
    }
  }

  return (
    <section>
      <SettingSectionTitle first icon={ChatOutlinedIcon}>{t("settings:aiAsk")}</SettingSectionTitle>
      <p className="text-sm leading-relaxed text-slate-600">
        {t("settings:aiAskHint")}{" "}
        <a className="inline-flex items-center gap-1 text-blue-600 hover:underline" href={url} target="_blank" rel="noopener noreferrer">
          {t("settings:aiGuide")} <OpenInNewIcon sx={{ fontSize: 14 }} />
        </a>
      </p>
      <div className="mt-3 flex flex-col gap-4 rounded-lg bg-slate-50 p-4 sm:flex-row sm:items-center">
        <p ref={example} className="m-0 min-w-0 flex-1 select-all break-words text-sm leading-relaxed text-slate-800">{prompt}</p>
        <Button variant="contained" size="small" disableElevation startIcon={<ContentCopyIcon />} onClick={copyPrompt}
          sx={{ textTransform: "none" }}>
          {t("settings:aiCopyPrompt")}
        </Button>
      </div>
    </section>
  );
}

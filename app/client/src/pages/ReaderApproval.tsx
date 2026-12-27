import { Alert, Button, Paper } from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";

async function read<T>(url: string, body?: object): Promise<T> {
  const response = await fetch(url, body ? {
    method: "POST", headers: { "Content-Type": "application/json" },
    referrerPolicy: "same-origin", body: JSON.stringify(body)
  } : undefined);
  if (!response.ok) throw new Error(String(response.status));
  return response.status === 204 ? undefined : response.json();
}

function ReaderCard({ children }: { children: React.ReactNode }) {
  const { t } = useTranslation("auth");
  return (
    <main className="flex items-center justify-center min-h-screen bg-slate-50 px-4 py-8">
      <Paper className="max-w-lg min-w-0 w-full p-6 sm:p-9 space-y-5 text-sm leading-relaxed">
        <div className="flex items-center gap-3">
          <img src="/android-chrome-192x192.png" width={40} height={40} alt="Huntly" />
          <h1 className="text-xl font-semibold">{t("readerTitle")}</h1>
        </div>
        {children}
      </Paper>
    </main>
  );
}

export default function ReaderApproval() {
  const { t } = useTranslation(["auth", "common"]);
  const [params] = useSearchParams();
  const id = params.get("request_id") || "";
  const url = "/api/mcp-authorizations/reader/" + encodeURIComponent(id);
  const review = useQuery(["reader-approval", id], () => read<{username: string}>(url), { cacheTime: 0 });
  const [result, setResult] = useState("");
  async function decide(allow: boolean) {
    setResult("common:loading");
    try {
      await read(url, { allow });
      setResult(allow ? "auth:readerAllowed" : "auth:readerDenied");
    } catch {
      setResult("auth:readerExpired");
    }
  }
  return <ReaderCard>
    {result ? <p role="status">{t(result)}</p> : review.isLoading ? t("common:loading") : !review.data ?
      <Alert severity="error">{t("auth:readerExpired")}</Alert> : <>
        <p>{t("auth:mcpAccount", { username: review.data.username })}</p>
        <p>{t("auth:readerScope")}</p>
        <Alert severity="warning">
          {t("auth:readerVerify")}
          <code className="block text-xl font-semibold mt-2">{id.slice(0, 8)}</code>
        </Alert>
        {window.location.protocol === "http:" && <p>{t("auth:readerHttp")}</p>}
        <div className="flex justify-end gap-3">
          <Button color="inherit" onClick={() => decide(false)}>{t("auth:mcpDeny")}</Button>
          <Button variant="contained" onClick={() => decide(true)}>{t("auth:mcpAllow")}</Button>
        </div>
      </>}
  </ReaderCard>;
}

import { Alert, Button, Paper } from "@mui/material";
import { useQuery } from "@tanstack/react-query";
import { useTranslation } from "react-i18next";
import { useSearchParams } from "react-router-dom";

interface ConsentRequest {
  clientName: string;
  redirectUri: string;
  username: string;
}

export default function McpConsent() {
  const { t } = useTranslation(["auth", "common"]);
  const [params] = useSearchParams();
  const requestId = params.get("request_id") || "";
  const endpoint = "/api/mcp-authorizations/consent";
  const { data, isLoading } = useQuery<ConsentRequest | null>(["mcp-consent", requestId], async () => {
    const response = await fetch(endpoint + "?request_id=" + encodeURIComponent(requestId));
    return response.ok ? response.json() : null;
  }, { retry: false });

  return (
    <main className="flex items-center justify-center min-h-screen bg-slate-50 px-4 py-8">
      <Paper className="max-w-lg w-full p-7 sm:p-9">
        <div className="flex items-center gap-3 mb-6">
          <img src="/android-chrome-192x192.png" width={40} height={40} alt="" />
          <h1 className="font-semibold text-xl">{t("auth:mcpTitle")}</h1>
        </div>
        {isLoading ? t("common:loading") : !data ? (
          <Alert severity="error">{t("auth:mcpExpired")}</Alert>
        ) : (
          <form method="post" action={endpoint} className="space-y-5 text-sm leading-relaxed">
            <input type="hidden" name="request_id" value={requestId} />
            <div className="rounded-lg bg-slate-50 p-4 break-all">
              <div className="font-semibold text-base"><bdi>{data.clientName}</bdi></div>
              <code dir="ltr" className="text-slate-600">{data.redirectUri}</code>
            </div>
            <p>{t("auth:mcpAccount", { username: data.username })}</p>
            <p>{t("auth:mcpRead")}</p>
            <p className="text-slate-600">{t("auth:mcpRevoke")}</p>
            <Alert severity="info">{t("auth:mcpVerify")}</Alert>
            <div className="flex justify-end gap-3 pt-1">
              <Button type="submit" name="decision" value="deny" color="inherit">{t("auth:mcpDeny")}</Button>
              <Button type="submit" name="decision" value="allow" variant="contained">{t("auth:mcpAllow")}</Button>
            </div>
          </form>
        )}
      </Paper>
    </main>
  );
}

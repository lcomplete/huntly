import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import McpConsent from "./McpConsent";

jest.mock("react-i18next", () => ({ useTranslation: () => ({ t: (key: string) => key }) }));

function renderConsent() {
  render(
    <MemoryRouter initialEntries={["/oauth/consent?request_id=pending"]}>
      <QueryClientProvider client={new QueryClient()}>
        <McpConsent />
      </QueryClientProvider>
    </MemoryRouter>
  );
}

const originalFetch = global.fetch;
afterEach(() => { global.fetch = originalFetch; });

test("shows the client, callback and explicit choices without approving on load", async () => {
  global.fetch = jest.fn().mockResolvedValue({
    ok: true,
    json: async () => ({ clientName: "Reader", redirectUri: "https://reader.example/callback", username: "test" })
  });
  renderConsent();
  expect(await screen.findByText("Reader")).toBeInTheDocument();
  expect(screen.getByText("https://reader.example/callback")).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "auth:mcpDeny" })).toHaveValue("deny");
  const allow = screen.getByRole("button", { name: "auth:mcpAllow" });
  expect(allow).toHaveValue("allow");
  expect(allow.closest("form")).toHaveFormValues({ request_id: "pending" });
  expect(global.fetch).toHaveBeenCalledTimes(1);
  expect(global.fetch).toHaveBeenCalledWith("/api/mcp-authorizations/consent?request_id=pending");
});

test("expired requests offer no approval action", async () => {
  global.fetch = jest.fn().mockResolvedValue({ ok: false });
  renderConsent();
  expect(await screen.findByText("auth:mcpExpired")).toBeInTheDocument();
  expect(screen.queryByRole("button")).toBeNull();
});

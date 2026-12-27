import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { fireEvent, render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import ReaderApproval from "./ReaderApproval";

jest.mock("react-i18next", () => ({ useTranslation: () => ({ t: (key: string) => key }) }));

const originalFetch = global.fetch;
afterEach(() => { global.fetch = originalFetch; });

test("opening the owner's link does not approve, and denial is explicit", async () => {
  global.fetch = jest.fn().mockResolvedValueOnce({ ok: true, json: async () => ({ username: "owner" }) })
    .mockResolvedValueOnce({ ok: true, status: 204 });
  render(
    <MemoryRouter initialEntries={["/ai/approve?request_id=abcdefgh123"]}>
      <QueryClientProvider client={new QueryClient()}>
        <ReaderApproval />
      </QueryClientProvider>
    </MemoryRouter>
  );
  expect(await screen.findByText("abcdefgh")).toBeVisible();
  expect(global.fetch).toHaveBeenCalledTimes(1);
  fireEvent.click(screen.getByRole("button", { name: "auth:mcpDeny" }));
  expect(await screen.findByText("auth:readerDenied")).toBeVisible();
  expect(global.fetch).toHaveBeenLastCalledWith("/api/mcp-authorizations/reader/abcdefgh123",
    expect.objectContaining({ method: "POST", body: JSON.stringify({ allow: false }) }));
});

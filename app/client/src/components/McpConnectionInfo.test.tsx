import { render, screen } from "@testing-library/react";
import McpConnectionInfo from "./McpConnectionInfo";

jest.mock("react-i18next", () => ({ useTranslation: () => ({ t: (key: string) => key }) }));

const location = window.location;
afterEach(() => { Object.defineProperty(window, "location", { value: location }); });

test.each([
  ["http://localhost:8088", "mcpConnect", "http://localhost:8088/"],
  ["http://[::1]:8088", "mcpConnect", "http://[::1]:8088/"],
  ["https://huntly.example", "mcpConnect", "https://huntly.example/"],
  ["http://macmini:8088", "mcpConnectLocal", "http://localhost:8088/"]
])("shows the appropriate MCP connection instructions for %s", (origin, message, url) => {
  Object.defineProperty(window, "location", { configurable: true, value: new URL(origin) });
  render(<McpConnectionInfo />);
  expect(screen.getByText(message)).toBeInTheDocument();
  expect(screen.getByText(url)).toBeInTheDocument();
});

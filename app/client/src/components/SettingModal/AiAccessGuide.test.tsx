import { fireEvent, render, screen, waitFor } from "@testing-library/react";
import i18n from "../../i18n";
import AiAccessGuide from "./AiAccessGuide";

const mockNotify = jest.fn();
jest.mock("notistack", () => ({ useSnackbar: () => ({ enqueueSnackbar: mockNotify }) }));

const originalLocation = window.location;
const originalClipboard = navigator.clipboard;
const originalCopy = document.execCommand;
afterEach(() => {
  Object.defineProperty(window, "location", { value: originalLocation });
  Object.defineProperty(navigator, "clipboard", { value: originalClipboard });
  document.execCommand = originalCopy;
});

test("copies the full example including the current guide URL", async () => {
  await i18n.changeLanguage("en");
  const writeText = jest.fn().mockResolvedValue(undefined);
  Object.defineProperty(navigator, "clipboard", { configurable: true, value: { writeText } });
  render(<AiAccessGuide />);
  expect(screen.getByRole("link")).toHaveAttribute("href", window.location.origin + "/ai");
  fireEvent.click(screen.getByRole("button", { name: "Copy prompt" }));
  expect(writeText).toHaveBeenCalledWith(screen.getByText(/Read the guide at/).textContent);
  await waitFor(() => expect(mockNotify).toHaveBeenCalledWith("Copied to clipboard", { variant: "success" }));
});

test("copies the LAN host and port without the Clipboard API", async () => {
  await i18n.changeLanguage("zh-CN");
  Object.defineProperty(window, "location", { configurable: true, value: new URL("http://macmini:8088/settings/huntly-ai") });
  Object.defineProperty(navigator, "clipboard", { configurable: true, value: undefined });
  let copied = "";
  document.execCommand = jest.fn(() => {
    copied = window.getSelection()!.toString();
    return true;
  });
  render(<AiAccessGuide />);
  fireEvent.click(screen.getByRole("button", { name: "复制提示词" }));
  expect(document.execCommand).toHaveBeenCalledWith("copy");
  expect(copied).toEqual(screen.getByText(/http:\/\/macmini:8088\/ai/).textContent);
  expect(copied).toContain("原文链接");
  expect(mockNotify).toHaveBeenCalledWith("已复制到剪贴板", { variant: "success" });
});

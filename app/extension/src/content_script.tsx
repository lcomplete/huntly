import { log } from "./logger";
import { setupRssDetectionListener } from "./rss/rssContentDetector";

const TWEET_INTERCEPTOR_MESSAGE_TYPES = new Set([
  "auto_save_tweets",
  "read_tweet",
]);

export function initContentScript(): void {
  log("content script loaded");

  window.addEventListener("message", function (event: MessageEvent<Message>) {
    if (event.source !== window) {
      return;
    }
    if (
      event.data &&
      typeof event.data.type === "string" &&
      TWEET_INTERCEPTOR_MESSAGE_TYPES.has(event.data.type)
    ) {
      chrome.runtime.sendMessage(event.data);
    }
  });

  setupRssDetectionListener();
}

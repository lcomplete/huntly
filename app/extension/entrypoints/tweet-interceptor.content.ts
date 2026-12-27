import { defineContentScript } from "wxt/utils/define-content-script";
import { initTweetInterceptor } from "../src/tweet_interceptor";

export default defineContentScript({
  matches: [
    "*://x.com/*",
    "*://twitter.com/*",
    "*://mobile.x.com/*",
    "*://mobile.twitter.com/*",
  ],
  runAt: "document_start",
  world: "MAIN",
  main() {
    initTweetInterceptor();
  },
});

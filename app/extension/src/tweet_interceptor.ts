import { RequestInterceptor } from "./request_interceptor";

// do not import other modules here, because this file runs in the page's MAIN world

//region settings
type CategoryUrlPattern = {
  url: string;
  category: string;
};

type InterceptorSetting = {
  urlPatterns: CategoryUrlPattern[];
  handler: (responseText: string, responseUrl: string, category: string) => void;
};

type MatchedSetting = {
  category: string;
  setting: InterceptorSetting;
};

const SUPPORTED_DOMAINS = new Set([
  "twitter.com",
  "x.com",
  "mobile.twitter.com",
  "mobile.x.com",
]);

const VIEWER_QUERY_PATTERN = /graphql\/[^/]+\/viewerQuery(\?|$)/i;
const LIKES_QUERY_PATTERN = /graphql\/[^/]+\/likesQuery(\?|$)/i;
const TWEET_ARTICLE_SELECTOR = "article[data-testid='tweet'], [role='article']";
const STATUS_ID_PATTERN = /\/status\/(\d+)(?:[/?#]|$)/;
const NON_PERMALINK_STATUS_SUFFIX =
  /\/status\/\d+\/(?:photo|video|analytics|likes|retweets|quotes|hidden|history)(?:[/?#]|$)/i;
const HANDLE_PATTERN = /^@?([A-Za-z0-9_]{1,15})$/;
const RESERVED_TOP_LEVEL_PATHS = new Set([
  "i",
  "home",
  "explore",
  "search",
  "notifications",
  "messages",
  "settings",
  "compose",
  "intent",
  "favorites",
]);

function urlPattern(url: string, category: string): CategoryUrlPattern {
  return { url, category };
}

let loginScreenName = "";
let initialized = false;
let ssrDehydratedProcessed = false;

type SsrGraphqlMessage = {
  kind?: number;
  key?: string;
  name?: string;
  requestId?: number;
  result?: {
    kind?: number;
    value?: unknown;
  };
};

type XWebWindow = Window & {
  __INITIAL_DATA__?: {
    viewerScreenName?: unknown;
  };
  $_TSR?: {
    router?: {
      dehydratedData?: {
        messagesBeforeDehydration?: SsrGraphqlMessage[];
        graphqlRequestStream?: ReadableStream<SsrGraphqlMessage>;
      };
    };
  };
};

function normalizeScreenName(raw: unknown): string {
  if (typeof raw !== "string") {
    return "";
  }
  const trimmed = raw.trim();
  if (!trimmed) {
    return "";
  }
  const match = trimmed.match(HANDLE_PATTERN);
  return match ? match[1] : "";
}

function normalizeSupportedDomain(hostname: string): string | null {
  const normalized = (hostname || "").toLowerCase();
  if (SUPPORTED_DOMAINS.has(normalized)) {
    return "x.com";
  }
  return null;
}

function getCurrentHostname(): string {
  return window.location?.hostname || document.domain || "";
}

export function extractLoginScreenNameFromViewerResponse(
  responseText: string
): string {
  try {
    const parsed = JSON.parse(responseText);
    const viewer = parsed?.data?.viewer || parsed?.data?.viewer_v2;
    const userResult = viewer?.user_results?.result;
    return normalizeScreenName(
      userResult?.core?.screen_name ||
        userResult?.legacy?.screen_name ||
        userResult?.user?.core?.screen_name ||
        ""
    );
  } catch {
    return "";
  }
}

export function getLoginScreenNameFromInitialData(
  win: XWebWindow = window as XWebWindow
): string {
  try {
    return normalizeScreenName(win.__INITIAL_DATA__?.viewerScreenName);
  } catch {
    return "";
  }
}

export function getLoginScreenNameFromDom(doc: Document = document): string {
  try {
    const profileLink = doc.querySelector(
      "a[data-testid='AppTabBar_Profile_Link']"
    );
    if (profileLink) {
      const profileLinkHref = profileLink.getAttribute("href");
      if (profileLinkHref && profileLinkHref.split("/").length > 1) {
        const handle = normalizeScreenName(profileLinkHref.split("/")[1]);
        if (handle) {
          return handle;
        }
      }
    }

    // x-web renders the signed-in account trigger in Sidebar.Account with
    // a "--x-sidebar-expanded" text container and a dir="ltr" "@handle" span.
    const sidebarHandleSpans = doc.querySelectorAll(
      "button span[class*='--x-sidebar-expanded'] span[dir='ltr']"
    );
    for (const span of Array.from(sidebarHandleSpans)) {
      const text = (span.textContent || "").trim();
      if (!text.startsWith("@")) {
        continue;
      }
      const handle = normalizeScreenName(text);
      if (handle) {
        return handle;
      }
    }
  } catch (e) {
    console.log("userInfo intercept failed, error: " + e);
  }
  return "";
}

export function resolveLoginScreenName(
  win: XWebWindow = window as XWebWindow,
  doc: Document = document
): string {
  if (loginScreenName) {
    return loginScreenName;
  }
  const resolved =
    getLoginScreenNameFromInitialData(win) || getLoginScreenNameFromDom(doc);
  if (resolved) {
    loginScreenName = resolved;
  }
  return resolved;
}

export function resolveBrowserScreenName(
  category: string,
  responseUrl: string = "",
  pathname: string = document.location.pathname,
  currentLoginScreenName: string = loginScreenName
): string {
  if (category !== "like") {
    return "";
  }
  // x-web's likesQuery is used exclusively for /i/history/likes (viewer's own likes)
  // and may be preloaded on hover before location.pathname switches to /i/history/likes.
  if (responseUrl && LIKES_QUERY_PATTERN.test(responseUrl)) {
    return currentLoginScreenName;
  }
  const pathSegments = pathname.split("/").filter(Boolean);
  if (
    pathSegments.length >= 2 &&
    pathSegments[1].toLowerCase() === "likes" &&
    !RESERVED_TOP_LEVEL_PATHS.has(pathSegments[0].toLowerCase())
  ) {
    return normalizeScreenName(pathSegments[0]) || currentLoginScreenName;
  }
  return currentLoginScreenName;
}

const siteInterceptorSettings: { [domain: string]: InterceptorSetting[] } = {
  "x.com": [
    {
      urlPatterns: [
        // Bookmarks (legacy & x-web /i/history)
        urlPattern("graphql/[^/]+/Bookmarks(\\?|$)", "bookmark"),
        urlPattern("graphql/[^/]+/BookmarkTimeline(\\?|$)", "bookmark"),
        urlPattern("graphql/[^/]+/BookmarkFolderTimeline(\\?|$)", "bookmark"),
        urlPattern("graphql/[^/]+/BookmarkSearchTimeline(\\?|$)", "bookmark"),
        urlPattern("graphql/[^/]+/bookmarkCollectionQuery(\\?|$)", "bookmark"),
        urlPattern("graphql/[^/]+/bookmarkSearchQuery(\\?|$)", "bookmark"),
        // User profile tweets (legacy & x-web)
        urlPattern("graphql/[^/]+/UserTweets(\\?|$)", "userTweets"),
        urlPattern("graphql/[^/]+/UserMedia(\\?|$)", "userTweets"),
        urlPattern("graphql/[^/]+/UserTweetsAndReplies(\\?|$)", "userTweets"),
        urlPattern("graphql/[^/]+/UserHighlightsTweets(\\?|$)", "userTweets"),
        urlPattern(
          "graphql/[^/]+/User[^/?]*Timeline(Query)?(\\?|$)",
          "userTweets"
        ),
        // Likes (legacy & x-web /i/history/likes)
        urlPattern("graphql/[^/]+/Likes(\\?|$)", "like"),
        urlPattern("graphql/[^/]+/likesQuery(\\?|$)", "like"),
        // Tweet detail (legacy & x-web)
        urlPattern("graphql/[^/]+/TweetDetail(\\?|$)", "tweetDetail"),
        urlPattern("graphql/[^/]+/CachedFocalTweetQuery(\\?|$)", "tweetDetail"),
        // Timelines & search (legacy & x-web)
        urlPattern("graphql/[^/]+/.+Timeline(Query)?(\\?|$)", "timeline"),
        urlPattern("graphql/[^/]+/SearchByRawQuery(\\?|$)", "timeline"),
      ],
      handler: (
        responseText: string,
        responseUrl: string,
        category: string
      ) => {
        const currentLoginScreenName = resolveLoginScreenName();
        const browserScreenName = resolveBrowserScreenName(
          category,
          responseUrl,
          document.location.pathname,
          currentLoginScreenName
        );
        window.postMessage(
          {
            type: "auto_save_tweets",
            payload: {
              category,
              jsonData: responseText,
              loginScreenName: currentLoginScreenName,
              browserScreenName,
            },
          },
          "*"
        );
        trackSeenTweets();
      },
    },
  ],
};

export function matchInterceptorSetting(
  responseUrl: string,
  hostname: string = getCurrentHostname()
): MatchedSetting | null {
  const docDomain = normalizeSupportedDomain(hostname);
  if (!docDomain || !responseUrl) {
    return null;
  }
  const settings = siteInterceptorSettings[docDomain];
  if (settings) {
    for (const setting of settings) {
      for (const pattern of setting.urlPatterns) {
        const regex = new RegExp(pattern.url, "i");
        if (regex.test(responseUrl)) {
          return { category: pattern.category, setting };
        }
      }
    }
  }
  return null;
}

export function shouldInterceptTweetUrl(
  url: string,
  hostname: string = getCurrentHostname()
): boolean {
  if (!url) {
    return false;
  }
  return (
    VIEWER_QUERY_PATTERN.test(url) ||
    matchInterceptorSetting(url, hostname) !== null
  );
}

let trackTimeout: ReturnType<typeof setTimeout> | null = null;

function trackSeenTweets() {
  if (trackTimeout !== null) {
    clearTimeout(trackTimeout);
  }
  trackTimeout = setTimeout(markReadTweetsInView, 1000);
}

const haveReadTweets = new Set<string>();

export function extractTweetIdFromElement(tweetWrapper: Element): string | null {
  // Legacy X DOM: <a href="/user/status/123"><time>...</time></a>
  const elTime = tweetWrapper.querySelector("time");
  if (elTime) {
    const timeLink = elTime.closest("a[href]");
    if (
      timeLink &&
      timeLink.closest(TWEET_ARTICLE_SELECTOR) === tweetWrapper
    ) {
      const href = timeLink.getAttribute("href") || "";
      const match = href.match(STATUS_ID_PATTERN);
      if (match) {
        return match[1];
      }
    }
  }

  // x-web DOM: [role="article"] containing <a href="/user/status/123">
  const statusLinks = tweetWrapper.querySelectorAll('a[href*="/status/"]');
  let fallbackId: string | null = null;
  for (const link of Array.from(statusLinks)) {
    if (link.closest(TWEET_ARTICLE_SELECTOR) !== tweetWrapper) {
      continue;
    }
    const href = link.getAttribute("href") || "";
    const match = href.match(STATUS_ID_PATTERN);
    if (!match) {
      continue;
    }
    if (!NON_PERMALINK_STATUS_SUFFIX.test(href)) {
      return match[1];
    }
    if (!fallbackId) {
      fallbackId = match[1];
    }
  }

  return fallbackId;
}

function markReadTweetsInView() {
  const tweetWrappers = document.querySelectorAll(TWEET_ARTICLE_SELECTOR);
  for (const tweetWrapper of Array.from(tweetWrappers)) {
    if (isElementInViewport(tweetWrapper)) {
      const tweetId = extractTweetIdFromElement(tweetWrapper);
      if (!tweetId || haveReadTweets.has(tweetId)) {
        continue;
      }
      haveReadTweets.add(tweetId);
      window.postMessage(
        {
          type: "read_tweet",
          payload: { id: tweetId },
        },
        "*"
      );
    }
  }
}

function isElementInViewport(el: Element) {
  const rect = el.getBoundingClientRect();
  const windowHeight =
    window.innerHeight || document.documentElement.clientHeight;
  return (
    rect.top >= 0 &&
    rect.top <= windowHeight &&
    rect.top + 100 <= windowHeight &&
    rect.left >= 0 &&
    rect.right <= (window.innerWidth || document.documentElement.clientWidth)
  );
}

//endregion

function dispatchSsrGraphqlMessage(
  msg: SsrGraphqlMessage | null | undefined,
  requestNames: Map<number, string>,
  keyNames: Map<string, string>,
  hostname: string
) {
  if (!msg || typeof msg !== "object") {
    return;
  }
  if (msg.kind === 0) {
    if (typeof msg.name === "string" && msg.name) {
      if (typeof msg.requestId === "number") {
        requestNames.set(msg.requestId, msg.name);
      }
      if (typeof msg.key === "string" && msg.key) {
        keyNames.set(msg.key, msg.name);
      }
    }
    return;
  }
  if (msg.kind === 1) {
    const opName =
      (typeof msg.requestId === "number"
        ? requestNames.get(msg.requestId)
        : undefined) ||
      (typeof msg.key === "string" ? keyNames.get(msg.key) : undefined);
    if (typeof msg.requestId === "number") {
      requestNames.delete(msg.requestId);
    }
    if (
      opName &&
      msg.result &&
      msg.result.kind === 0 &&
      typeof msg.result.value === "string"
    ) {
      handleResponse(
        msg.result.value,
        `https://api.x.com/graphql/ssr/${opName}`,
        hostname
      );
    }
  }
}

export function processSsrDehydratedData(
  win: XWebWindow = window as XWebWindow,
  doc: Document = document,
  hostname: string = getCurrentHostname()
): boolean {
  if (ssrDehydratedProcessed) {
    return false;
  }
  resolveLoginScreenName(win, doc);

  const dehydratedData = win.$_TSR?.router?.dehydratedData;
  if (!dehydratedData || typeof dehydratedData !== "object") {
    return false;
  }

  const messages = Array.isArray(dehydratedData.messagesBeforeDehydration)
    ? dehydratedData.messagesBeforeDehydration
    : null;
  const stream = dehydratedData.graphqlRequestStream;
  if (!messages && !stream) {
    return false;
  }

  ssrDehydratedProcessed = true;
  const requestNames = new Map<number, string>();
  const keyNames = new Map<string, string>();

  if (messages) {
    for (const msg of messages) {
      try {
        dispatchSsrGraphqlMessage(msg, requestNames, keyNames, hostname);
      } catch (error) {
        console.warn("SSR dehydrated GraphQL message error:", error);
      }
    }
  }

  if (
    stream &&
    typeof stream.tee === "function" &&
    !stream.locked
  ) {
    const descriptor = Object.getOwnPropertyDescriptor(
      dehydratedData,
      "graphqlRequestStream"
    );
    if (!descriptor || descriptor.writable) {
      try {
        const [appStream, interceptorStream] = stream.tee();
        dehydratedData.graphqlRequestStream = appStream;
        const reader = interceptorStream.getReader();
        void (async () => {
          try {
            for (;;) {
              const { done, value } = await reader.read();
              if (done) {
                break;
              }
              dispatchSsrGraphqlMessage(
                value,
                requestNames,
                keyNames,
                hostname
              );
            }
          } catch {
            // Ignore stream cancellation or page unload errors
          }
        })();
      } catch (error) {
        console.warn("SSR GraphQL stream tee error:", error);
      }
    }
  }

  return true;
}

function observeSsrBootstrapData() {
  const onBootstrapReady = () => {
    processSsrDehydratedData();
  };
  onBootstrapReady();
  document.addEventListener("x-web:bootstrap-data", onBootstrapReady, false);
  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", onBootstrapReady, {
      once: true,
    });
  }
}

function interceptTwitterSite() {
  if (initialized) {
    return;
  }
  const docDomain = normalizeSupportedDomain(getCurrentHostname());
  if (docDomain) {
    initialized = true;
    new RequestInterceptor().enable(handleResponse, (url) =>
      shouldInterceptTweetUrl(url)
    );
    observeSsrBootstrapData();
    window.addEventListener(
      "beforeaccountswitch",
      () => {
        loginScreenName = "";
      },
      false
    );
    addEventListener("scroll", markReadTweetsInView, false);
    addEventListener("resize", markReadTweetsInView, false);
  }
}

export function handleResponse(
  responseText: string,
  responseUrl: string,
  hostname: string = getCurrentHostname()
) {
  if (VIEWER_QUERY_PATTERN.test(responseUrl)) {
    const screenName = extractLoginScreenNameFromViewerResponse(responseText);
    if (screenName) {
      loginScreenName = screenName;
    }
    return;
  }

  const matchedSetting = matchInterceptorSetting(responseUrl, hostname);
  if (!matchedSetting) {
    return;
  }

  matchedSetting.setting.handler(
    responseText,
    responseUrl,
    matchedSetting.category
  );
}

export function resetTweetInterceptorState() {
  loginScreenName = "";
  initialized = false;
  ssrDehydratedProcessed = false;
  haveReadTweets.clear();
  if (trackTimeout !== null) {
    clearTimeout(trackTimeout);
    trackTimeout = null;
  }
}

export function initTweetInterceptor() {
  interceptTwitterSite();
}

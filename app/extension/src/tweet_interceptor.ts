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
const TWEET_ARTICLE_SELECTOR = "article[data-testid='tweet'], [role='article']";
const STATUS_ID_PATTERN = /\/status\/(\d+)(?:[/?#]|$)/;
const NON_PERMALINK_STATUS_SUFFIX =
  /\/status\/\d+\/(?:photo|video|analytics|likes|retweets|quotes|hidden|history)(?:[/?#]|$)/i;

function urlPattern(url: string, category: string): CategoryUrlPattern {
  return { url, category };
}

let loginScreenName = "";
let initialized = false;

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
    return (
      userResult?.core?.screen_name || userResult?.legacy?.screen_name || ""
    );
  } catch {
    return "";
  }
}

function getLoginScreenNameFromDom(): string {
  try {
    const profileLink = document.querySelector(
      "a[data-testid='AppTabBar_Profile_Link']"
    );
    if (profileLink) {
      const profileLinkHref = profileLink.getAttribute("href");
      if (profileLinkHref && profileLinkHref.split("/").length > 1) {
        return profileLinkHref.split("/")[1];
      }
    }
  } catch (e) {
    console.log("userInfo intercept failed, error: " + e);
  }
  return "";
}

function resolveBrowserScreenName(category: string): string {
  if (category !== "like") {
    return "";
  }
  const pathSegments = document.location.pathname.split("/").filter(Boolean);
  if (pathSegments.length > 0 && pathSegments[0] !== "i") {
    return pathSegments[0];
  }
  return loginScreenName;
}

const siteInterceptorSettings: { [domain: string]: InterceptorSetting[] } = {
  "x.com": [
    {
      urlPatterns: [
        // Bookmarks (legacy & x-web)
        urlPattern("graphql/[^/]+/Bookmarks(\\?|$)", "bookmark"),
        urlPattern("graphql/[^/]+/BookmarkTimeline(\\?|$)", "bookmark"),
        urlPattern("graphql/[^/]+/BookmarkFolderTimeline(\\?|$)", "bookmark"),
        urlPattern("graphql/[^/]+/BookmarkSearchTimeline(\\?|$)", "bookmark"),
        urlPattern("graphql/[^/]+/bookmarkCollectionQuery(\\?|$)", "bookmark"),
        // User profile tweets (legacy & x-web)
        urlPattern("graphql/[^/]+/UserTweets(\\?|$)", "userTweets"),
        urlPattern("graphql/[^/]+/UserMedia(\\?|$)", "userTweets"),
        urlPattern("graphql/[^/]+/UserTweetsAndReplies(\\?|$)", "userTweets"),
        urlPattern("graphql/[^/]+/UserHighlightsTweets(\\?|$)", "userTweets"),
        urlPattern(
          "graphql/[^/]+/User[^/?]*Timeline(Query)?(\\?|$)",
          "userTweets"
        ),
        // Likes (legacy & x-web)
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
        if (!loginScreenName) {
          loginScreenName = getLoginScreenNameFromDom();
        }
        const browserScreenName = resolveBrowserScreenName(category);
        window.postMessage(
          {
            type: "auto_save_tweets",
            payload: {
              category,
              jsonData: responseText,
              loginScreenName,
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
    addEventListener("scroll", markReadTweetsInView, false);
    addEventListener("resize", markReadTweetsInView, false);
  }
}

function handleResponse(responseText: string, responseUrl: string) {
  if (VIEWER_QUERY_PATTERN.test(responseUrl)) {
    const screenName = extractLoginScreenNameFromViewerResponse(responseText);
    if (screenName) {
      loginScreenName = screenName;
    }
    return;
  }

  const matchedSetting = matchInterceptorSetting(responseUrl);
  if (!matchedSetting) {
    return;
  }

  matchedSetting.setting.handler(
    responseText,
    responseUrl,
    matchedSetting.category
  );
}

export function initTweetInterceptor() {
  interceptTwitterSite();
}

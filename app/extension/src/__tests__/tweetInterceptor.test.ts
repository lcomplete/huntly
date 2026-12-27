/**
 * @jest-environment jsdom
 */
import { RequestInterceptor } from "../request_interceptor";
import {
  extractLoginScreenNameFromViewerResponse,
  extractTweetIdFromElement,
  matchInterceptorSetting,
  shouldInterceptTweetUrl,
} from "../tweet_interceptor";

describe("tweet_interceptor URL matching", () => {
  test.each([
    [
      "https://x.com/i/api/graphql/abc123/Bookmarks?variables=%7B%7D",
      "bookmark",
    ],
    [
      "https://api.x.com/graphql/8fb_Ypfw1vc2CjzqfpDvng/BookmarkTimeline?variables=%7B%7D",
      "bookmark",
    ],
    [
      "https://x.com/i/api/graphql/xyz/BookmarkFolderTimeline?variables=%7B%7D",
      "bookmark",
    ],
    [
      "https://x.com/i/api/graphql/ahqBeqiWQzIr_f2CNeIFZw/bookmarkCollectionQuery?variables=%7B%7D",
      "bookmark",
    ],
    [
      "https://x.com/i/api/graphql/eSPUiCDNzxD5G7QFxFX4RA/UserTweets?variables=%7B%7D",
      "userTweets",
    ],
    [
      "https://x.com/i/api/graphql/abc/UserMedia?variables=%7B%7D",
      "userTweets",
    ],
    [
      "https://x.com/i/api/graphql/abc/UserTweetsAndReplies?variables=%7B%7D",
      "userTweets",
    ],
    [
      "https://api.x.com/graphql/JPHh5YxR8-2_Y5zRE0FHrQ/UserOriginalsTimeline?variables=%7B%7D",
      "userTweets",
    ],
    [
      "https://x.com/i/api/graphql/2SRgGIvOtu8jsPM4wX_pug/UserRepliesTimeline?variables=%7B%7D",
      "userTweets",
    ],
    [
      "https://x.com/i/api/graphql/DdiqXxq1jFDVvodxWkwDPQ/UserRepostsTimeline?variables=%7B%7D",
      "userTweets",
    ],
    [
      "https://x.com/i/api/graphql/2pYYeC3MBq5qhG_Xl6PsZw/UserPhotoTimeline?variables=%7B%7D",
      "userTweets",
    ],
    [
      "https://x.com/i/api/graphql/lY-ZPVeACOA3-6jxhfq17w/UserVideoTimeline?variables=%7B%7D",
      "userTweets",
    ],
    [
      "https://x.com/i/api/graphql/lBO5sQnAzu3nssQMRlqCMw/UserLiveTimeline?variables=%7B%7D",
      "userTweets",
    ],
    [
      "https://x.com/i/api/graphql/abc/Likes?variables=%7B%7D",
      "like",
    ],
    [
      "https://x.com/i/api/graphql/zlvSW7pprB4SChkzna6-qA/likesQuery?variables=%7B%7D",
      "like",
    ],
    [
      "https://x.com/i/api/graphql/BD36lCQN4CoTHK5ZsMy-Ug/TweetDetail?variables=%7B%7D",
      "tweetDetail",
    ],
    [
      "https://api.x.com/graphql/q-hDAiQNj9sVewWkJL5C_w/CachedFocalTweetQuery?variables=%7B%7D",
      "tweetDetail",
    ],
    [
      "https://x.com/i/api/graphql/2c6tmlXp4P7qsDigv9x-cQ/HomeTimeline?variables=%7B%7D",
      "timeline",
    ],
    [
      "https://x.com/i/api/graphql/npRVtzkWXZcJd8ynGJ61-A/HomeLatestTimelineQuery?variables=%7B%7D",
      "timeline",
    ],
    [
      "https://api.x.com/graphql/wC7L2s42l-PkfMkztYhJNQ/ListTimeline?variables=%7B%7D",
      "timeline",
    ],
    [
      "https://x.com/i/api/graphql/wpr2r_G_rNu2D8tj6_LEnA/SearchByRawQuery?variables=%7B%7D",
      "timeline",
    ],
  ])("matches %s as %s", (url, expectedCategory) => {
    const matched = matchInterceptorSetting(url, "x.com");
    expect(matched).not.toBeNull();
    expect(matched?.category).toBe(expectedCategory);
    expect(shouldInterceptTweetUrl(url, "x.com")).toBe(true);
  });

  test("does not match non-tweet or mutation endpoints", () => {
    const nonMatchingUrls = [
      "https://x.com/i/api/graphql/YCiPgPDyolyRAdJwt5roIA/pinnedTimelinesQuery",
      "https://x.com/i/api/graphql/abc/CreateBookmark",
      "https://x.com/i/api/graphql/abc/DeleteBookmark",
      "https://x.com/i/api/graphql/abc/FavoriteTweet",
      "https://video.twimg.com/ext_tw_video/123/pu/vid/720.mp4",
      "https://x.com/i/api/1.1/jot/client_event.json",
    ];
    for (const url of nonMatchingUrls) {
      expect(matchInterceptorSetting(url, "x.com")).toBeNull();
      expect(shouldInterceptTweetUrl(url, "x.com")).toBe(false);
    }
  });

  test("intercepts viewerQuery only for passive screen_name extraction", () => {
    const viewerUrl =
      "https://x.com/i/api/graphql/sUuqkmiut_Gy0VhiipdyZw/viewerQuery?variables=%7B%7D";
    expect(matchInterceptorSetting(viewerUrl, "x.com")).toBeNull();
    expect(shouldInterceptTweetUrl(viewerUrl, "x.com")).toBe(true);

    const screenName = extractLoginScreenNameFromViewerResponse(
      JSON.stringify({
        data: {
          viewer: {
            user_results: {
              result: {
                core: {
                  screen_name: "huntly_tester",
                },
              },
            },
          },
        },
      })
    );
    expect(screenName).toBe("huntly_tester");
  });

  test("supports twitter.com and mobile.x.com hostnames", () => {
    const url = "https://api.x.com/graphql/abc/HomeTimeline";
    expect(matchInterceptorSetting(url, "twitter.com")?.category).toBe("timeline");
    expect(matchInterceptorSetting(url, "mobile.x.com")?.category).toBe("timeline");
    expect(matchInterceptorSetting(url, "example.com")).toBeNull();
  });
});

describe("tweet_interceptor DOM extraction", () => {
  test("extracts tweet ID from legacy article[data-testid=tweet] with time link", () => {
    document.body.innerHTML = `
      <article data-testid="tweet">
        <a href="/alice/status/1800000000000000001"><time datetime="2026-01-01T00:00:00Z">1h</time></a>
      </article>
    `;
    const article = document.querySelector("article[data-testid='tweet']")!;
    expect(extractTweetIdFromElement(article)).toBe("1800000000000000001");
  });

  test("extracts tweet ID from x-web role=article and ignores nested quoted article", () => {
    document.body.innerHTML = `
      <div role="article" id="outer">
        <a href="/alice/status/1900000000000000002/photo/1">photo</a>
        <div role="article" id="quoted">
          <a href="/bob/status/1900000000000000099">quoted</a>
        </div>
        <a href="/alice/status/1900000000000000002">2m</a>
      </div>
    `;
    const outer = document.getElementById("outer")!;
    const quoted = document.getElementById("quoted")!;
    expect(extractTweetIdFromElement(outer)).toBe("1900000000000000002");
    expect(extractTweetIdFromElement(quoted)).toBe("1900000000000000099");
  });
});

describe("RequestInterceptor", () => {
  const originalFetch = window.fetch;
  let interceptor: RequestInterceptor;

  beforeEach(() => {
    interceptor = new RequestInterceptor();
  });

  afterEach(() => {
    interceptor.disable();
    window.fetch = originalFetch;
  });

  test("intercepts matching window.fetch JSON responses without consuming body", async () => {
    const payload = JSON.stringify({ data: { home: {} } });
    const cloneMock = jest.fn(() => ({
      text: jest.fn().mockResolvedValue(payload),
    }));
    const mockResponse = {
      ok: true,
      url: "https://x.com/i/api/graphql/id1/HomeTimeline?variables=%7B%7D",
      headers: {
        get: (name: string) =>
          name.toLowerCase() === "content-type" ? "application/json; charset=utf-8" : null,
      },
      clone: cloneMock,
      json: jest.fn().mockResolvedValue({ data: { home: {} } }),
    } as unknown as Response;

    window.fetch = jest.fn().mockResolvedValue(mockResponse);

    const received: Array<{ text: string; url: string }> = [];
    interceptor.enable(
      (text, url) => received.push({ text, url }),
      (url) => url.includes("/HomeTimeline")
    );

    const res = await window.fetch(
      "https://x.com/i/api/graphql/id1/HomeTimeline?variables=%7B%7D"
    );
    await new Promise((r) => setTimeout(r, 0));

    expect(res).toBe(mockResponse);
    expect(cloneMock).toHaveBeenCalledTimes(1);
    expect(received).toEqual([
      {
        text: payload,
        url: "https://x.com/i/api/graphql/id1/HomeTimeline?variables=%7B%7D",
      },
    ]);
  });

  test("skips cloning non-matching fetch URLs and non-ok responses", async () => {
    const videoCloneMock = jest.fn();
    const errorCloneMock = jest.fn();
    window.fetch = jest
      .fn()
      .mockResolvedValueOnce({
        ok: true,
        url: "https://video.twimg.com/chunk.m4s",
        headers: { get: () => "video/mp4" },
        clone: videoCloneMock,
      } as unknown as Response)
      .mockResolvedValueOnce({
        ok: false,
        status: 429,
        url: "https://x.com/i/api/graphql/id1/HomeTimeline",
        headers: { get: () => "application/json" },
        clone: errorCloneMock,
      } as unknown as Response);

    const handler = jest.fn();
    interceptor.enable(handler, (url) => url.includes("/HomeTimeline"));

    await window.fetch("https://video.twimg.com/chunk.m4s");
    await window.fetch("https://x.com/i/api/graphql/id1/HomeTimeline");
    await new Promise((r) => setTimeout(r, 0));

    expect(videoCloneMock).not.toHaveBeenCalled();
    expect(errorCloneMock).not.toHaveBeenCalled();
    expect(handler).not.toHaveBeenCalled();
  });

  test("propagates rejected fetch errors cleanly", async () => {
    window.fetch = jest.fn().mockRejectedValue(new TypeError("Failed to fetch"));
    const handler = jest.fn();
    interceptor.enable(handler, () => true);

    await expect(
      window.fetch("https://x.com/i/api/graphql/id1/HomeTimeline")
    ).rejects.toThrow("Failed to fetch");
    expect(handler).not.toHaveBeenCalled();
  });

  test("restores original window.fetch on disable", () => {
    const fakeFetch = jest.fn();
    window.fetch = fakeFetch as unknown as typeof window.fetch;

    interceptor.enable(jest.fn());
    expect(window.fetch).not.toBe(fakeFetch);

    interceptor.disable();
    expect(window.fetch).toBe(fakeFetch);
  });

  test("intercepts matching XMLHttpRequest JSON and text responses", () => {
    const received: Array<{ text: string; url: string }> = [];
    interceptor.enable(
      (text, url) => received.push({ text, url }),
      (url) => url.includes("/HomeTimeline")
    );

    const xhr = new XMLHttpRequest();
    xhr.open("GET", "https://x.com/i/api/graphql/id1/HomeTimeline");
    Object.defineProperty(xhr, "status", { value: 200, configurable: true });
    Object.defineProperty(xhr, "responseType", {
      value: "json",
      configurable: true,
    });
    Object.defineProperty(xhr, "response", {
      value: { data: { ok: true } },
      configurable: true,
    });
    Object.defineProperty(xhr, "responseURL", {
      value: "https://x.com/i/api/graphql/id1/HomeTimeline",
      configurable: true,
    });
    xhr.dispatchEvent(new Event("load"));

    expect(received).toEqual([
      {
        text: JSON.stringify({ data: { ok: true } }),
        url: "https://x.com/i/api/graphql/id1/HomeTimeline",
      },
    ]);
  });
});

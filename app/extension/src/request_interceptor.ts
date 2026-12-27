let originalOpen: XMLHttpRequest["open"] | null = null;
let originalFetch: typeof window.fetch | null = null;

function resolveRequestUrl(input: RequestInfo | URL): string {
  let rawUrl = "";
  if (typeof input === "string") {
    rawUrl = input;
  } else if (input instanceof URL) {
    rawUrl = input.href;
  } else if (input && typeof input === "object" && "url" in input) {
    rawUrl = input.url;
  }

  if (!rawUrl) {
    return "";
  }

  try {
    return new URL(rawUrl, window.location.href).href;
  } catch {
    return rawUrl;
  }
}

export class RequestInterceptor {
  enable(
    responseHandler: (responseText: string, responseUrl: string) => void,
    shouldInterceptUrl?: (url: string) => boolean
  ) {
    if (!originalOpen) {
      originalOpen = XMLHttpRequest.prototype.open;
    }

    // 重写 XMLHttpRequest.prototype.open 方法
    XMLHttpRequest.prototype.open = function (
      method: string,
      url: string | URL,
      async?: boolean,
      user?: string | null,
      password?: string | null
    ) {
      const requestUrl = resolveRequestUrl(url);

      // 添加 load 监听器
      this.addEventListener(
        "load",
        function () {
          if (this.status >= 400) {
            return;
          }
          const responseUrl = this.responseURL || requestUrl;
          if (shouldInterceptUrl && !shouldInterceptUrl(responseUrl)) {
            return;
          }
          if (
            this.responseType === "json" ||
            this.responseType === "text" ||
            this.responseType === ""
          ) {
            try {
              // 当 responseType='json' 时，responseText 不可访问，需要使用 response 属性
              let responseText: string;
              if (this.responseType === "json") {
                responseText =
                  typeof this.response === "string"
                    ? this.response
                    : JSON.stringify(this.response);
              } else {
                responseText = this.responseText;
              }
              responseHandler(responseText, responseUrl);
            } catch (error) {
              console.warn("RequestInterceptor handler error:", error);
            }
          }
        },
        { once: true }
      );

      // 调用原始的 open 方法
      return originalOpen!.apply(this, arguments as any);
    };

    if (typeof window.fetch === "function") {
      if (!originalFetch) {
        originalFetch = window.fetch;
      }

      const nativeFetch = originalFetch;
      window.fetch = function (
        input: RequestInfo | URL,
        init?: RequestInit
      ): Promise<Response> {
        const requestUrl = resolveRequestUrl(input);
        const responsePromise = nativeFetch.apply(this, arguments as any);

        responsePromise.then(
          (response) => {
            try {
              if (!response || !response.ok) {
                return;
              }
              const responseUrl = response.url || requestUrl;
              if (shouldInterceptUrl && !shouldInterceptUrl(responseUrl)) {
                return;
              }
              const contentType = response.headers?.get("content-type") || "";
              if (
                contentType &&
                !contentType.includes("json") &&
                !contentType.includes("text")
              ) {
                return;
              }

              response
                .clone()
                .text()
                .then((responseText) => {
                  try {
                    responseHandler(responseText, responseUrl);
                  } catch (error) {
                    console.warn("RequestInterceptor handler error:", error);
                  }
                })
                .catch((error) => {
                  console.warn("RequestInterceptor fetch clone error:", error);
                });
            } catch (error) {
              console.warn("RequestInterceptor fetch intercept error:", error);
            }
          },
          () => {
            // Ignore rejected fetch calls; the caller handles the original promise rejection
          }
        );

        return responsePromise;
      };
    }
  }

  disable() {
    // 恢复原始的 open 和 fetch 方法
    if (originalOpen) {
      XMLHttpRequest.prototype.open = originalOpen;
      originalOpen = null;
    }
    if (originalFetch) {
      window.fetch = originalFetch;
      originalFetch = null;
    }
  }
}

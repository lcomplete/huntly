package com.huntly.server.mcp.oauth;

import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import javax.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.Set;

public final class McpUrls {
    public static final String PATH = "/api/mcp";
    public static final String METADATA = "/.well-known/oauth-protected-resource";
    private static final Set<String> LOOPBACK = Set.of("localhost", "127.0.0.1", "[::1]");

    private McpUrls() {
    }

    public static String issuer(HttpServletRequest request) {
        return ServletUriComponentsBuilder.fromContextPath(request).build().toUriString();
    }

    static boolean isResource(String base, String resource) {
        return (base + PATH).equals(resource) || (base + "/").equals(resource);
    }

    public static boolean validOrigin(HttpServletRequest request) {
        String origin = request.getHeader("Origin");
        return origin == null || origin.equals(ServletUriComponentsBuilder.fromContextPath(request)
                .replacePath(null).build().toUriString());
    }

    static boolean secure(String url) {
        try {
            URI uri = URI.create(url);
            return uri.getHost() != null && uri.getUserInfo() == null && uri.getFragment() == null
                    && ("https".equals(uri.getScheme()) || ("http".equals(uri.getScheme())
                    && LOOPBACK.contains(uri.getHost())));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}

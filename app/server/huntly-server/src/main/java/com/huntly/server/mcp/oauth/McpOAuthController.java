package com.huntly.server.mcp.oauth;

import com.fasterxml.jackson.databind.JsonNode;
import com.huntly.server.repository.McpAuthorizationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.util.UriUtils;

import javax.servlet.http.HttpServletRequest;
import java.net.URI;
import java.security.Principal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static com.huntly.server.mcp.oauth.McpOAuthService.SCOPE;
import static com.huntly.server.mcp.oauth.McpUrls.*;
import static java.nio.charset.StandardCharsets.UTF_8;

@RestController
@RequiredArgsConstructor
public class McpOAuthController {
    private static final List<String> GRANTS = List.of("authorization_code", "refresh_token");
    private final McpOAuthService oauth;
    private final McpAuthorizationRepository grants;

    @GetMapping({METADATA, METADATA + PATH})
    public Map<String, Object> resourceMetadata(HttpServletRequest request) {
        String base = issuer(request);
        String path = request.getRequestURI().endsWith(PATH) ? PATH : "/";
        return Map.of("resource", base + path, "resource_name", "Huntly",
                "authorization_servers", List.of(base), "scopes_supported", List.of(SCOPE),
                "bearer_methods_supported", List.of("header"));
    }

    @GetMapping("/.well-known/oauth-authorization-server")
    public Map<String, Object> serverMetadata(HttpServletRequest request) {
        String base = issuer(request);
        return Map.ofEntries(
                Map.entry("issuer", base),
                Map.entry("authorization_endpoint", base + "/oauth/authorize"),
                Map.entry("registration_endpoint", base + "/oauth/register"),
                Map.entry("token_endpoint", base + "/oauth/token"),
                Map.entry("revocation_endpoint", base + "/oauth/revoke"),
                Map.entry("response_types_supported", List.of("code")),
                Map.entry("grant_types_supported", GRANTS),
                Map.entry("scopes_supported", List.of(SCOPE)),
                Map.entry("token_endpoint_auth_methods_supported", List.of("none")),
                Map.entry("code_challenge_methods_supported", List.of("S256")),
                Map.entry("authorization_response_iss_parameter_supported", true));
    }

    @PostMapping(value = "/oauth/register", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> register(@RequestBody JsonNode body, HttpServletRequest request) {
        if (!secure(issuer(request))) {
            return ResponseEntity.badRequest().cacheControl(CacheControl.noStore()).body(Map.of(
                    "error", "invalid_request",
                    "error_description", "Use HTTPS for Huntly OAuth, or HTTP on localhost if the client runs on the Huntly host."));
        }
        if (!validOrigin(request)) {
            return error("invalid_request");
        }
        JsonNode uris = body.path("redirect_uris");
        if (!uris.isArray() || uris.isEmpty() || uris.size() > 10) {
            return error("invalid_redirect_uri");
        }
        List<String> redirects = new ArrayList<>();
        for (JsonNode uri : uris) {
            if (!uri.isTextual() || uri.asText().length() > 2048 || !secure(uri.asText())) {
                return error("invalid_redirect_uri");
            }
            redirects.add(uri.asText());
        }
        String name = body.path("client_name").asText("MCP client").trim();
        if (name.isEmpty() || name.length() > 128 || !"none".equals(body.path("token_endpoint_auth_method").asText("none"))) {
            return error("invalid_client_metadata");
        }
        return ResponseEntity.status(201).cacheControl(CacheControl.noStore()).body(Map.of(
                "client_id", oauth.register(name, redirects), "client_name", name, "redirect_uris", redirects,
                "token_endpoint_auth_method", "none", "grant_types", GRANTS, "response_types", List.of("code"),
                "scope", SCOPE));
    }

    @GetMapping("/oauth/authorize")
    public ResponseEntity<?> authorize(HttpServletRequest request, Principal principal,
            @RequestParam MultiValueMap<String, String> params) {
        String base = issuer(request);
        String clientId = params.getFirst("client_id");
        String redirectUri = params.getFirst("redirect_uri");
        String challenge = params.getFirst("code_challenge");
        if (!secure(base) || duplicate(params) || clientId == null || redirectUri == null
                || !"code".equals(params.getFirst("response_type"))
                || !"S256".equals(params.getFirst("code_challenge_method"))
                || challenge == null || !challenge.matches("[A-Za-z0-9_-]{43}")) {
            return error("invalid_request");
        }
        String name = oauth.clientName(clientId, redirectUri);
        if (name == null) {
            return error("invalid_client");
        }
        if (!validScope(params)) {
            return error("invalid_scope");
        }
        String resource = resource(params, base);
        if (!isResource(base, resource)) {
            return error("invalid_target");
        }
        if (principal == null) {
            return redirect("/signin?from=" + UriUtils.encode("/oauth/authorize?" + request.getQueryString(), UTF_8));
        }
        String ticket = oauth.prepare(new McpOAuthService.Request(principal.getName(), clientId, name,
                redirectUri, resource, params.getFirst("state"), challenge));
        return redirect("/oauth/consent?request_id=" + ticket);
    }

    @GetMapping("/api/mcp-authorizations/consent")
    public ResponseEntity<?> consent(HttpServletRequest request, Principal principal, @RequestParam("request_id") String requestId) {
        McpOAuthService.Request pending = oauth.pending(requestId, principal.getName(), issuer(request), false);
        if (pending == null) {
            return error("invalid_request");
        }
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of(
                "clientName", pending.getClientName(), "redirectUri", pending.getRedirectUri(),
                "username", pending.getUsername()));
    }

    @PostMapping(value = "/api/mcp-authorizations/consent", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public ResponseEntity<?> decide(HttpServletRequest request, Principal principal,
            @RequestParam("request_id") String requestId, @RequestParam String decision) {
        String base = issuer(request);
        // Huntly's no-referrer policy makes browsers send Origin: null on form navigations.
        boolean sameOriginForm = "null".equals(request.getHeader("Origin"))
                && "same-origin".equals(request.getHeader("Sec-Fetch-Site"));
        if (!validOrigin(request) && !sameOriginForm) {
            return ResponseEntity.status(403).build();
        }
        McpOAuthService.Request pending = oauth.pending(requestId, principal.getName(), base, true);
        if (pending == null) {
            return error("invalid_request");
        }
        String callback = pending.getRedirectUri();
        String result = "allow".equals(decision) ? "code=" + oauth.approve(pending) : "error=access_denied";
        String state = pending.getState() == null ? "" : "&state=" + UriUtils.encode(pending.getState(), UTF_8);
        return redirect(callback + (callback.contains("?") ? "&" : "?") + result + state
                + "&iss=" + UriUtils.encode(base, UTF_8));
    }

    @PostMapping(value = "/oauth/token", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public ResponseEntity<?> token(HttpServletRequest request, @RequestParam MultiValueMap<String, String> params) {
        String base = issuer(request);
        if (!secure(base) || !validOrigin(request) || duplicate(params) || request.getQueryString() != null) {
            return error("invalid_request");
        }
        String resource = resource(params, base);
        if (!isResource(base, resource)) {
            return error("invalid_target");
        }
        if (!validScope(params)) {
            return error("invalid_scope");
        }
        Map<String, String> form = params.toSingleValueMap();
        String clientId = form.get("client_id");
        Map<String, Object> result;
        switch (form.getOrDefault("grant_type", "")) {
            case "authorization_code":
                result = oauth.exchange(form.getOrDefault("code", ""), clientId, form.get("redirect_uri"),
                        form.getOrDefault("code_verifier", ""), resource);
                break;
            case "refresh_token":
                result = oauth.refresh(form.getOrDefault("refresh_token", ""), clientId, base,
                        params.containsKey("resource") ? resource : null);
                break;
            default:
                return error("unsupported_grant_type");
        }
        return result == null ? error("invalid_grant") : ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header("Pragma", "no-cache").body(result);
    }

    @PostMapping(value = "/oauth/revoke", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public ResponseEntity<?> revoke(HttpServletRequest request, @RequestParam String token, @RequestParam("client_id") String clientId) {
        if (!secure(issuer(request)) || !validOrigin(request) || request.getQueryString() != null) {
            return error("invalid_request");
        }
        oauth.revoke(token, clientId);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/api/mcp-authorizations")
    public List<Map<String, Object>> connections(Principal principal) {
        return grants.findByUsernameAndRefreshExpiresAtGreaterThanOrderByAuthorizedAtDesc(
                        principal.getName(), Instant.now().getEpochSecond())
                .stream().map(g -> Map.<String, Object>of("id", g.getId(), "clientName", g.getClientName(),
                        "redirectUri", g.getRedirectUri(), "authorizedAt", Instant.ofEpochSecond(g.getAuthorizedAt()).toString()))
                .collect(Collectors.toList());
    }

    @DeleteMapping("/api/mcp-authorizations")
    public ResponseEntity<?> disconnectAll(HttpServletRequest request, Principal principal) {
        if (!validOrigin(request)) {
            return ResponseEntity.status(403).build();
        }
        grants.revokeAllByUsername(principal.getName());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/api/mcp-authorizations/{id}")
    public ResponseEntity<?> disconnect(HttpServletRequest request, Principal principal, @PathVariable Long id) {
        if (!validOrigin(request)) {
            return ResponseEntity.status(403).build();
        }
        grants.findById(id).filter(g -> g.getUsername().equals(principal.getName())).ifPresent(grants::delete);
        return ResponseEntity.noContent().build();
    }

    private String resource(MultiValueMap<String, String> params, String base) {
        String resource = params.getFirst("resource");
        if (resource == null) {
            return base + PATH;
        }
        return base.equals(resource) ? base + "/" : resource;
    }

    private boolean validScope(MultiValueMap<String, String> params) {
        return !params.containsKey("scope") || SCOPE.equals(params.getFirst("scope"));
    }

    private boolean duplicate(MultiValueMap<String, String> params) {
        return params.values().stream().anyMatch(values -> values.size() > 1);
    }

    private ResponseEntity<?> redirect(String url) {
        return ResponseEntity.status(303).cacheControl(CacheControl.noStore()).location(URI.create(url)).build();
    }

    private ResponseEntity<?> error(String error) {
        return ResponseEntity.badRequest().cacheControl(CacheControl.noStore()).body(Map.of("error", error));
    }
}

package com.huntly.server.mcp.oauth;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.google.common.hash.Hashing;
import com.huntly.server.domain.entity.McpAuthorization;
import com.huntly.server.repository.McpAuthorizationRepository;
import com.huntly.server.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
public class McpOAuthService {
    public static final String SCOPE = "huntly:read";
    public static final String ACCESS_PREFIX = "huntly_at_";
    private static final int ACCESS_SECONDS = 3600;
    private static final SecureRandom RANDOM = new SecureRandom();
    private final McpAuthorizationRepository grants;
    private final UserService users;

    // Unapproved registrations and browser handshakes must not grow the database.
    private final Cache<String, Client> clients = CacheBuilder.newBuilder().maximumSize(1000)
            .expireAfterWrite(1, TimeUnit.DAYS).build();
    private final Cache<String, Request> pending = CacheBuilder.newBuilder().maximumSize(500)
            .expireAfterWrite(10, TimeUnit.MINUTES).build();
    private final Cache<String, Request> codes = CacheBuilder.newBuilder().maximumSize(500)
            .expireAfterWrite(90, TimeUnit.SECONDS).build();

    @Value
    static class Client {
        String name;
        List<String> redirects;
    }

    @Value
    static class Request {
        String username;
        String clientId;
        String clientName;
        String redirectUri;
        String resource;
        String state;
        String challenge;
    }

    String register(String name, List<String> redirects) {
        String id = random();
        clients.put(id, new Client(name, redirects));
        return id;
    }

    String clientName(String clientId, String redirectUri) {
        Client client = clients.getIfPresent(clientId);
        if (client != null) {
            return client.redirects.contains(redirectUri) ? client.name : null;
        }
        return grants.findFirstByClientIdAndRedirectUri(clientId, redirectUri)
                .filter(grant -> grant.getRefreshHash() != null)
                .map(McpAuthorization::getClientName).orElse(null);
    }

    String prepare(Request request) {
        String ticket = random();
        pending.put(ticket, request);
        return ticket;
    }

    Request pending(String ticket, String username, String issuer, boolean consume) {
        Request request = consume ? pending.asMap().remove(ticket) : pending.getIfPresent(ticket);
        return request != null && request.username.equals(username) && McpUrls.isResource(issuer, request.resource)
                ? request : null;
    }

    String approve(Request request) {
        String code = random();
        codes.put(code, request);
        return code;
    }

    @Transactional
    public Map<String, Object> exchange(String code, String clientId, String redirectUri, String verifier,
            String resource) {
        Request request = codes.asMap().remove(code);
        if (request == null || !request.clientId.equals(clientId) || !request.redirectUri.equals(redirectUri)
                || !request.resource.equals(resource) || !verifier.matches("[A-Za-z0-9._~-]{43,128}")
                || !request.challenge.equals(hash(verifier)) || !users.existsByUsername(request.username)) {
            return null;
        }
        grants.deleteByRefreshExpiresAtLessThanEqual(Instant.now().getEpochSecond());
        McpAuthorization grant = new McpAuthorization();
        grant.setClientId(clientId);
        grant.setClientName(request.clientName);
        grant.setRedirectUri(redirectUri);
        grant.setUsername(request.username);
        grant.setResource(resource);
        grant.setAuthorizedAt(Instant.now().getEpochSecond());
        String family = "huntly_rt_" + random();
        grant.setFamilyHash(hash(family));
        return issue(grant, family);
    }

    @Transactional
    public Map<String, Object> refresh(String refresh, String clientId, String issuer, String resource) {
        int separator = refresh.indexOf('.');
        if (separator < 0) {
            return null;
        }
        String family = refresh.substring(0, separator);
        McpAuthorization grant = grants.findByFamilyHash(hash(family)).orElse(null);
        if (grant == null || !grant.getClientId().equals(clientId) || !McpUrls.isResource(issuer, grant.getResource())
                || (resource != null && !resource.equals(grant.getResource()))) {
            return null;
        }
        // A reused, rotated token invalidates the entire grant, including the newest pair.
        if (!grant.getRefreshHash().equals(hash(refresh)) || grant.getRefreshExpiresAt() <= Instant.now().getEpochSecond()
                || !users.existsByUsername(grant.getUsername())) {
            grants.delete(grant);
            return null;
        }
        return issue(grant, family);
    }

    private Map<String, Object> issue(McpAuthorization grant, String family) {
        String access = ACCESS_PREFIX + random();
        String refresh = family + "." + random();
        grant.setAccessHash(hash(access));
        grant.setRefreshHash(hash(refresh));
        grant.setAccessExpiresAt(Instant.now().plusSeconds(ACCESS_SECONDS).getEpochSecond());
        grant.setRefreshExpiresAt(Instant.now().plus(90, ChronoUnit.DAYS).getEpochSecond());
        grants.save(grant);
        return Map.of("token_type", "Bearer", "access_token", access, "expires_in", ACCESS_SECONDS,
                "refresh_token", refresh, "scope", SCOPE);
    }

    public boolean accepts(String token, String resource) {
        return grants.findByAccessHash(hash(token))
                .filter(g -> g.getResource().equals(resource) && g.getAccessExpiresAt() > Instant.now().getEpochSecond())
                .filter(g -> users.existsByUsername(g.getUsername())).isPresent();
    }

    @Transactional
    public void revoke(String token, String clientId) {
        String digest = hash(token);
        int separator = token.indexOf('.');
        if (separator > 0) {
            grants.findByFamilyHash(hash(token.substring(0, separator)))
                    .filter(g -> g.getClientId().equals(clientId) && g.getRefreshHash().equals(digest))
                    .ifPresent(grants::delete);
        } else {
            grants.findByAccessHash(digest).filter(g -> g.getClientId().equals(clientId)).ifPresent(grants::delete);
        }
    }

    @Transactional
    public void grantReader(String username, String resource, String accessHash, String code) {
        Instant now = Instant.now();
        grants.deleteByRefreshExpiresAtLessThanEqual(now.getEpochSecond());
        McpAuthorization grant = new McpAuthorization();
        grant.setUsername(username);
        grant.setClientId(random());
        grant.setClientName("Huntly AI Reader · " + code);
        grant.setResource(resource);
        grant.setRedirectUri(resource);
        grant.setAuthorizedAt(now.getEpochSecond());
        grant.setAccessHash(accessHash);
        grant.setAccessExpiresAt(now.plus(90, ChronoUnit.DAYS).getEpochSecond());
        grant.setRefreshExpiresAt(grant.getAccessExpiresAt());
        grants.save(grant);
    }

    static String random() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hash(String value) {
        byte[] digest = Hashing.sha256().hashString(value, StandardCharsets.UTF_8).asBytes();
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
    }
}

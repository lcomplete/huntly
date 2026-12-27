package com.huntly.server.mcp.oauth;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import com.huntly.interfaces.external.model.LibrarySaveStatus;
import com.huntly.server.domain.entity.Page;
import com.huntly.server.mcp.McpToolRegistry;
import com.huntly.server.mcp.McpUtils;
import com.huntly.server.repository.PageRepository;
import com.huntly.server.util.MarkdownUtils;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import javax.servlet.http.HttpServletRequest;
import java.security.Principal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static com.huntly.server.mcp.oauth.McpOAuthService.hash;
import static com.huntly.server.mcp.oauth.McpUrls.issuer;

@RestController
@RequiredArgsConstructor
public class BrowserReaderController {
    private static final String BASE = "/api/mcp/reader";
    private static final String COOKIE = "huntly_reader";
    private static final String APPROVAL = "/api/mcp-authorizations/reader/{id}";
    private final McpOAuthService grants;
    private final McpToolRegistry tools;
    private final PageRepository pages;
    private final McpUtils utils;
    private final Cache<String, Pairing> pending = CacheBuilder.newBuilder().maximumSize(500)
            .expireAfterWrite(10, TimeUnit.MINUTES).build();

    @Value
    private static class Pairing {
        String resource;
        String accessHash;
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Void> readerError(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatus()).build();
    }

    // Only the requesting browser gets the secret. The shareable URL identifies the request.
    @PostMapping(value = BASE + "/session", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<?> start(HttpServletRequest request, Principal principal,
            @CookieValue(value = COOKIE, defaultValue = "") String cookie) {
        requireSameOrigin(request);
        Map<String, String> current = session(request, principal, cookie);
        if (!"none".equals(current.get("state"))) {
            return ResponseEntity.ok(current);
        }
        String secret = McpOAuthService.random();
        String id = hash("pair:" + secret);
        pending.put(id, new Pairing(issuer(request) + "/ai", hash(secret)));
        ResponseCookie reader = ResponseCookie.from(COOKIE, secret).httpOnly(true).sameSite("Strict")
                .secure(request.isSecure()).path(BASE).maxAge(Duration.ofDays(90)).build();
        return ResponseEntity.ok().header(HttpHeaders.SET_COOKIE, reader.toString())
                .body(approval(request, id));
    }

    @GetMapping(BASE + "/session")
    public Map<String, String> session(HttpServletRequest request, Principal principal,
            @CookieValue(value = COOKIE, defaultValue = "") String cookie) {
        if (principal != null) {
            return Map.of("state", "ready");
        }
        String id = hash("pair:" + cookie);
        Pairing pairing = pending.getIfPresent(id);
        if (pairing != null && pairing.resource.equals(issuer(request) + "/ai")) {
            return approval(request, id);
        }
        return Map.of("state", accepts(request, cookie) ? "ready" : "none");
    }

    private Map<String, String> approval(HttpServletRequest request, String id) {
        return Map.of("state", "pending", "requestId", id, "verificationCode", id.substring(0, 8),
                "approvalUrl", issuer(request) + "/ai/approve?request_id=" + id);
    }

    @GetMapping(APPROVAL)
    public Map<String, String> review(@PathVariable String id, HttpServletRequest request, Principal principal) {
        pairing(id, request);
        return Map.of("username", principal.getName());
    }

    @PostMapping(value = APPROVAL, consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> decide(@PathVariable String id, @RequestBody Map<String, Boolean> decision,
            HttpServletRequest request, Principal principal) {
        requireSameOrigin(request);
        Pairing pairing = pairing(id, request);
        synchronized (pairing) {
            if (pending.getIfPresent(id) != pairing) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            }
            if (Boolean.TRUE.equals(decision.get("allow"))) {
                grants.grantReader(principal.getName(), pairing.resource, pairing.accessHash, id.substring(0, 8));
            }
            pending.invalidate(id);
        }
        return ResponseEntity.noContent().build();
    }

    @GetMapping(BASE + "/content")
    public Object content(HttpServletRequest request, Principal principal,
            @CookieValue(value = COOKIE, defaultValue = "") String cookie,
            @RequestParam(required = false) Long collection, @RequestParam(required = false) String library,
            @RequestParam(required = false) Long page,
            @RequestParam(required = false) Integer limit, @RequestParam(defaultValue = "0") int offset,
            @RequestParam(name = "start_date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam(name = "end_date", required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        if (principal == null && !accepts(request, cookie)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        if (page != null) {
            Page saved = pages.findById(page).filter(this::inLibrary)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
            var item = utils.toMcpPageItemFromEntity(saved, true);
            if (item.getContent() != null && "article".equals(item.getContentType())) {
                item.setContent(MarkdownUtils.htmlToMarkdown(item.getContent()));
            }
            return item;
        }
        if (collection == null && library == null) {
            return tools.getTool("list_collections").execute(Map.of());
        }
        if (offset < 0 || (limit != null && (limit < 1 || limit > 100)) || (start != null && end != null && start.isAfter(end))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        Map<String, Object> args = new HashMap<>();
        args.put("offset", offset);
        if (limit != null) args.put("limit", limit);
        if (start != null) args.put("start_date", start.toString());
        if (end != null) args.put("end_date", end.toString());
        if (collection != null || "unsorted".equals(library)) {
            if (collection != null) args.put("collection_id", collection);
            else args.put("unsorted", true);
            return tools.getTool("list_collection_content").execute(args);
        }
        if (!Set.of("my_list", "read_later", "starred", "archive").contains(library)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        args.put("type", library);
        return tools.getTool("get_library_content").execute(args);
    }

    private boolean inLibrary(Page page) {
        Integer status = page.getLibrarySaveStatus();
        return Boolean.TRUE.equals(page.getStarred()) || Boolean.TRUE.equals(page.getReadLater())
                || status != null && (status == LibrarySaveStatus.SAVED.getCode() || status == LibrarySaveStatus.ARCHIVED.getCode());
    }

    private boolean accepts(HttpServletRequest request, String cookie) {
        return !cookie.isEmpty() && grants.accepts(cookie, issuer(request) + "/ai");
    }

    private Pairing pairing(String id, HttpServletRequest request) {
        Pairing pairing = pending.getIfPresent(id);
        if (pairing == null || !pairing.resource.equals(issuer(request) + "/ai")) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return pairing;
    }

    private void requireSameOrigin(HttpServletRequest request) {
        if (!issuer(request).equals(request.getHeader("Origin"))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
    }
}

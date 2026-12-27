package com.huntly.server.mcp;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.huntly.server.domain.entity.McpAuthorization;
import com.huntly.server.mcp.oauth.McpOAuthController;
import com.huntly.server.mcp.oauth.McpOAuthService;
import com.huntly.server.repository.McpAuthorizationRepository;
import com.huntly.server.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class McpOAuthTest {
    private static final String RESOURCE = "http://localhost/api/mcp";
    private static final String CALLBACK = "http://127.0.0.1:9123/callback";
    private static final String CONSENT = "/api/mcp-authorizations/consent";
    // RFC 7636 Appendix B
    private static final String VERIFIER = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk";
    private static final String CHALLENGE = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM";
    private final ObjectMapper mapper = new ObjectMapper();
    private final McpAuthorizationRepository grants = mock(McpAuthorizationRepository.class);
    private MockMvc mvc;
    private McpOAuthService service;
    private String client;

    @BeforeEach
    void setup() throws Exception {
        UserService users = mock(UserService.class);
        when(users.existsByUsername("reader")).thenReturn(true);
        service = new McpOAuthService(grants, users);
        mvc = MockMvcBuilders.standaloneSetup(new McpOAuthController(service, grants)).build();
        client = json(mvc.perform(register(CALLBACK)).andExpect(status().isCreated())).get("client_id").asText();
    }

    @Test
    void revokeAllChecksOriginAndUsesOnlyTheSignedInAccount() throws Exception {
        mvc.perform(delete("/api/mcp-authorizations").principal(() -> "reader")
                .header("Origin", "https://other.example")).andExpect(status().isForbidden());
        verify(grants, never()).revokeAllByUsername(any());
        mvc.perform(delete("/api/mcp-authorizations").principal(() -> "reader")
                .header("Origin", "http://localhost").param("username", "other")).andExpect(status().isNoContent());
        verify(grants).revokeAllByUsername("reader");
        verify(grants, never()).revokeAllByUsername("other");
    }

    @Test
    void discoveryAdvertisesSameResourceAndEndpoints() throws Exception {
        mvc.perform(get("/.well-known/oauth-protected-resource"))
                .andExpect(jsonPath("$.resource").value("http://localhost/"));
        mvc.perform(get("/.well-known/oauth-protected-resource/api/mcp"))
                .andExpect(jsonPath("$.resource").value(RESOURCE))
                .andExpect(jsonPath("$.authorization_servers[0]").value("http://localhost"));
        mvc.perform(get("/.well-known/oauth-authorization-server"))
                .andExpect(jsonPath("$.registration_endpoint").value("http://localhost/oauth/register"))
                .andExpect(jsonPath("$.code_challenge_methods_supported[0]").value("S256"));
    }

    @Test
    void registrationExplainsWhenTheHuntlyHostRequiresHttps() throws Exception {
        String callback = "https://antigravity.google/oauth-callback";
        mvc.perform(register(callback).with(request -> {
            request.setServerName("macmini");
            request.setServerPort(8088);
            return request;
        })).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_request"))
                .andExpect(jsonPath("$.error_description").value(org.hamcrest.Matchers.containsString("HTTPS")));
        mvc.perform(register(callback)).andExpect(status().isCreated());
        mvc.perform(register(callback).with(request -> {
            request.setServerName("huntly.example");
            request.setScheme("https");
            request.setServerPort(443);
            return request;
        })).andExpect(status().isCreated());
    }

    @Test
    void rejectsUnsafeRedirectsMismatchedClientsAndInvalidScopes() throws Exception {
        for (String uri : new String[]{"http://example.org/callback", "https://x@y.org", "javascript:alert(0)", CALLBACK + "#x"}) {
            mvc.perform(register(uri)).andExpect(status().isBadRequest());
        }
        mvc.perform(authorize(CALLBACK + "/other", "S256")).andExpect(status().isBadRequest());
        mvc.perform(authorize(CALLBACK, "plain")).andExpect(status().isBadRequest());
        mvc.perform(authorize(CALLBACK, "S256").param("scope", "write")).andExpect(status().isBadRequest());
        mvc.perform(authorize(CALLBACK, "S256").param("resource", "https://other.example/mcp"))
                .andExpect(jsonPath("$.error").value("invalid_target"));
        mvc.perform(authorize(CALLBACK, "S256").param("client_id", "duplicate")).andExpect(status().isBadRequest());
    }

    @Test
    void consentIsOneTimeAndBoundToUserAndOrigin() throws Exception {
        String ticket = ticket();
        mvc.perform(get(CONSENT).principal(() -> "other").param("request_id", ticket))
                .andExpect(status().isBadRequest());
        mvc.perform(decide(ticket, "allow").header("Origin", "null").header("Sec-Fetch-Site", "cross-site"))
                .andExpect(status().isForbidden());
        mvc.perform(decide(ticket, "deny").header("Origin", "null").header("Sec-Fetch-Site", "same-origin"))
                .andExpect(status().isSeeOther())
                .andExpect(redirectedUrl(CALLBACK + "?error=access_denied&state=state&iss=http%3A%2F%2Flocalhost"));
        mvc.perform(decide(ticket, "allow")).andExpect(status().isBadRequest());
        verify(grants, never()).save(any());
    }

    @Test
    void homeGrantIsBoundToTheAuthorizedResource() throws Exception {
        String requestId = parameter(mvc.perform(authorize(CALLBACK, "S256")
                .param("resource", "http://localhost/")), "request_id");
        String code = parameter(mvc.perform(decide(requestId, "allow")), "code");
        mvc.perform(exchange(code, VERIFIER)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_grant"));
        verify(grants, never()).save(any());
    }

    @Test
    void invalidVerifierCannotExchangeCode() throws Exception {
        mvc.perform(exchange(code(), VERIFIER + "a")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("invalid_grant"));
        verify(grants, never()).save(any());
    }

    @Test
    void rotatesTokensAndRevokesOnRefreshReplay() throws Exception {
        when(grants.save(any())).thenAnswer(call -> {
            McpAuthorization grant = call.getArgument(0);
            when(grants.findByFamilyHash(grant.getFamilyHash())).thenReturn(Optional.of(grant));
            when(grants.findByAccessHash(grant.getAccessHash())).thenReturn(Optional.of(grant));
            return grant;
        });
        String code = code();
        JsonNode pair = json(mvc.perform(exchange(code, VERIFIER)).andExpect(status().isOk()));
        mvc.perform(exchange(code, VERIFIER)).andExpect(status().isBadRequest());
        String access = pair.get("access_token").asText();
        String refresh = pair.get("refresh_token").asText();
        assertThat(service.accepts(access, RESOURCE)).isTrue();
        assertThat(service.accepts(access, "https://other.example/api/mcp")).isFalse();
        JsonNode rotated = json(mvc.perform(refresh(refresh)).andExpect(status().isOk()));
        assertThat(rotated.get("access_token").asText()).isNotEqualTo(access);
        assertThat(rotated.get("refresh_token").asText()).isNotEqualTo(refresh);
        mvc.perform(refresh(refresh)).andExpect(status().isBadRequest());
        verify(grants).delete(any(McpAuthorization.class));
    }

    private MockHttpServletRequestBuilder register(String uri) {
        return post("/oauth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"client_name\":\"Reader\",\"redirect_uris\":[\"" + uri + "\"]}");
    }

    private MockHttpServletRequestBuilder authorize(String uri, String method) {
        return get("/oauth/authorize").principal(() -> "reader").param("state", "state")
                .param("client_id", client).param("redirect_uri", uri).param("response_type", "code")
                .param("code_challenge_method", method).param("code_challenge", CHALLENGE);
    }

    private String ticket() throws Exception {
        return parameter(mvc.perform(authorize(CALLBACK, "S256").param("resource", RESOURCE)), "request_id");
    }

    private String code() throws Exception {
        return parameter(mvc.perform(decide(ticket(), "allow")), "code");
    }

    private MockHttpServletRequestBuilder decide(String ticket, String decision) {
        return post(CONSENT).principal(() -> "reader").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("request_id", ticket).param("decision", decision);
    }

    private MockHttpServletRequestBuilder exchange(String code, String verifier) {
        return post("/oauth/token").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("client_id", client).param("grant_type", "authorization_code").param("resource", RESOURCE)
                .param("code", code).param("redirect_uri", CALLBACK).param("code_verifier", verifier);
    }

    private MockHttpServletRequestBuilder refresh(String refresh) {
        return post("/oauth/token").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("client_id", client).param("grant_type", "refresh_token").param("refresh_token", refresh);
    }

    private String parameter(ResultActions actions, String name) throws Exception {
        String url = actions.andExpect(status().isSeeOther()).andReturn().getResponse().getRedirectedUrl();
        return UriComponentsBuilder.fromUriString(url).build().getQueryParams().getFirst(name);
    }

    private JsonNode json(ResultActions actions) throws Exception {
        return mapper.readTree(actions.andReturn().getResponse().getContentAsString());
    }
}

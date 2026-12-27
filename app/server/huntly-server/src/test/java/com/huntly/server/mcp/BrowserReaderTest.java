package com.huntly.server.mcp;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.huntly.server.domain.entity.McpAuthorization;
import com.huntly.server.domain.entity.Page;
import com.huntly.server.handler.CustomExceptionHandler;
import com.huntly.server.mcp.oauth.BrowserReaderController;
import com.huntly.server.mcp.oauth.McpOAuthController;
import com.huntly.server.mcp.oauth.McpOAuthService;
import com.huntly.server.mcp.tool.McpTool;
import com.huntly.server.repository.McpAuthorizationRepository;
import com.huntly.server.repository.PageRepository;
import com.huntly.server.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import javax.servlet.http.Cookie;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class BrowserReaderTest {
    private static final String BASE = "/api/mcp/reader";
    private static final String APPROVE = "/api/mcp-authorizations/reader/";
    private final McpAuthorizationRepository grants = mock(McpAuthorizationRepository.class);
    private final McpToolRegistry tools = mock(McpToolRegistry.class);
    private final PageRepository pages = mock(PageRepository.class);
    private final UserService users = mock(UserService.class);
    private final McpOAuthService oauth = new McpOAuthService(grants, users);
    private MockMvc mvc;
    private Cookie cookie;
    private String id;

    @BeforeEach
    void requestAccess() throws Exception {
        when(users.existsByUsername("owner")).thenReturn(true);
        when(grants.save(any())).thenAnswer(call -> {
            McpAuthorization grant = call.getArgument(0);
            when(grants.findByAccessHash(grant.getAccessHash())).thenReturn(Optional.of(grant));
            when(grants.findById(12L)).thenReturn(Optional.of(grant));
            doAnswer(ignored -> {
                when(grants.findByAccessHash(grant.getAccessHash())).thenReturn(Optional.empty());
                return null;
            }).when(grants).delete(grant);
            return grant;
        });
        mvc = MockMvcBuilders.standaloneSetup(new BrowserReaderController(oauth, tools, pages, new McpUtils()),
                new McpOAuthController(oauth, grants)).setControllerAdvice(new CustomExceptionHandler()).build();
        var response = mvc.perform(post(BASE + "/session").header("Origin", "http://localhost")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.state").value("pending"))
                .andReturn().getResponse();
        String header = response.getHeader("Set-Cookie");
        assertThat(header).contains("HttpOnly", "SameSite=Strict", "Path=" + BASE);
        cookie = new Cookie("huntly_reader", header.split("[=;]")[1]);
        id = new ObjectMapper().readTree(response.getContentAsString()).get("requestId").asText();
        assertThat(response.getContentAsString()).doesNotContain(cookie.getValue());
    }

    private MockHttpServletRequestBuilder decide(boolean allow) {
        return post(APPROVE + id).principal(() -> "owner").contentType(MediaType.APPLICATION_JSON)
                .content("{\"allow\":" + allow + "}");
    }

    @Test
    void desktopApprovalUsesTheExactHomeOriginAndResumesTheSameRequest() throws Exception {
        var response = mvc.perform(post("http://macmini:8088" + BASE + "/session")
                        .header("Origin", "http://macmini:8088").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk()).andReturn().getResponse();
        var session = new ObjectMapper().readTree(response.getContentAsString());
        String requestId = session.get("requestId").asText();
        String url = "http://macmini:8088/ai/approve?request_id=" + requestId;
        assertThat(session.get("approvalUrl").asText()).isEqualTo(url);
        assertThat(session.get("verificationCode").asText()).isEqualTo(requestId.substring(0, 8));
        String secret = response.getHeader("Set-Cookie").split("[=;]")[1];
        assertThat(response.getContentAsString()).doesNotContain(secret);
        mvc.perform(get("http://macmini:8088" + BASE + "/session").cookie(new Cookie("huntly_reader", secret)))
                .andExpect(jsonPath("$.approvalUrl").value(url));
    }

    @Test
    void linkAloneIsNotAccessAndApprovalIsOneTimeAndRevocable() throws Exception {
        mvc.perform(get(BASE + "/content").cookie(cookie)).andExpect(status().isUnauthorized());
        mvc.perform(get(APPROVE + id).principal(() -> "owner")).andExpect(status().isOk());
        verify(grants, never()).save(any());
        mvc.perform(decide(true).header("Origin", "https://other.example")).andExpect(status().isForbidden());
        mvc.perform(decide(true).header("Origin", "http://localhost")).andExpect(status().isNoContent());
        mvc.perform(decide(true).header("Origin", "http://localhost")).andExpect(status().isNotFound());
        mvc.perform(get(BASE + "/content").cookie(new Cookie("huntly_reader", id))).andExpect(status().isUnauthorized());
        mvc.perform(get(BASE + "/session").cookie(cookie)).andExpect(jsonPath("$.state").value("ready"));
        mvc.perform(get(BASE + "/session").cookie(cookie).with(req -> {
            req.setServerName("other.example");
            return req;
        })).andExpect(jsonPath("$.state").value("none"));
        assertThat(oauth.accepts(cookie.getValue(), "http://localhost/api/mcp")).isFalse();
        McpTool tree = mock(McpTool.class);
        when(tools.getTool("list_collections")).thenReturn(tree);
        when(tree.execute(Map.of())).thenReturn(Map.of("groups", java.util.List.of("Research")));
        mvc.perform(get(BASE + "/content").cookie(cookie)).andExpect(jsonPath("$.groups[0]").value("Research"));
        mvc.perform(delete("/api/mcp-authorizations/12").principal(() -> "owner")).andExpect(status().isNoContent());
        mvc.perform(get(BASE + "/content").cookie(cookie)).andExpect(status().isUnauthorized());
    }

    @Test
    void denialAndInvalidOriginsNeverGrantAccess() throws Exception {
        mvc.perform(post(BASE + "/session").contentType(MediaType.APPLICATION_JSON).content("{}")
                .header("Origin", "https://other.example")).andExpect(status().isForbidden());
        mvc.perform(decide(false).header("Origin", "http://localhost")).andExpect(status().isNoContent());
        mvc.perform(decide(true).header("Origin", "http://localhost")).andExpect(status().isNotFound());
        mvc.perform(get(BASE + "/session").cookie(cookie)).andExpect(jsonPath("$.state").value("none"));
        verify(grants, never()).save(any());
    }

    @Test
    void onlySavedPagesCanBeReadAndListingNeverMergesSources() throws Exception {
        mvc.perform(decide(true).header("Origin", "http://localhost")).andExpect(status().isNoContent());
        McpTool contents = mock(McpTool.class);
        when(tools.getTool("list_collection_content")).thenReturn(contents);
        mvc.perform(get(BASE + "/content?collection=31").cookie(cookie)).andExpect(status().isOk());
        verify(contents).execute(Map.of("collection_id", 31L, "offset", 0));
        verify(tools, never()).getTool("get_library_content");
        Page page = new Page();
        page.setId(44L);
        page.setUrl("https://example.com/article");
        page.setTitle("Private browsing history");
        when(pages.findById(44L)).thenReturn(Optional.of(page));
        mvc.perform(get(BASE + "/content?page=44").cookie(cookie)).andExpect(status().isNotFound());
        page.setReadLater(true);
        mvc.perform(get(BASE + "/content?page=44").cookie(cookie))
                .andExpect(jsonPath("$.id").value(44))
                .andExpect(jsonPath("$.url").value("https://example.com/article"))
                .andExpect(jsonPath("$.huntlyUrl").value("http://localhost/page/44"));
    }

    @Test
    void listRequestsPassOnlyBoundedPagesAndDatesToTheExistingTools() throws Exception {
        var library = mock(McpTool.class);
        when(tools.getTool("get_library_content")).thenReturn(library);
        mvc.perform(get(BASE + "/content?library=read_later&limit=10&offset=30&start_date=2026-01-01&end_date=2026-01-07")
                .principal(() -> "owner")).andExpect(status().isOk());
        verify(library).execute(Map.of("type", "read_later", "limit", 10, "offset", 30,
                "start_date", "2026-01-01", "end_date", "2026-01-07"));
        for (String invalid : new String[]{"limit=0", "limit=101", "offset=-1", "start_date=2026-01-07&end_date=2026-01-01"}) {
            mvc.perform(get(BASE + "/content?collection=31&" + invalid).principal(() -> "owner"))
                    .andExpect(status().isBadRequest());
        }
        verify(tools, never()).getTool("list_collection_content");
    }
}

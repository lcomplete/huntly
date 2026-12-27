package com.huntly.server.mcp;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.huntly.interfaces.external.dto.HighlightListItem;
import com.huntly.interfaces.external.dto.PageItem;
import com.huntly.server.domain.entity.Page;
import com.huntly.server.mcp.dto.McpPageItem;
import com.huntly.server.mcp.tool.GetContentDetailsTool;
import com.huntly.server.mcp.tool.GetHighlightsTool;
import com.huntly.server.repository.PageRepository;
import com.huntly.server.service.PageHighlightService;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class McpUtilsTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final McpUtils utils = new McpUtils();

    @Test
    void listsAndHighlightsExposeOnlyTheOriginalLink() {
        PageItem item = new PageItem();
        item.setId(11L);
        item.setUrl("https://example.com/article");
        for (var result : List.of(utils.toMcpPageItem(item, true), utils.toMcpPageItem(item, false),
                utils.toMcpTweetItem(item), utils.toMcpGithubItem(item, true))) {
            var json = mapper.valueToTree(result);
            assertThat(json.path("url").asText()).isEqualTo(item.getUrl());
            assertThat(json.has("huntlyUrl")).isFalse();
        }

        var service = mock(PageHighlightService.class);
        var highlight = new HighlightListItem();
        highlight.setPageUrl(item.getUrl());
        when(service.getHighlightList(any())).thenReturn(new PageImpl<>(List.of(highlight)));
        var result = new GetHighlightsTool(service, utils).execute(Map.of());
        var json = mapper.valueToTree(result).at("/highlights/0");
        assertThat(json.path("pageUrl").asText()).isEqualTo(item.getUrl());
        assertThat(json.has("huntlyUrl")).isFalse();
    }

    @Test
    void onlyOneRequestedIdAddsTheHuntlyLinkEvenWhenABatchHasJustOneMatch() {
        var pages = mock(PageRepository.class);
        var page = new Page();
        page.setId(11L);
        page.setUrl("https://example.com/article");
        when(pages.findAllById(any())).thenReturn(List.of(page));
        var tool = new GetContentDetailsTool(pages, utils);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        try {
            var single = mapper.valueToTree(tool.execute(Map.of("ids", List.of(11)))).at("/items/0");
            assertThat(single.path("url").asText()).isEqualTo(page.getUrl());
            assertThat(single.path("huntlyUrl").asText()).isEqualTo("http://localhost/page/11");
            var batch = mapper.valueToTree(tool.execute(Map.of("ids", List.of(11, 22)))).at("/items/0");
            assertThat(batch.path("url").asText()).isEqualTo(page.getUrl());
            assertThat(batch.has("huntlyUrl")).isFalse();
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }

    @Test
    void toMcpPageItemKeepsCollectionMetadataInTitleOnlyMode() {
        Instant collectedAt = Instant.parse("2026-04-28T10:15:30Z");
        PageItem pageItem = new PageItem();
        pageItem.setId(11L);
        pageItem.setTitle("Collected article");
        pageItem.setUrl("https://example.com/article");
        pageItem.setCollectionId(42L);
        pageItem.setCollectedAt(collectedAt);

        McpPageItem result = new McpUtils().toMcpPageItem(pageItem, true);

        assertThat(result.getId()).isEqualTo(11L);
        assertThat(result.getTitle()).isEqualTo("Collected article");
        assertThat(result.getCollectionId()).isEqualTo(42L);
        assertThat(result.getCollectedAt()).isEqualTo(collectedAt.toString());
    }
}

package com.huntly.server.mcp;

import com.huntly.interfaces.external.dto.PageItem;
import com.huntly.interfaces.external.model.LibrarySaveStatus;
import com.huntly.interfaces.external.query.PageListQuery;
import com.huntly.interfaces.external.query.PageListSort;
import com.huntly.server.domain.vo.CollectionGroupVO;
import com.huntly.server.domain.vo.CollectionTreeVO;
import com.huntly.server.domain.vo.CollectionVO;
import com.huntly.server.mcp.dto.McpPageItem;
import com.huntly.server.mcp.tool.GetLibraryContentTool;
import com.huntly.server.mcp.tool.ListCollectionContentTool;
import com.huntly.server.mcp.tool.ListCollectionsTool;
import com.huntly.server.service.CollectionService;
import com.huntly.server.service.PageListService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;
import java.util.Collections;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CollectionMcpToolsTest {

    @Test
    void listCollectionsReturnsAgentFriendlyTree() {
        CollectionService collectionService = mock(CollectionService.class);
        CollectionTreeVO tree = new CollectionTreeVO();
        tree.setUnsortedCount(3L);

        CollectionGroupVO group = new CollectionGroupVO();
        group.setId(1L);
        group.setName("Knowledge");
        group.setDisplaySequence(2);

        CollectionVO collection = new CollectionVO();
        collection.setId(42L);
        collection.setGroupId(1L);
        collection.setName("Daily Reads");
        collection.setPageCount(8L);
        CollectionVO child = new CollectionVO();
        child.setId(57L);
        child.setParentId(42L);
        child.setName("周末精读");
        collection.getChildren().add(child);
        group.setCollections(List.of(collection));
        tree.setGroups(List.of(group));

        when(collectionService.getTree()).thenReturn(tree);

        ListCollectionsTool tool = new ListCollectionsTool(collectionService);
        Map<String, Object> response = asMap(tool.execute(Map.of()));

        assertThat(response.get("unsorted_count")).isEqualTo(3L);
        List<Map<String, Object>> groups = asMapList(response.get("groups"));
        assertThat(groups).hasSize(1);
        assertThat(groups.get(0)).containsEntry("name", "Knowledge");

        List<Map<String, Object>> collections = asMapList(groups.get(0).get("collections"));
        assertThat(collections.get(0))
                .containsEntry("id", 42L)
                .containsEntry("name", "Daily Reads")
                .containsEntry("page_count", 8L);
        assertThat(asMapList(collections.get(0).get("children")).get(0))
                .containsEntry("id", 57L)
                .containsEntry("parent_id", 42L)
                .containsEntry("name", "周末精读");
    }

    @Test
    void listCollectionContentBuildsCollectionQuery() {
        PageListService pageListService = mock(PageListService.class);
        PageItem pageItem = new PageItem();
        pageItem.setId(9L);
        pageItem.setTitle("Collected item");
        pageItem.setCollectionId(42L);
        when(pageListService.getPageItems(any(PageListQuery.class), eq(30))).thenReturn(List.of(pageItem));

        ListCollectionContentTool tool = new ListCollectionContentTool(pageListService, new McpUtils());
        Map<String, Object> response = asMap(tool.execute(Map.of(
                "collection_id", 42,
                "source_type", "tweet",
                "offset", 30,
                "limit", 10
        )));

        ArgumentCaptor<PageListQuery> queryCaptor = ArgumentCaptor.forClass(PageListQuery.class);
        verify(pageListService).getPageItems(queryCaptor.capture(), eq(30));
        PageListQuery query = queryCaptor.getValue();
        assertThat(query.getCollectionId()).isEqualTo(42L);
        assertThat(query.getReadLater()).isNull();
        assertThat(query.getFilterUnsorted()).isNull();
        assertThat(query.getSort()).isEqualTo(PageListSort.COLLECTED_AT);
        assertThat(query.getSaveStatus()).isEqualTo(LibrarySaveStatus.SAVED);
        assertThat(query.getIncludeArchived()).isTrue();
        assertThat(query.getContentFilterType()).isEqualTo(2);
        assertThat(query.getCount()).isEqualTo(10);

        assertThat(response.get("count")).isEqualTo(1);
        assertThat(response).containsEntry("has_more", false).doesNotContainKey("next_offset");
        assertThat(response.get("collection_id")).isEqualTo(42L);
        assertThat(response.get("unsorted")).isEqualTo(false);
    }

    @Test
    void listCollectionContentBuildsUnsortedQuery() {
        PageListService pageListService = mock(PageListService.class);
        when(pageListService.getPageItems(any(PageListQuery.class), eq(0))).thenReturn(List.of());

        ListCollectionContentTool tool = new ListCollectionContentTool(pageListService, new McpUtils());
        tool.execute(Map.of("unsorted", true, "limit", 5));

        ArgumentCaptor<PageListQuery> queryCaptor = ArgumentCaptor.forClass(PageListQuery.class);
        verify(pageListService).getPageItems(queryCaptor.capture(), eq(0));
        PageListQuery query = queryCaptor.getValue();
        assertThat(query.getCollectionId()).isNull();
        assertThat(query.getFilterUnsorted()).isTrue();
        assertThat(query.getSort()).isEqualTo(PageListSort.UNSORTED_SAVED_AT);
        assertThat(query.getCount()).isEqualTo(5);
    }

    @Test
    void libraryReturnsCompactPagesAndOnlyAdvertisesANextPageWhenItExists() {
        var service = mock(PageListService.class);
        var item = new PageItem();
        item.setTitle("Saved article");
        item.setMarkRead(false);
        item.setDescription("Long description");
        when(service.getPageItems(any(), eq(0))).thenReturn(Collections.nCopies(21, item));
        when(service.getPageItems(any(), eq(20))).thenReturn(Collections.nCopies(20, item));

        var tool = new GetLibraryContentTool(service, new McpUtils());
        var first = asMap(tool.execute(Map.of("type", "read_later")));
        var query = ArgumentCaptor.forClass(PageListQuery.class);
        verify(service).getPageItems(query.capture(), eq(0));
        assertThat(query.getValue().getCount()).isEqualTo(20);
        assertThat(first).containsEntry("count", 20).containsEntry("has_more", true).containsEntry("next_offset", 20);
        var items = (List<?>) first.get("items");
        assertThat(items).hasSize(20);
        var compact = (McpPageItem) items.get(0);
        assertThat(compact.getMarkRead()).isFalse();
        assertThat(compact.getDescription()).isNull();

        var last = asMap(tool.execute(Map.of("type", "read_later", "offset", 20, "title_only", false)));
        assertThat(last).containsEntry("count", 20).containsEntry("has_more", false).doesNotContainKey("next_offset");
        assertThat(((McpPageItem) ((List<?>) last.get("items")).get(0)).getDescription()).isEqualTo("Long description");
    }

    @Test
    void listCollectionContentRejectsAmbiguousTarget() {
        ListCollectionContentTool tool = new ListCollectionContentTool(mock(PageListService.class), new McpUtils());

        Map<String, Object> response = asMap(tool.execute(Map.of(
                "collection_id", 42,
                "unsorted", true
        )));

        assertThat(response.get("error")).isEqualTo("Use either collection_id or unsorted, not both");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> asMap(Object value) {
        return (Map<String, Object>) value;
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> asMapList(Object value) {
        return (List<Map<String, Object>>) value;
    }
}

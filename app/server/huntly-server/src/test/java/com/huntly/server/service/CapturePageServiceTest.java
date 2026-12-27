package com.huntly.server.service;

import com.huntly.interfaces.external.model.LibrarySaveStatus;
import com.huntly.server.domain.entity.Page;
import com.huntly.server.domain.entity.TwitterUserSetting;
import com.huntly.server.repository.ConnectorRepository;
import com.huntly.server.repository.PageRepository;
import com.huntly.server.repository.SourceRepository;
import com.huntly.server.repository.TwitterUserSettingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CapturePageServiceTest {

    @Mock
    private PageRepository pageRepository;

    @Mock
    private LuceneService luceneService;

    @Mock
    private SourceRepository sourceRepository;

    @Mock
    private ConnectorRepository connectorRepository;

    @Mock
    private TwitterUserSettingRepository twitterUserSettingRepository;

    private CapturePageService capturePageService;

    @BeforeEach
    void setUp() {
        capturePageService = new CapturePageService(
                pageRepository,
                luceneService,
                sourceRepository,
                connectorRepository,
                twitterUserSettingRepository
        );
    }

    @Test
    void saveTweetPageMatchesLikeRuleUsingLoginScreenNameFallbackAndIgnoreCase() {
        TwitterUserSetting setting = new TwitterUserSetting();
        setting.setScreenName("Alice");
        setting.setMyself(true);
        setting.setLikeToLibraryType(2); // STARRED
        setting.setLikeToCollectionId(42L);

        Page tweet = createTweetPage("1001", "like", "someone_else");
        when(pageRepository.findTop1ByPageUniqueId("1001")).thenReturn(Optional.empty());
        when(pageRepository.findTop1ByUrl(tweet.getUrl())).thenReturn(Optional.empty());
        when(twitterUserSettingRepository.findFirstByScreenNameIgnoreCase("alice")).thenReturn(Optional.of(setting));
        when(pageRepository.save(any(Page.class))).thenAnswer(inv -> inv.getArgument(0));

        Page saved = capturePageService.saveTweetPage(tweet, "@alice", "", 100, 2);

        assertThat(saved).isNotNull();
        assertThat(saved.getStarred()).isTrue();
        assertThat(saved.getLibrarySaveStatus()).isEqualTo(LibrarySaveStatus.SAVED.getCode());
        assertThat(saved.getCollectionId()).isEqualTo(42L);
        verify(pageRepository).save(any(Page.class));
    }

    @Test
    void saveTweetPageMatchesBookmarkAndLikeRulesUsingMyselfFallbackWhenScreenNamesBlank() {
        TwitterUserSetting myselfSetting = new TwitterUserSetting();
        myselfSetting.setScreenName("lcomplete");
        myselfSetting.setMyself(true);
        myselfSetting.setBookmarkToLibraryType(3); // READ_LATER
        myselfSetting.setBookmarkToCollectionId(11L);
        myselfSetting.setLikeToLibraryType(1); // MY_LIST
        myselfSetting.setLikeToCollectionId(22L);

        when(twitterUserSettingRepository.findFirstByMyselfTrue()).thenReturn(Optional.of(myselfSetting));
        when(pageRepository.save(any(Page.class))).thenAnswer(inv -> inv.getArgument(0));

        Page bookmarked = createTweetPage("2001", "bookmark", "author_a");
        when(pageRepository.findTop1ByPageUniqueId("2001")).thenReturn(Optional.empty());
        when(pageRepository.findTop1ByUrl(bookmarked.getUrl())).thenReturn(Optional.empty());

        Page savedBookmark = capturePageService.saveTweetPage(bookmarked, "", "", 50, 1);
        assertThat(savedBookmark).isNotNull();
        assertThat(savedBookmark.getReadLater()).isTrue();
        assertThat(savedBookmark.getLibrarySaveStatus()).isEqualTo(LibrarySaveStatus.SAVED.getCode());
        assertThat(savedBookmark.getCollectionId()).isEqualTo(11L);

        Page liked = createTweetPage("2002", "like", "author_b");
        when(pageRepository.findTop1ByPageUniqueId("2002")).thenReturn(Optional.empty());
        when(pageRepository.findTop1ByUrl(liked.getUrl())).thenReturn(Optional.empty());

        Page savedLike = capturePageService.saveTweetPage(liked, "", "", 50, 1);
        assertThat(savedLike).isNotNull();
        assertThat(savedLike.getLibrarySaveStatus()).isEqualTo(LibrarySaveStatus.SAVED.getCode());
        assertThat(savedLike.getCollectionId()).isEqualTo(22L);
    }

    @Test
    void saveTweetPageDoesNotApplyMyselfRuleWhenDifferentSignedInScreenNameIsKnown() {
        Page bookmarked = createTweetPage("3001", "bookmark", "author_c");
        when(pageRepository.findTop1ByPageUniqueId("3001")).thenReturn(Optional.empty());
        when(pageRepository.findTop1ByUrl(bookmarked.getUrl())).thenReturn(Optional.empty());
        when(twitterUserSettingRepository.findFirstByScreenNameIgnoreCase("other_account"))
                .thenReturn(Optional.empty());

        Page saved = capturePageService.saveTweetPage(bookmarked, "other_account", "", 50, 5);

        assertThat(saved).isNull();
        verify(twitterUserSettingRepository, never()).findFirstByMyselfTrue();
        verify(pageRepository, never()).save(any(Page.class));
    }

    @Test
    void saveTweetPageUsesBrowserScreenNameForLegacyOtherUserLikes() {
        TwitterUserSetting trackedUser = new TwitterUserSetting();
        trackedUser.setScreenName("Bob");
        trackedUser.setLikeToCollectionId(99L);

        Page liked = createTweetPage("4001", "like", "author_d");
        when(pageRepository.findTop1ByPageUniqueId("4001")).thenReturn(Optional.empty());
        when(pageRepository.findTop1ByUrl(liked.getUrl())).thenReturn(Optional.empty());
        when(twitterUserSettingRepository.findFirstByScreenNameIgnoreCase("bob"))
                .thenReturn(Optional.of(trackedUser));
        when(pageRepository.save(any(Page.class))).thenAnswer(inv -> inv.getArgument(0));

        Page saved = capturePageService.saveTweetPage(liked, "alice", "bob", 100, 0);

        assertThat(saved).isNotNull();
        assertThat(saved.getCollectionId()).isEqualTo(99L);
        assertThat(saved.getLibrarySaveStatus()).isEqualTo(LibrarySaveStatus.SAVED.getCode());
    }

    @Test
    void saveTweetPageMatchesOwnTweetRuleCaseInsensitively() {
        TwitterUserSetting setting = new TwitterUserSetting();
        setting.setScreenName("Alice");
        setting.setTweetToLibraryType(4); // ARCHIVE
        setting.setTweetToCollectionId(77L);

        Page ownTweet = createTweetPage("5001", "timeline", "alice");
        when(pageRepository.findTop1ByPageUniqueId("5001")).thenReturn(Optional.empty());
        when(pageRepository.findTop1ByUrl(ownTweet.getUrl())).thenReturn(Optional.empty());
        when(twitterUserSettingRepository.findFirstByScreenNameIgnoreCase("alice"))
                .thenReturn(Optional.of(setting));
        when(pageRepository.save(any(Page.class))).thenAnswer(inv -> inv.getArgument(0));

        Page saved = capturePageService.saveTweetPage(ownTweet, "alice", "", 100, 0);

        assertThat(saved).isNotNull();
        assertThat(saved.getLibrarySaveStatus()).isEqualTo(LibrarySaveStatus.ARCHIVED.getCode());
        assertThat(saved.getCollectionId()).isEqualTo(77L);
    }

    private Page createTweetPage(String tweetId, String category, String authorScreenName) {
        Page page = new Page();
        page.setPageUniqueId(tweetId);
        page.setCategory(category);
        page.setAuthorScreenName(authorScreenName);
        page.setAuthor(authorScreenName);
        page.setUrl("https://x.com/" + authorScreenName + "/status/" + tweetId);
        page.setContent("tweet " + tweetId);
        return page;
    }
}

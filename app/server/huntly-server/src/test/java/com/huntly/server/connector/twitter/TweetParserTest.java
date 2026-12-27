package com.huntly.server.connector.twitter;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.huntly.interfaces.external.model.ContentType;
import com.huntly.interfaces.external.model.InterceptTweets;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class TweetParserTest {

    String getTestJsonData() throws IOException {
        ClassLoader classLoader = getClass().getClassLoader();
        try (var stream = classLoader.getResourceAsStream("tweet_timeline.json")) {
            assert stream != null;
            var bytes = stream.readAllBytes();
            return new String(bytes, StandardCharsets.UTF_8);
        }
    }

    @Test
    void tweetsToPages() throws IOException {
        InterceptTweets interceptTweets = new InterceptTweets();
        interceptTweets.setCategory("timeline");
        interceptTweets.setJsonData(getTestJsonData());
        TweetParser tweetParser = new TweetParser();
        var pages = tweetParser.tweetsToPages(interceptTweets);
        System.out.println(pages.size());
        assertThat(pages).hasSizeGreaterThanOrEqualTo(30);
    }

    @Test
    void tweetsToPagesUsesUserCoreWhenLegacyUserMissing() throws JsonProcessingException {
        InterceptTweets interceptTweets = new InterceptTweets();
        interceptTweets.setCategory("timeline");
        interceptTweets.setJsonData(timelineJson(List.of(
                timelineTweetEntry("2054479261462040687", coreOnlyUser(), true),
                unavailableTweetEntry(),
                cursorEntry()
        )));

        TweetParser tweetParser = new TweetParser();
        var pages = tweetParser.tweetsToPages(interceptTweets);

        assertThat(pages).hasSize(1);
        assertThat(pages.get(0).getPage().getUrl()).isEqualTo("https://x.com/core_user/status/2054479261462040687");
        assertThat(pages.get(0).getTweetProperties().getUserName()).isEqualTo("Core User");
        assertThat(pages.get(0).getTweetProperties().getUserScreeName()).isEqualTo("core_user");
        assertThat(pages.get(0).getTweetProperties().getUserProfileImageUrl()).isEqualTo("https://example.com/avatar.jpg");
    }

    @Test
    void tweetsToPagesFallsBackToCanonicalUrlWhenScreenNameMissing() throws JsonProcessingException {
        InterceptTweets interceptTweets = new InterceptTweets();
        interceptTweets.setCategory("timeline");
        interceptTweets.setJsonData(timelineJson(List.of(
                timelineTweetEntry("2054479261462040688", legacyUserWithoutScreenName(), false)
        )));

        TweetParser tweetParser = new TweetParser();
        var pages = tweetParser.tweetsToPages(interceptTweets);

        assertThat(pages).hasSize(1);
        assertThat(pages.get(0).getPage().getUrl()).isEqualTo("https://x.com/i/web/status/2054479261462040688");
    }

    @Test
    void tweetsToPagesHandlesObjectCardBindingValues() throws JsonProcessingException {
        InterceptTweets interceptTweets = new InterceptTweets();
        interceptTweets.setCategory("timeline");
        interceptTweets.setJsonData(timelineJson(List.of(
                timelineTweetEntryWithObjectCard("2054479261462040689")
        )));

        TweetParser tweetParser = new TweetParser();
        var pages = tweetParser.tweetsToPages(interceptTweets);

        assertThat(pages).hasSize(1);
        assertThat(pages.get(0).getTweetProperties().getCard()).isNotNull();
        assertThat(pages.get(0).getTweetProperties().getCard().getUrl()).isEqualTo("https://t.co/card");
        assertThat(pages.get(0).getTweetProperties().getCard().getTitle()).isEqualTo("Card title");
        assertThat(pages.get(0).getTweetProperties().getCard().getImageUrl()).isEqualTo("https://example.com/card.jpg");
    }

    @Test
    void tweetsToPagesSupportsXWebHomeTimelineSchema() {
        String xWebJson = "{\n" +
                "  \"data\": {\n" +
                "    \"home\": {\n" +
                "      \"home_timeline_urt\": {\n" +
                "        \"instructions\": [\n" +
                "          {\n" +
                "            \"__typename\": \"TimelineAddEntries\",\n" +
                "            \"entries\": [\n" +
                "              {\n" +
                "                \"entry_id\": \"tweet-2001\",\n" +
                "                \"content\": {\n" +
                "                  \"__typename\": \"TimelineTimelineItem\",\n" +
                "                  \"itemContent\": {\n" +
                "                    \"__typename\": \"TimelineTweet\",\n" +
                "                    \"tweet_results\": {\n" +
                "                      \"result\": {\n" +
                "                        \"__typename\": \"Tweet\",\n" +
                "                        \"rest_id\": \"2001\",\n" +
                "                        \"core\": {\n" +
                "                          \"user_results\": {\n" +
                "                            \"result\": {\n" +
                "                              \"__typename\": \"User\",\n" +
                "                              \"rest_id\": \"u1\",\n" +
                "                              \"core\": {\n" +
                "                                \"name\": \"Alice\",\n" +
                "                                \"screen_name\": \"alice\"\n" +
                "                              },\n" +
                "                              \"avatar\": {\n" +
                "                                \"image_url\": \"https://pbs.twimg.com/profile_images/alice.jpg\"\n" +
                "                              }\n" +
                "                            }\n" +
                "                          }\n" +
                "                        },\n" +
                "                        \"details\": {\n" +
                "                          \"full_text\": \"Hello @bob #huntly https://t.co/abc\",\n" +
                "                          \"display_text_range\": [0, 35],\n" +
                "                          \"created_at_ms\": 1776000000000,\n" +
                "                          \"hashtag_entities\": [\n" +
                "                            {\"text\": \"huntly\", \"indices\": [11, 18]}\n" +
                "                          ]\n" +
                "                        },\n" +
                "                        \"counts\": {\n" +
                "                          \"favorite_count\": 42,\n" +
                "                          \"retweet_count\": 7,\n" +
                "                          \"reply_count\": 3,\n" +
                "                          \"quote_count\": 2\n" +
                "                        },\n" +
                "                        \"views\": {\n" +
                "                          \"count\": \"1234\"\n" +
                "                        },\n" +
                "                        \"url_entities\": [\n" +
                "                          {\n" +
                "                            \"url\": \"https://t.co/abc\",\n" +
                "                            \"display_url\": \"huntly.app\",\n" +
                "                            \"expanded_url\": \"https://huntly.app\",\n" +
                "                            \"indices\": [19, 35]\n" +
                "                          }\n" +
                "                        ],\n" +
                "                        \"mention_entities\": [\n" +
                "                          {\n" +
                "                            \"id_str\": \"u2\",\n" +
                "                            \"screen_name\": \"bob\",\n" +
                "                            \"indices\": [6, 10]\n" +
                "                          }\n" +
                "                        ],\n" +
                "                        \"media_entities2\": [\n" +
                "                          {\n" +
                "                            \"id_str\": \"m1\",\n" +
                "                            \"type\": \"video\",\n" +
                "                            \"media_url_https\": \"https://pbs.twimg.com/ext_tw_video_thumb/1/thumb.jpg\",\n" +
                "                            \"indices\": [36, 59],\n" +
                "                            \"original_info\": {\"width\": 1280, \"height\": 720},\n" +
                "                            \"video_info\": {\n" +
                "                              \"duration_millis\": 5000,\n" +
                "                              \"variants\": [\n" +
                "                                {\"bitrate\": 832000, \"content_type\": \"video/mp4\", \"url\": \"https://video.twimg.com/v.mp4\"}\n" +
                "                              ]\n" +
                "                            }\n" +
                "                          }\n" +
                "                        ],\n" +
                "                        \"legacy\": {\n" +
                "                          \"lang\": \"en\",\n" +
                "                          \"entities\": {\n" +
                "                            \"urls\": [{\"expanded_url\": \"https://huntly.app\"}],\n" +
                "                            \"media\": [{\"expanded_url\": \"https://x.com/alice/status/2001/video/1\"}]\n" +
                "                          }\n" +
                "                        },\n" +
                "                        \"quoted_tweet_results\": {\n" +
                "                          \"result\": {\n" +
                "                            \"__typename\": \"TweetWithVisibilityResults\",\n" +
                "                            \"tweet\": {\n" +
                "                              \"rest_id\": \"1999\",\n" +
                "                              \"core\": {\n" +
                "                                \"user_results\": {\n" +
                "                                  \"result\": {\n" +
                "                                    \"rest_id\": \"u2\",\n" +
                "                                    \"core\": {\"name\": \"Bob\", \"screen_name\": \"bob\"},\n" +
                "                                    \"avatar\": {\"image_url\": \"https://pbs.twimg.com/profile_images/bob.jpg\"}\n" +
                "                                  }\n" +
                "                                }\n" +
                "                              },\n" +
                "                              \"details\": {\n" +
                "                                \"full_text\": \"Quoted post text\",\n" +
                "                                \"created_at_ms\": \"1775999000000\"\n" +
                "                              },\n" +
                "                              \"counts\": {\"favorite_count\": 10},\n" +
                "                              \"legacy\": {\"lang\": \"en\"}\n" +
                "                            }\n" +
                "                          }\n" +
                "                        }\n" +
                "                      }\n" +
                "                    }\n" +
                "                  }\n" +
                "                }\n" +
                "              },\n" +
                "              {\n" +
                "                \"entry_id\": \"tombstone-1\",\n" +
                "                \"content\": {\n" +
                "                  \"itemContent\": {\n" +
                "                    \"__typename\": \"TimelineTweet\",\n" +
                "                    \"tweet_results\": {\n" +
                "                      \"result\": {\"__typename\": \"TweetTombstone\"}\n" +
                "                    }\n" +
                "                  }\n" +
                "                }\n" +
                "              }\n" +
                "            ]\n" +
                "          }\n" +
                "        ]\n" +
                "      }\n" +
                "    }\n" +
                "  }\n" +
                "}";

        InterceptTweets interceptTweets = new InterceptTweets();
        interceptTweets.setCategory("timeline");
        interceptTweets.setJsonData(xWebJson);

        TweetParser tweetParser = new TweetParser();
        var pages = tweetParser.tweetsToPages(interceptTweets);

        assertThat(pages).hasSize(2);
        // Reversed order: quoted tweet first, main tweet second
        var quoted = pages.get(0);
        assertThat(quoted.getPage().getPageUniqueId()).isEqualTo("1999");
        assertThat(quoted.getPage().getContentType()).isEqualTo(ContentType.QUOTED_TWEET.getCode());
        assertThat(quoted.getPage().getAuthor()).isEqualTo("Bob");
        assertThat(quoted.getPage().getAuthorScreenName()).isEqualTo("bob");
        assertThat(quoted.getTweetProperties().getCreatedAt()).isEqualTo(Instant.ofEpochMilli(1775999000000L));

        var main = pages.get(1);
        assertThat(main.getPage().getPageUniqueId()).isEqualTo("2001");
        assertThat(main.getPage().getAuthor()).isEqualTo("Alice");
        assertThat(main.getPage().getAuthorScreenName()).isEqualTo("alice");
        assertThat(main.getPage().getUrl()).isEqualTo("https://x.com/alice/status/2001");
        assertThat(main.getPage().getContent()).isEqualTo("Hello @bob #huntly https://t.co/abc");
        assertThat(main.getFavoriteCount()).isEqualTo(42);
        assertThat(main.getTweetProperties().getRetweetCount()).isEqualTo(7);
        assertThat(main.getTweetProperties().getReplyCount()).isEqualTo(3);
        assertThat(main.getTweetProperties().getQuoteCount()).isEqualTo(2);
        assertThat(main.getTweetProperties().getViewCount()).isEqualTo(1234);
        assertThat(main.getTweetProperties().getUserProfileImageUrl()).isEqualTo("https://pbs.twimg.com/profile_images/alice.jpg");
        assertThat(main.getTweetProperties().getCreatedAt()).isEqualTo(Instant.ofEpochMilli(1776000000000L));
        assertThat(main.getTweetProperties().getHashtags()).hasSize(1);
        assertThat(main.getTweetProperties().getHashtags().get(0).getText()).isEqualTo("huntly");
        assertThat(main.getTweetProperties().getUrls()).hasSize(1);
        assertThat(main.getTweetProperties().getUrls().get(0).getExpandedUrl()).isEqualTo("https://huntly.app");
        assertThat(main.getTweetProperties().getUserMentions()).hasSize(1);
        assertThat(main.getTweetProperties().getUserMentions().get(0).getScreenName()).isEqualTo("bob");
        assertThat(main.getTweetProperties().getMedias()).hasSize(1);
        var media = main.getTweetProperties().getMedias().get(0);
        assertThat(media.getType()).isEqualTo("video");
        assertThat(media.getRawSize().getWidth()).isEqualTo(1280);
        assertThat(media.getSmallSize().getWidth()).isEqualTo(680);
        assertThat(media.getVideoInfo().getAspectRatio()).containsExactly(1280, 720);
        assertThat(media.getVideoInfo().getVariants()).hasSize(1);
        assertThat(main.getTweetProperties().getQuotedTweet()).isNotNull();
        assertThat(main.getTweetProperties().getQuotedTweet().getTweetIdStr()).isEqualTo("1999");
    }

    @Test
    void tweetsToPagesSupportsXWebUserTimelineLikesBookmarksAndRetweet() {
        String likesJson = "{\n" +
                "  \"data\": {\n" +
                "    \"user_result_by_rest_id\": {\n" +
                "      \"result\": {\n" +
                "        \"favorites_by_time_timeline_v2\": {\n" +
                "          \"timeline\": {\n" +
                "            \"instructions\": [\n" +
                "              {\n" +
                "                \"__typename\": \"TimelineAddEntries\",\n" +
                "                \"entries\": [\n" +
                "                  {\n" +
                "                    \"content\": {\n" +
                "                      \"itemContent\": {\n" +
                "                        \"__typename\": \"TimelineTweet\",\n" +
                "                        \"tweet_results\": {\n" +
                "                          \"result\": {\n" +
                "                            \"rest_id\": \"3001\",\n" +
                "                            \"core\": {\n" +
                "                              \"user_results\": {\n" +
                "                                \"result\": {\n" +
                "                                  \"rest_id\": \"u10\",\n" +
                "                                  \"core\": {\"name\": \"Retweeter\", \"screen_name\": \"rt_user\"},\n" +
                "                                  \"avatar\": {\"image_url\": \"https://pbs.twimg.com/rt.jpg\"}\n" +
                "                                }\n" +
                "                              }\n" +
                "                            },\n" +
                "                            \"details\": {\n" +
                "                              \"full_text\": \"RT @orig: Original content\",\n" +
                "                              \"created_at_ms\": 1776001000000\n" +
                "                            },\n" +
                "                            \"counts\": {\"favorite_count\": 0},\n" +
                "                            \"legacy\": {\n" +
                "                              \"lang\": \"en\",\n" +
                "                              \"retweeted_status_results\": {\n" +
                "                                \"result\": {\n" +
                "                                  \"rest_id\": \"3000\",\n" +
                "                                  \"core\": {\n" +
                "                                    \"user_results\": {\n" +
                "                                      \"result\": {\n" +
                "                                        \"rest_id\": \"u11\",\n" +
                "                                        \"core\": {\"name\": \"Orig Author\", \"screen_name\": \"orig\"},\n" +
                "                                        \"avatar\": {\"image_url\": \"https://pbs.twimg.com/orig.jpg\"}\n" +
                "                                      }\n" +
                "                                    }\n" +
                "                                  },\n" +
                "                                  \"details\": {\n" +
                "                                    \"full_text\": \"Original content\",\n" +
                "                                    \"created_at_ms\": 1776000500000\n" +
                "                                  },\n" +
                "                                  \"counts\": {\"favorite_count\": 99},\n" +
                "                                  \"legacy\": {\"lang\": \"en\"}\n" +
                "                                }\n" +
                "                              }\n" +
                "                            }\n" +
                "                          }\n" +
                "                        }\n" +
                "                      }\n" +
                "                    }\n" +
                "                  }\n" +
                "                ]\n" +
                "              }\n" +
                "            ]\n" +
                "          }\n" +
                "        }\n" +
                "      }\n" +
                "    }\n" +
                "  }\n" +
                "}";

        InterceptTweets likesTweets = new InterceptTweets();
        likesTweets.setCategory("like");
        likesTweets.setJsonData(likesJson);

        TweetParser parser = new TweetParser();
        var pages = parser.tweetsToPages(likesTweets);
        assertThat(pages).hasSize(1);
        assertThat(pages.get(0).getPage().getAuthor()).isEqualTo("Orig Author");
        assertThat(pages.get(0).getPage().getAuthorScreenName()).isEqualTo("orig");
        assertThat(pages.get(0).getFavoriteCount()).isEqualTo(99);
        assertThat(pages.get(0).getTweetProperties().getRetweetedTweet()).isNotNull();
        assertThat(pages.get(0).getTweetProperties().getRetweetedTweet().getTweetIdStr()).isEqualTo("3000");
    }

    @Test
    void tweetsToPagesSupportsXWebTweetDetailFocalTweetAndDeduplication() {
        String detailJson = "{\n" +
                "  \"data\": {\n" +
                "    \"tweet_result_by_rest_id\": {\n" +
                "      \"result\": {\n" +
                "        \"rest_id\": \"4001\",\n" +
                "        \"core\": {\n" +
                "          \"user_results\": {\n" +
                "            \"result\": {\n" +
                "              \"rest_id\": \"u20\",\n" +
                "              \"core\": {\"name\": \"Focal Author\", \"screen_name\": \"focal\"},\n" +
                "              \"avatar\": {\"image_url\": \"https://pbs.twimg.com/focal.jpg\"}\n" +
                "            }\n" +
                "          }\n" +
                "        },\n" +
                "        \"details\": {\n" +
                "          \"full_text\": \"Focal tweet body\",\n" +
                "          \"created_at_ms\": 1776002000000\n" +
                "        },\n" +
                "        \"counts\": {\"favorite_count\": 15},\n" +
                "        \"legacy\": {\"lang\": \"en\"}\n" +
                "      }\n" +
                "    },\n" +
                "    \"threaded_conversation_with_injections_v2\": {\n" +
                "      \"instructions\": [\n" +
                "        {\n" +
                "          \"__typename\": \"TimelineAddEntries\",\n" +
                "          \"entries\": [\n" +
                "            {\n" +
                "              \"content\": {\n" +
                "                \"__typename\": \"TimelineTimelineModule\",\n" +
                "                \"items\": [\n" +
                "                  {\n" +
                "                    \"item\": {\n" +
                "                      \"itemContent\": {\n" +
                "                        \"__typename\": \"TimelineTweet\",\n" +
                "                        \"tweet_results\": {\n" +
                "                          \"result\": {\n" +
                "                            \"rest_id\": \"4002\",\n" +
                "                            \"core\": {\n" +
                "                              \"user_results\": {\n" +
                "                                \"result\": {\n" +
                "                                  \"rest_id\": \"u21\",\n" +
                "                                  \"core\": {\"name\": \"Reply Author\", \"screen_name\": \"replier\"},\n" +
                "                                  \"avatar\": {\"image_url\": \"https://pbs.twimg.com/reply.jpg\"}\n" +
                "                                }\n" +
                "                              }\n" +
                "                            },\n" +
                "                            \"details\": {\n" +
                "                              \"full_text\": \"Reply tweet body\",\n" +
                "                              \"created_at_ms\": 1776002500000\n" +
                "                            },\n" +
                "                            \"counts\": {\"favorite_count\": 3},\n" +
                "                            \"legacy\": {\"lang\": \"en\"}\n" +
                "                          }\n" +
                "                        }\n" +
                "                      }\n" +
                "                    }\n" +
                "                  }\n" +
                "                ]\n" +
                "              }\n" +
                "            }\n" +
                "          ]\n" +
                "        }\n" +
                "      ]\n" +
                "    }\n" +
                "  }\n" +
                "}";

        InterceptTweets detailTweets = new InterceptTweets();
        detailTweets.setCategory("tweetDetail");
        detailTweets.setJsonData(detailJson);

        TweetParser parser = new TweetParser();
        var pages = parser.tweetsToPages(detailTweets);
        assertThat(pages).hasSize(2);
        assertThat(pages)
                .extracting(p -> p.getPage().getPageUniqueId())
                .containsExactlyInAnyOrder("4001", "4002");
    }

    @Test
    void tweetsToPagesSupportsXWebHistoryBookmarkTimelinesAndSearch() throws JsonProcessingException {
        Map<String, Object> bookmarkEntry = timelineTweetEntry("5001", coreOnlyUser(), false);
        Map<String, Object> bookmarkSearchRoot = map("data", map(
                "search_by_raw_query", map(
                        "bookmarks_search_timeline", map(
                                "timeline", map(
                                        "instructions", List.of(
                                                map("__typename", "TimelineAddEntries", "entries", List.of(bookmarkEntry))
                                        )
                                )
                        )
                )
        ));

        InterceptTweets searchTweets = new InterceptTweets();
        searchTweets.setCategory("bookmark");
        searchTweets.setJsonData(new ObjectMapper().writeValueAsString(bookmarkSearchRoot));

        TweetParser parser = new TweetParser();
        var pages = parser.tweetsToPages(searchTweets);
        assertThat(pages).hasSize(1);
        assertThat(pages.get(0).getPage().getCategory()).isEqualTo("bookmark");
        assertThat(pages.get(0).getPage().getPageUniqueId()).isEqualTo("5001");
        assertThat(pages.get(0).getPage().getAuthorScreenName()).isEqualTo("core_user");
    }

    private String timelineJson(List<Map<String, Object>> entries) throws JsonProcessingException {
        Map<String, Object> root = map("data", map("home", map("home_timeline_urt", map("instructions", List.of(
                map("type", "TimelineAddEntries", "entries", entries)
        )))));
        return new ObjectMapper().writeValueAsString(root);
    }

    private Map<String, Object> timelineTweetEntry(String tweetId, Map<String, Object> userResult, boolean wrapped) {
        Map<String, Object> tweet = tweetResult(tweetId, userResult);
        Map<String, Object> result = wrapped ? map("__typename", "TweetWithVisibilityResults", "tweet", tweet) : tweet;
        return timelineTweetEntryFromResult(tweetId, result);
    }

    private Map<String, Object> timelineTweetEntryWithObjectCard(String tweetId) {
        Map<String, Object> tweet = tweetResult(tweetId, coreOnlyUser());
        tweet.put("card", map(
                "rest_id", "https://t.co/fallback",
                "legacy", map(
                        "name", "summary_large_image",
                        "binding_values", map(
                                "card_url", map("string_value", "https://t.co/card", "type", "STRING"),
                                "title", map("string_value", "Card title", "type", "STRING"),
                                "description", map("string_value", "Card description", "type", "STRING"),
                                "summary_photo_image", map("image_value", map("url", "https://example.com/card.jpg"), "type", "IMAGE"),
                                "domain", map("string_value", "example.com", "type", "STRING")
                        )
                )
        ));
        return timelineTweetEntryFromResult(tweetId, map("__typename", "TweetWithVisibilityResults", "tweet", tweet));
    }

    private Map<String, Object> tweetResult(String tweetId, Map<String, Object> userResult) {
        return map(
                "__typename", "Tweet",
                "rest_id", tweetId,
                "core", map("user_results", map("result", userResult)),
                "views", map("count", "42"),
                "legacy", legacyTweet(tweetId)
        );
    }

    private Map<String, Object> timelineTweetEntryFromResult(String tweetId, Map<String, Object> result) {
        return map(
                "entryId", "tweet-" + tweetId,
                "content", map(
                        "entryType", "TimelineTimelineItem",
                        "itemContent", map(
                                "itemType", "TimelineTweet",
                                "__typename", "TimelineTweet",
                                "tweet_results", map("result", result)
                        )
                )
        );
    }

    private Map<String, Object> legacyTweet(String tweetId) {
        return map(
                "created_at", "Tue May 12 10:20:30 +0000 2026",
                "conversation_id_str", tweetId,
                "display_text_range", List.of(0, 11),
                "entities", map("user_mentions", List.of(), "urls", List.of(), "hashtags", List.of(), "symbols", List.of()),
                "favorite_count", 5,
                "full_text", "hello world",
                "lang", "en",
                "quote_count", 1,
                "reply_count", 2,
                "retweet_count", 3,
                "user_id_str", "123",
                "id_str", tweetId
        );
    }

    private Map<String, Object> coreOnlyUser() {
        return map(
                "__typename", "User",
                "rest_id", "123",
                "core", map("name", "Core User", "screen_name", "core_user"),
                "avatar", map("image_url", "https://example.com/avatar.jpg")
        );
    }

    private Map<String, Object> legacyUserWithoutScreenName() {
        return map(
                "__typename", "User",
                "rest_id", "123",
                "legacy", map("name", "No Screen")
        );
    }

    private Map<String, Object> unavailableTweetEntry() {
        return map(
                "entryId", "tweet-unavailable",
                "content", map(
                        "entryType", "TimelineTimelineItem",
                        "itemContent", map(
                                "itemType", "TimelineTweet",
                                "tweet_results", map("result", map("__typename", "TweetUnavailable"))
                        )
                )
        );
    }

    private Map<String, Object> cursorEntry() {
        return map(
                "entryId", "cursor-bottom",
                "content", map("entryType", "TimelineTimelineCursor", "value", "cursor")
        );
    }

    private Map<String, Object> map(Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < keyValues.length; i += 2) {
            map.put((String) keyValues[i], keyValues[i + 1]);
        }
        return map;
    }
}

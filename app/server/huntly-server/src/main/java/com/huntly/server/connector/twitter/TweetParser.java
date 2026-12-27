package com.huntly.server.connector.twitter;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.collect.Lists;
import com.huntly.interfaces.external.model.ContentType;
import com.huntly.interfaces.external.model.InterceptTweets;
import com.huntly.interfaces.external.model.TweetProperties;
import com.huntly.server.domain.entity.Page;
import com.huntly.server.util.JSONUtils;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.math.NumberUtils;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;

/**
 * @author lcomplete
 */
@Component
public class TweetParser {

    private static final DateTimeFormatter TWITTER_DATE_FORMATTER =
            DateTimeFormatter.ofPattern("EEE MMM dd HH:mm:ss Z yyyy", Locale.ENGLISH);

    private static final int SMALL_MEDIA_MAX_DIMENSION = 680;

    private final ObjectMapper mapper = new ObjectMapper();

    public List<ParsedTweetPage> tweetsToPages(InterceptTweets tweets) {
        List<ParsedTweetPage> parsedPages = Lists.newArrayList();
        if (tweets == null || StringUtils.isBlank(tweets.getJsonData())) {
            return parsedPages;
        }

        try {
            JsonNode root = mapper.readTree(tweets.getJsonData());
            JsonNode data = root.path("data");
            if (!data.isObject()) {
                return parsedPages;
            }

            List<JsonNode> timelines = Lists.newArrayList();
            collectTimelines(data, timelines);

            Set<String> timelineTweetIds = new HashSet<>();
            for (JsonNode timeline : timelines) {
                JsonNode instructions = timeline.path("instructions");
                if (!instructions.isArray()) {
                    continue;
                }
                for (JsonNode ins : instructions) {
                    List<JsonNode> itemContents = extractInstructionItemContents(ins);
                    for (JsonNode itemContent : itemContents) {
                        var itemParsedPages = tweetResultsToParsedPages(tweets.getCategory(), itemContent.path("tweet_results"));
                        for (ParsedTweetPage parsedPage : itemParsedPages) {
                            parsedPages.add(parsedPage);
                            if (StringUtils.isNotBlank(parsedPage.getPage().getPageUniqueId())) {
                                timelineTweetIds.add(parsedPage.getPage().getPageUniqueId());
                            }
                        }
                    }
                }
            }

            // x-web TweetDetail / CachedFocalTweetQuery returns focal tweet at data.tweet_result_by_rest_id
            JsonNode focalTweetResults = data.path("tweet_result_by_rest_id");
            if (focalTweetResults.isObject()) {
                var focalParsedPages = tweetResultsToParsedPages(tweets.getCategory(), focalTweetResults);
                for (ParsedTweetPage parsedPage : focalParsedPages) {
                    String tweetId = parsedPage.getPage().getPageUniqueId();
                    if (StringUtils.isBlank(tweetId) || !timelineTweetIds.contains(tweetId)) {
                        parsedPages.add(parsedPage);
                        if (StringUtils.isNotBlank(tweetId)) {
                            timelineTweetIds.add(tweetId);
                        }
                    }
                }
            }
        } catch (JsonProcessingException e) {
            throw new RuntimeException(e);
        }

        // reverse pages to make sure the latest tweet is the first one
        Collections.reverse(parsedPages);
        return parsedPages;
    }

    private void collectTimelines(JsonNode node, List<JsonNode> timelines) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return;
        }
        if (node.isObject()) {
            JsonNode instructions = node.get("instructions");
            if (instructions != null && instructions.isArray()) {
                timelines.add(node);
                return;
            }
            var fields = node.fields();
            while (fields.hasNext()) {
                collectTimelines(fields.next().getValue(), timelines);
            }
        } else if (node.isArray()) {
            for (JsonNode child : node) {
                collectTimelines(child, timelines);
            }
        }
    }

    private List<JsonNode> extractInstructionItemContents(JsonNode instruction) {
        List<JsonNode> contents = Lists.newArrayList();
        if (instruction == null || !instruction.isObject()) {
            return contents;
        }

        JsonNode entries = instruction.path("entries");
        if (entries.isArray()) {
            for (JsonNode entry : entries) {
                collectEntryItemContents(entry, contents);
            }
            return contents;
        }

        String insType = firstNonBlankText(instruction, "type", "__typename");
        if ("TimelinePinEntry".equals(insType) || "TimelineReplaceEntry".equals(insType) || instruction.path("entry").isObject()) {
            collectEntryItemContents(instruction.path("entry"), contents);
        } else if ("TimelineAddToModule".equals(insType)) {
            JsonNode moduleItems = firstArray(instruction, "module_items", "moduleItems");
            if (moduleItems != null) {
                for (JsonNode moduleItem : moduleItems) {
                    JsonNode itemContent = firstObject(moduleItem.path("item"), "itemContent", "content");
                    if (isTimelineTweet(itemContent)) {
                        contents.add(itemContent);
                    }
                }
            }
        }
        return contents;
    }

    private void collectEntryItemContents(JsonNode entry, List<JsonNode> contents) {
        if (entry == null || !entry.isObject()) {
            return;
        }
        JsonNode content = entry.path("content");
        if (!content.isObject()) {
            return;
        }
        JsonNode items = content.path("items");
        if (items.isArray()) {
            for (JsonNode item : items) {
                JsonNode itemContent = firstObject(item.path("item"), "itemContent", "content");
                if (isTimelineTweet(itemContent)) {
                    contents.add(itemContent);
                }
            }
        } else {
            JsonNode itemContent = firstObject(content, "itemContent", "content");
            if (isTimelineTweet(itemContent)) {
                contents.add(itemContent);
            }
        }
    }

    private boolean isTimelineTweet(JsonNode itemContent) {
        if (itemContent == null || !itemContent.isObject()) {
            return false;
        }
        String type = firstNonBlankText(itemContent, "itemType", "__typename");
        return "TimelineTweet".equals(type) || itemContent.path("tweet_results").isObject();
    }

    private List<ParsedTweetPage> tweetResultsToParsedPages(String category, JsonNode tweetResults) {
        List<ParsedTweetPage> parsedPages = Lists.newArrayList();
        if (tweetResults == null || !tweetResults.isObject()) {
            return parsedPages;
        }

        JsonNode rawResult = tweetResults.path("result");
        JsonNode tweet = unwrapTweetResult(rawResult);
        if (!isValidTweetNode(tweet)) {
            return parsedPages;
        }

        JsonNode views = tweet.path("views");
        JsonNode quotedTweet = findQuotedTweetNode(rawResult, tweet);

        ParsedTweetPage parsedPage = getParsedTweetPageFromDetail(category, tweet, views, quotedTweet, false);
        if (parsedPage != null) {
            parsedPages.add(parsedPage);
        }
        if (quotedTweet != null) {
            ParsedTweetPage quotedParsedPage = getParsedTweetPageFromDetail(category, quotedTweet, quotedTweet.path("views"), null, true);
            if (quotedParsedPage != null) {
                parsedPages.add(quotedParsedPage);
            }
        }
        return parsedPages;
    }

    private JsonNode findQuotedTweetNode(JsonNode rawResult, JsonNode tweet) {
        JsonNode quoted = extractValidTweetFromWrapper(rawResult, "quoted_status_result", "quoted_tweet_results");
        if (quoted == null) {
            quoted = extractValidTweetFromWrapper(tweet, "quoted_status_result", "quoted_tweet_results");
        }
        if (quoted == null) {
            JsonNode retweeted = extractValidTweetFromWrapper(tweet.path("legacy"), "retweeted_status_result", "retweeted_status_results");
            if (retweeted != null) {
                quoted = extractValidTweetFromWrapper(retweeted, "quoted_status_result", "quoted_tweet_results");
            }
        }
        return quoted;
    }

    private JsonNode extractValidTweetFromWrapper(JsonNode parent, String... wrapperFieldNames) {
        if (parent == null || !parent.isObject()) {
            return null;
        }
        for (String fieldName : wrapperFieldNames) {
            JsonNode wrapper = parent.get(fieldName);
            if (wrapper != null && wrapper.isObject()) {
                JsonNode unwrapped = unwrapTweetResult(wrapper.path("result"));
                if (isValidTweetNode(unwrapped)) {
                    return unwrapped;
                }
            }
        }
        return null;
    }

    private JsonNode unwrapTweetResult(JsonNode rawResult) {
        if (rawResult == null || !rawResult.isObject()) {
            return null;
        }
        JsonNode innerTweet = rawResult.get("tweet");
        if (innerTweet != null && innerTweet.isObject()) {
            return innerTweet;
        }
        return rawResult;
    }

    private boolean isValidTweetNode(JsonNode tweet) {
        if (tweet == null || !tweet.isObject()) {
            return false;
        }
        boolean hasTweetData = tweet.path("legacy").isObject() || tweet.path("details").isObject();
        if (!hasTweetData) {
            return false;
        }
        String tweetId = firstNonBlankText(tweet.path("legacy"), "id_str");
        if (StringUtils.isBlank(tweetId)) {
            tweetId = firstNonBlankText(tweet, "rest_id");
        }
        if (StringUtils.isBlank(tweetId)) {
            return false;
        }
        JsonNode userResult = tweet.path("core").path("user_results").path("result");
        return userResult.isObject() && (userResult.path("legacy").isObject() || userResult.path("core").isObject());
    }

    private ParsedTweetPage getParsedTweetPageFromDetail(String category, JsonNode tweetNode, JsonNode views, JsonNode quotedTweet, boolean isFromQuote) {
        TweetProperties tweetProperties = getTweetProperties(tweetNode, views, quotedTweet);
        if (tweetProperties == null) {
            return null;
        }

        TweetProperties realTweet = tweetProperties.getRetweetedTweet() != null ? tweetProperties.getRetweetedTweet() : tweetProperties;

        var page = new Page();
        page.setCategory(category);
        page.setContent(tweetProperties.getFullText());
        page.setUrl(tweetProperties.getUrl());
        page.setAuthor(realTweet.getUserName());
        page.setAuthorScreenName(realTweet.getUserScreeName());
        page.setContentType(isFromQuote ? ContentType.QUOTED_TWEET.getCode() : ContentType.TWEET.getCode());
        page.setLanguage(firstNonBlankText(tweetNode.path("legacy"), "lang"));
        page.setPageUniqueId(tweetProperties.getTweetIdStr());
        page.setConnectedAt(tweetProperties.getCreatedAt());
        page.setVoteScore(calcVoteScore(tweetProperties));

        page.setPageJsonProperties(JSONUtils.toJson(tweetProperties));

        return new ParsedTweetPage(page, tweetProperties);
    }

    private long calcVoteScore(TweetProperties tweetProperties) {
        int retweetCount = ObjectUtils.defaultIfNull(tweetProperties.getRetweetCount(), 0) + ObjectUtils.defaultIfNull(tweetProperties.getQuoteCount(), 0);
        int favoriteCount = ObjectUtils.defaultIfNull(tweetProperties.getFavoriteCount(), 0);
        long tweetMilli = tweetProperties.getCreatedAt() != null ? tweetProperties.getCreatedAt().toEpochMilli() : 0L;
        return (retweetCount * 8L + favoriteCount) * 10000000000L + tweetMilli / 1000L;
    }

    private TweetProperties getTweetProperties(JsonNode tweetNode, JsonNode views, JsonNode quotedTweet) {
        JsonNode legacy = tweetNode.path("legacy");
        JsonNode details = tweetNode.path("details");
        JsonNode counts = tweetNode.path("counts");
        JsonNode userResult = tweetNode.path("core").path("user_results").path("result");
        JsonNode userLegacy = userResult.path("legacy");
        JsonNode userCore = userResult.path("core");
        JsonNode userAvatar = userResult.path("avatar");

        TweetProperties tweetProperties = new TweetProperties();
        String tweetIdStr = firstNonBlankText(legacy, "id_str");
        if (StringUtils.isBlank(tweetIdStr)) {
            tweetIdStr = firstNonBlankText(tweetNode, "rest_id");
        }
        String userIdStr = firstNonBlankText(legacy, "user_id_str");
        if (StringUtils.isBlank(userIdStr)) {
            userIdStr = firstNonBlankText(userResult, "rest_id");
        }
        String userName = firstNonBlankText(userLegacy, "name");
        if (StringUtils.isBlank(userName)) {
            userName = firstNonBlankText(userCore, "name");
        }
        String userScreenName = firstNonBlankText(userLegacy, "screen_name");
        if (StringUtils.isBlank(userScreenName)) {
            userScreenName = firstNonBlankText(userCore, "screen_name");
        }
        String userProfileImageUrl = firstNonBlankText(userLegacy, "profile_image_url_https");
        if (StringUtils.isBlank(userProfileImageUrl)) {
            userProfileImageUrl = firstNonBlankText(userAvatar, "image_url");
        }

        tweetProperties.setUserIdStr(userIdStr);
        tweetProperties.setUserName(userName);
        tweetProperties.setUserScreeName(userScreenName);
        tweetProperties.setUserProfileImageUrl(userProfileImageUrl);
        tweetProperties.setTweetIdStr(tweetIdStr);

        tweetProperties.setQuoteCount(readCount(counts, legacy, "quote_count"));
        tweetProperties.setRetweetCount(readCount(counts, legacy, "retweet_count"));
        tweetProperties.setReplyCount(readCount(counts, legacy, "reply_count"));
        tweetProperties.setFavoriteCount(readCount(counts, legacy, "favorite_count"));

        List<Integer> displayTextRange = readIntList(legacy.path("display_text_range"));
        if (displayTextRange == null) {
            displayTextRange = readIntList(details.path("display_text_range"));
        }
        tweetProperties.setDisplayTextRange(displayTextRange);

        String fullText = firstNonNullText(legacy, "full_text");
        if (fullText == null) {
            fullText = firstNonNullText(details, "full_text");
        }
        tweetProperties.setFullText(fullText != null ? fullText : "");
        tweetProperties.setUrl(buildTweetUrl(tweetProperties.getUserScreeName(), tweetIdStr));
        tweetProperties.setCreatedAt(parseCreatedAt(tweetNode));

        // note tweet
        JsonNode noteEntitySet = null;
        JsonNode noteResult = tweetNode.path("note_tweet").path("note_tweet_results").path("result");
        if (noteResult.isObject() && noteResult.hasNonNull("text")) {
            tweetProperties.setNoteTweet(true);
            tweetProperties.setFullText(noteResult.get("text").asText());
            if (noteResult.path("entity_set").isObject()) {
                noteEntitySet = noteResult.path("entity_set");
            }
        }

        // media
        List<TweetProperties.Media> medias = parseMedias(tweetNode, legacy);
        if (medias != null) {
            tweetProperties.setMedias(medias);
        }

        // hashtags
        JsonNode hashtagsNode = firstNonEmptyArray(
                noteEntitySet != null ? noteEntitySet.path("hashtags") : null,
                details.path("hashtag_entities"),
                legacy.path("entities").path("hashtags")
        );
        if (hashtagsNode != null) {
            List<TweetProperties.Hashtag> hashtags = Lists.newArrayList();
            for (JsonNode hashtag : hashtagsNode) {
                String text = firstNonBlankText(hashtag, "text");
                List<Integer> indices = readIntList(hashtag.path("indices"));
                if (StringUtils.isNotBlank(text) && indices != null && indices.size() >= 2) {
                    var tweetHashtag = new TweetProperties.Hashtag();
                    tweetHashtag.setText(text);
                    tweetHashtag.setIndices(indices);
                    hashtags.add(tweetHashtag);
                }
            }
            if (!hashtags.isEmpty()) {
                tweetProperties.setHashtags(hashtags);
            }
        }

        // urls (x-web legacy.entities.urls only has expanded_url without indices, so prefer url_entities)
        JsonNode urlsNode = firstNonEmptyArray(
                noteEntitySet != null ? noteEntitySet.path("urls") : null,
                tweetNode.path("url_entities"),
                legacy.path("entities").path("urls")
        );
        String firstExpandedUrl = null;
        if (urlsNode != null) {
            List<TweetProperties.UrlEntity> urls = Lists.newArrayList();
            for (JsonNode url : urlsNode) {
                String expandedUrl = firstNonBlankText(url, "expanded_url");
                if (firstExpandedUrl == null && StringUtils.isNotBlank(expandedUrl)) {
                    firstExpandedUrl = expandedUrl;
                }
                List<Integer> indices = readIntList(url.path("indices"));
                if (indices != null && indices.size() >= 2) {
                    var tweetUrl = new TweetProperties.UrlEntity();
                    tweetUrl.setUrl(firstNonBlankText(url, "url"));
                    tweetUrl.setDisplayUrl(firstNonBlankText(url, "display_url"));
                    tweetUrl.setExpandedUrl(expandedUrl);
                    tweetUrl.setIndices(indices);
                    urls.add(tweetUrl);
                }
            }
            if (!urls.isEmpty()) {
                tweetProperties.setUrls(urls);
            }
        }
        if (firstExpandedUrl == null) {
            JsonNode legacyUrls = legacy.path("entities").path("urls");
            if (legacyUrls.isArray() && !legacyUrls.isEmpty()) {
                firstExpandedUrl = firstNonBlankText(legacyUrls.get(0), "expanded_url");
            }
        }

        // user_mentions
        JsonNode mentionsNode = firstNonEmptyArray(
                noteEntitySet != null ? noteEntitySet.path("user_mentions") : null,
                tweetNode.path("mention_entities"),
                legacy.path("entities").path("user_mentions")
        );
        if (mentionsNode != null) {
            List<TweetProperties.UserMention> userMentions = Lists.newArrayList();
            for (JsonNode userMention : mentionsNode) {
                String screenName = firstNonBlankText(userMention, "screen_name");
                List<Integer> indices = readIntList(userMention.path("indices"));
                if (StringUtils.isNotBlank(screenName) && indices != null && indices.size() >= 2) {
                    var tweetUserMention = new TweetProperties.UserMention();
                    tweetUserMention.setScreenName(screenName);
                    tweetUserMention.setName(firstNonBlankText(userMention, "name"));
                    tweetUserMention.setIdStr(firstNonBlankText(userMention, "id_str"));
                    tweetUserMention.setIndices(indices);
                    userMentions.add(tweetUserMention);
                }
            }
            if (!userMentions.isEmpty()) {
                tweetProperties.setUserMentions(userMentions);
            }
        }

        // link card
        JsonNode rawCard = tweetNode.path("card");
        if (rawCard.isObject()) {
            var card = parseTweetCard(rawCard);
            if (StringUtils.isNotBlank(firstExpandedUrl)) {
                card.setUrl(firstExpandedUrl);
            }
            tweetProperties.setCard(card);
        }

        // views
        if (views != null && views.isObject() && views.hasNonNull("count")) {
            tweetProperties.setViewCount(NumberUtils.toInt(views.get("count").asText()));
        }

        // quoted tweet
        if (quotedTweet != null && isValidTweetNode(quotedTweet)) {
            tweetProperties.setQuotedTweet(getTweetProperties(quotedTweet, quotedTweet.path("views"), null));
        }

        // retweeted tweet
        JsonNode retweetedNode = extractValidTweetFromWrapper(legacy, "retweeted_status_result", "retweeted_status_results");
        if (retweetedNode != null) {
            JsonNode retweetedQuoted = extractValidTweetFromWrapper(retweetedNode, "quoted_status_result", "quoted_tweet_results");
            tweetProperties.setRetweetedTweet(getTweetProperties(retweetedNode, retweetedNode.path("views"), retweetedQuoted));
        }

        return tweetProperties;
    }

    private TweetProperties.Card parseTweetCard(JsonNode rawCard) {
        var card = new TweetProperties.Card();
        card.setUrl(firstNonBlankText(rawCard, "rest_id"));
        JsonNode cardLegacy = rawCard.path("legacy");
        if (!cardLegacy.isObject()) {
            return card;
        }
        card.setType(firstNonBlankText(cardLegacy, "name"));
        JsonNode bindingValues = cardLegacy.get("binding_values");
        if (bindingValues == null || bindingValues.isNull()) {
            return card;
        }
        if (bindingValues.isObject()) {
            bindingValues.fields().forEachRemaining(entry -> setCardBindingValue(card, entry.getKey(), entry.getValue()));
        } else if (bindingValues.isArray()) {
            for (JsonNode bindingValue : bindingValues) {
                if (bindingValue == null || bindingValue.isNull()) {
                    continue;
                }
                setCardBindingValue(card, firstNonBlankText(bindingValue, "key"), bindingValue.get("value"));
            }
        }
        return card;
    }

    private void setCardBindingValue(TweetProperties.Card card, String key, JsonNode valueNode) {
        if (StringUtils.isBlank(key) || valueNode == null || valueNode.isNull()) {
            return;
        }
        if ("card_url".equals(key)) {
            card.setUrl(getCardStringValue(valueNode));
        } else if ("title".equals(key)) {
            card.setTitle(getCardStringValue(valueNode));
        } else if ("description".equals(key)) {
            card.setDescription(getCardStringValue(valueNode));
        } else if ("summary_photo_image".equals(key)) {
            card.setImageUrl(getCardImageUrl(valueNode));
        } else if ("domain".equals(key)) {
            card.setDomain(getCardStringValue(valueNode));
        } else if ("thumbnail_image".equals(key)) {
            card.setThumbnailImageUrl(getCardImageUrl(valueNode));
        }
    }

    private String getCardStringValue(JsonNode valueNode) {
        if (valueNode == null || valueNode.isNull()) {
            return null;
        }
        JsonNode stringValue = valueNode.get("string_value");
        if (stringValue != null && !stringValue.isNull()) {
            return stringValue.asText();
        }
        return valueNode.isTextual() ? valueNode.asText() : null;
    }

    private String getCardImageUrl(JsonNode valueNode) {
        if (valueNode == null || valueNode.isNull()) {
            return null;
        }
        JsonNode imageValue = valueNode.get("image_value");
        if (imageValue != null && imageValue.isObject()) {
            return firstNonBlankText(imageValue, "url");
        }
        return firstNonBlankText(valueNode, "url");
    }

    private String buildTweetUrl(String screenName, String tweetId) {
        if (StringUtils.isBlank(tweetId)) {
            return null;
        }
        if (StringUtils.isBlank(screenName)) {
            return "https://x.com/i/web/status/" + tweetId;
        }
        return "https://x.com/" + screenName + "/status/" + tweetId;
    }

    private List<TweetProperties.Media> parseMedias(JsonNode tweetNode, JsonNode legacy) {
        JsonNode legacyMedia = legacy.path("entities").path("media");
        boolean useLegacyMedia = hasMediaUrl(legacyMedia);
        JsonNode mediaArray = useLegacyMedia ? legacyMedia : tweetNode.path("media_entities2");
        if (!mediaArray.isArray() || mediaArray.isEmpty()) {
            return null;
        }

        JsonNode extendedMediaArray = useLegacyMedia ? legacy.path("extended_entities").path("media") : null;
        List<TweetProperties.Media> medias = Lists.newArrayList();
        for (JsonNode media : mediaArray) {
            String mediaUrlHttps = firstNonBlankText(media, "media_url_https");
            if (StringUtils.isBlank(mediaUrlHttps)) {
                continue;
            }
            var tweetMedia = new TweetProperties.Media();
            tweetMedia.setMediaUrl(mediaUrlHttps);
            tweetMedia.setSmallMediaUrl(getTweetSmallMediaUrl(mediaUrlHttps));
            tweetMedia.setType(firstNonBlankText(media, "type"));

            int rawWidth = media.path("original_info").path("width").asInt(0);
            int rawHeight = media.path("original_info").path("height").asInt(0);
            tweetMedia.setRawSize(new TweetProperties.Size(rawWidth, rawHeight));

            JsonNode smallSizeNode = media.path("sizes").path("small");
            if (smallSizeNode.isObject() && (smallSizeNode.has("w") || smallSizeNode.has("h"))) {
                tweetMedia.setSmallSize(new TweetProperties.Size(smallSizeNode.path("w").asInt(0), smallSizeNode.path("h").asInt(0)));
            } else {
                tweetMedia.setSmallSize(deriveSmallSize(rawWidth, rawHeight));
            }

            tweetMedia.setIndices(readIntList(media.path("indices")));

            JsonNode videoSource = media;
            if (extendedMediaArray != null && extendedMediaArray.isArray()) {
                String mediaIdStr = firstNonBlankText(media, "id_str");
                for (JsonNode extendedMedia : extendedMediaArray) {
                    if (StringUtils.isNotBlank(mediaIdStr) && mediaIdStr.equals(firstNonBlankText(extendedMedia, "id_str"))) {
                        tweetMedia.setType(firstNonBlankText(extendedMedia, "type"));
                        videoSource = extendedMedia;
                        break;
                    }
                }
            }

            JsonNode videoInfoNode = videoSource.path("video_info");
            if (videoInfoNode.isObject()) {
                var videoInfo = new TweetProperties.VideoInfo();
                List<Integer> aspectRatio = readIntList(videoInfoNode.path("aspect_ratio"));
                if (aspectRatio == null || aspectRatio.size() < 2) {
                    aspectRatio = (rawWidth > 0 && rawHeight > 0)
                            ? Lists.newArrayList(rawWidth, rawHeight)
                            : Lists.newArrayList(16, 9);
                }
                videoInfo.setAspectRatio(aspectRatio);
                videoInfo.setDurationMillis(videoInfoNode.path("duration_millis").asInt(0));

                List<TweetProperties.Variant> variants = Lists.newArrayList();
                JsonNode variantsNode = videoInfoNode.path("variants");
                if (variantsNode.isArray()) {
                    for (JsonNode variant : variantsNode) {
                        String variantUrl = firstNonBlankText(variant, "url");
                        if (StringUtils.isBlank(variantUrl)) {
                            continue;
                        }
                        var videoVariant = new TweetProperties.Variant();
                        videoVariant.setBitrate(variant.path("bitrate").asInt(0));
                        videoVariant.setContentType(firstNonBlankText(variant, "content_type"));
                        videoVariant.setUrl(variantUrl);
                        variants.add(videoVariant);
                    }
                }
                videoInfo.setVariants(variants);
                tweetMedia.setVideoInfo(videoInfo);

                List<Integer> videoIndices = readIntList(videoSource.path("indices"));
                if (videoIndices != null) {
                    tweetMedia.setIndices(videoIndices);
                }
            }

            medias.add(tweetMedia);
        }

        return medias.isEmpty() ? null : medias;
    }

    private boolean hasMediaUrl(JsonNode mediaArray) {
        if (mediaArray == null || !mediaArray.isArray()) {
            return false;
        }
        for (JsonNode media : mediaArray) {
            if (StringUtils.isNotBlank(firstNonBlankText(media, "media_url_https"))) {
                return true;
            }
        }
        return false;
    }

    private TweetProperties.Size deriveSmallSize(int rawWidth, int rawHeight) {
        if (rawWidth <= 0 || rawHeight <= 0) {
            return new TweetProperties.Size(rawWidth, rawHeight);
        }
        int maxDim = Math.max(rawWidth, rawHeight);
        if (maxDim <= SMALL_MEDIA_MAX_DIMENSION) {
            return new TweetProperties.Size(rawWidth, rawHeight);
        }
        double scale = (double) SMALL_MEDIA_MAX_DIMENSION / maxDim;
        return new TweetProperties.Size(
                (int) Math.round(rawWidth * scale),
                (int) Math.round(rawHeight * scale)
        );
    }

    private Instant parseCreatedAt(JsonNode tweetNode) {
        String legacyCreatedAt = firstNonBlankText(tweetNode.path("legacy"), "created_at");
        if (StringUtils.isNotBlank(legacyCreatedAt)) {
            try {
                return ZonedDateTime.parse(legacyCreatedAt, TWITTER_DATE_FORMATTER).toInstant();
            } catch (DateTimeParseException ignored) {
                // fall through to created_at_ms
            }
        }
        JsonNode createdAtMsNode = tweetNode.path("details").get("created_at_ms");
        if (createdAtMsNode != null && !createdAtMsNode.isNull()) {
            if (createdAtMsNode.isNumber()) {
                return Instant.ofEpochMilli(createdAtMsNode.asLong());
            }
            if (createdAtMsNode.isTextual()) {
                String text = createdAtMsNode.asText().trim();
                if (NumberUtils.isCreatable(text)) {
                    return Instant.ofEpochMilli(Long.parseLong(text));
                }
            }
        }
        return null;
    }

    private int readCount(JsonNode counts, JsonNode legacy, String fieldName) {
        if (counts != null && counts.hasNonNull(fieldName)) {
            return counts.get(fieldName).asInt(0);
        }
        if (legacy != null && legacy.hasNonNull(fieldName)) {
            return legacy.get(fieldName).asInt(0);
        }
        return 0;
    }

    private List<Integer> readIntList(JsonNode arrayNode) {
        if (arrayNode == null || !arrayNode.isArray()) {
            return null;
        }
        List<Integer> list = Lists.newArrayListWithCapacity(arrayNode.size());
        for (JsonNode item : arrayNode) {
            if (item.isNumber()) {
                list.add(item.asInt());
            }
        }
        return list;
    }

    private JsonNode firstObject(JsonNode parent, String... fieldNames) {
        if (parent == null || !parent.isObject()) {
            return null;
        }
        for (String fieldName : fieldNames) {
            JsonNode child = parent.get(fieldName);
            if (child != null && child.isObject()) {
                return child;
            }
        }
        return null;
    }

    private JsonNode firstArray(JsonNode parent, String... fieldNames) {
        if (parent == null || !parent.isObject()) {
            return null;
        }
        for (String fieldName : fieldNames) {
            JsonNode child = parent.get(fieldName);
            if (child != null && child.isArray()) {
                return child;
            }
        }
        return null;
    }

    private JsonNode firstNonEmptyArray(JsonNode... candidates) {
        for (JsonNode candidate : candidates) {
            if (candidate != null && candidate.isArray() && !candidate.isEmpty()) {
                return candidate;
            }
        }
        return null;
    }

    private String firstNonBlankText(JsonNode parent, String... fieldNames) {
        if (parent == null || !parent.isObject()) {
            return null;
        }
        for (String fieldName : fieldNames) {
            JsonNode child = parent.get(fieldName);
            if (child != null && child.isTextual()) {
                String value = child.asText();
                if (StringUtils.isNotBlank(value)) {
                    return value;
                }
            }
        }
        return null;
    }

    private String firstNonNullText(JsonNode parent, String... fieldNames) {
        if (parent == null || !parent.isObject()) {
            return null;
        }
        for (String fieldName : fieldNames) {
            JsonNode child = parent.get(fieldName);
            if (child != null && child.isTextual()) {
                return child.asText();
            }
        }
        return null;
    }

    private String getTweetSmallMediaUrl(String mediaUrlHttps) {
        if (StringUtils.isBlank(mediaUrlHttps)) {
            return mediaUrlHttps;
        }
        String smallMediaUrl = mediaUrlHttps;
        int dotIndex = mediaUrlHttps.lastIndexOf(".");
        if (dotIndex > 0 && dotIndex < mediaUrlHttps.length() - 1) {
            String format = mediaUrlHttps.substring(dotIndex);
            if (StringUtils.isNotEmpty(format)) {
                smallMediaUrl = mediaUrlHttps.substring(0, dotIndex) + "?format=" + format.substring(1) + "&name=small";
            }
        }
        return smallMediaUrl;
    }
}

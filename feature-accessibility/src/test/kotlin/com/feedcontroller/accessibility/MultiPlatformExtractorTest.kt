package com.feedcontroller.accessibility

import com.feedcontroller.core.model.FeedPlatform
import com.feedcontroller.core.model.ScreenContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MultiPlatformExtractorTest {

    private val registry = PlatformExtractorRegistry()

    @Test
    fun `registry routes Instagram Facebook and YouTube packages and rejects browsers`() {
        assertEquals(FeedPlatform.INSTAGRAM_REELS, registry.forPackage("com.instagram.android")?.platform)
        assertEquals(FeedPlatform.FACEBOOK_REELS, registry.forPackage("com.facebook.katana")?.platform)
        assertEquals(FeedPlatform.FACEBOOK_REELS, registry.forPackage("com.facebook.lite")?.platform)
        assertEquals(FeedPlatform.YOUTUBE_SHORTS, registry.forPackage("com.google.android.youtube")?.platform)
        assertNull(registry.forPackage("com.android.chrome"))
    }

    @Test
    fun `extracts Facebook Reels caption hashtags and creator while excluding Messenger`() {
        val fbExtractor = FacebookReelsExtractor()

        val fbReelTree = NodeSnapshot(
            className = "android.widget.FrameLayout",
            viewIdResourceName = "com.facebook.katana:id/fb_shorts_viewer",
            text = null,
            contentDescription = null,
            children = listOf(
                NodeSnapshot(
                    className = "android.widget.TextView",
                    viewIdResourceName = "com.facebook.katana:id/author_name",
                    text = "Science Daily",
                    contentDescription = null,
                ),
                NodeSnapshot(
                    className = "android.widget.TextView",
                    viewIdResourceName = "com.facebook.katana:id/reels_caption",
                    text = "How black holes bend spacetime #science #physics",
                    contentDescription = null,
                ),
            ),
        )

        val reelResult = fbExtractor.extract(fbReelTree)
        assertEquals(FeedPlatform.FACEBOOK_REELS, reelResult.metadata.platform)
        assertEquals(ScreenContext.REELS_FEED, reelResult.metadata.screenContext)
        assertEquals("@sciencedaily", reelResult.metadata.creatorHandle)
        assertEquals(listOf("#science", "#physics"), reelResult.metadata.hashtags)

        val messengerTree = NodeSnapshot(
            className = "android.widget.FrameLayout",
            viewIdResourceName = "com.facebook.katana:id/messenger_inbox",
            text = null,
            contentDescription = null,
            children = listOf(
                NodeSnapshot(
                    className = "android.widget.TextView",
                    viewIdResourceName = "com.facebook.katana:id/chat_message",
                    text = "Private family chat message",
                    contentDescription = null,
                ),
            ),
        )

        val dmResult = fbExtractor.extract(messengerTree)
        assertEquals(ScreenContext.DIRECT_MESSAGES, dmResult.metadata.screenContext)
        assertNull(dmResult.metadata.captionText)
    }

    @Test
    fun `extracts YouTube Shorts title channel and hashtags while excluding comments`() {
        val ytExtractor = YouTubeShortsExtractor()

        val shortsTree = NodeSnapshot(
            className = "android.widget.FrameLayout",
            viewIdResourceName = "com.google.android.youtube:id/reel_player_page_container",
            text = null,
            contentDescription = null,
            children = listOf(
                NodeSnapshot(
                    className = "android.widget.TextView",
                    viewIdResourceName = "com.google.android.youtube:id/reel_channel_bar_title",
                    text = "@fireship",
                    contentDescription = null,
                ),
                NodeSnapshot(
                    className = "android.widget.TextView",
                    viewIdResourceName = "com.google.android.youtube:id/reel_main_title",
                    text = "Rust in 100 Seconds #programming #rust #tech",
                    contentDescription = null,
                ),
            ),
        )

        val result = ytExtractor.extract(shortsTree)
        assertEquals(FeedPlatform.YOUTUBE_SHORTS, result.metadata.platform)
        assertEquals(ScreenContext.REELS_FEED, result.metadata.screenContext)
        assertEquals("@fireship", result.metadata.creatorHandle)
        assertTrue(result.metadata.captionText!!.contains("Rust in 100 Seconds"))
        assertEquals(listOf("#programming", "#rust", "#tech"), result.metadata.hashtags)

        val commentsTree = NodeSnapshot(
            className = "android.widget.FrameLayout",
            viewIdResourceName = "com.google.android.youtube:id/reel_player_page_container",
            text = null,
            contentDescription = null,
            children = listOf(
                NodeSnapshot(
                    className = "android.widget.TextView",
                    viewIdResourceName = "com.google.android.youtube:id/comments_header",
                    text = "Comments",
                    contentDescription = null,
                ),
            ),
        )

        val commentsResult = ytExtractor.extract(commentsTree)
        assertEquals(ScreenContext.COMMENTS_SHEET, commentsResult.metadata.screenContext)
        assertNull(commentsResult.metadata.captionText)
    }
}

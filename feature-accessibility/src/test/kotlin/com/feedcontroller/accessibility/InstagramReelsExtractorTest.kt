package com.feedcontroller.accessibility

import com.feedcontroller.core.model.ScreenContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InstagramReelsExtractorTest {

    private val extractor = InstagramReelsExtractor()

    @Test
    fun `extracts creator caption hashtags and audio from Instagram Reels tree`() {
        val reelsTree = NodeSnapshot(
            className = "android.widget.FrameLayout",
            viewIdResourceName = "com.instagram.android:id/clips_viewer_view_pager",
            text = null,
            contentDescription = null,
            children = listOf(
                NodeSnapshot(
                    className = "android.widget.TextView",
                    viewIdResourceName = "com.instagram.android:id/clips_author_username",
                    text = "kotlin_dev",
                    contentDescription = null,
                ),
                NodeSnapshot(
                    className = "android.widget.TextView",
                    viewIdResourceName = "com.instagram.android:id/clips_caption_text",
                    text = "Building clean Android architecture with Jetpack Compose #Kotlin #AndroidDev #Programming",
                    contentDescription = null,
                ),
                NodeSnapshot(
                    className = "android.widget.TextView",
                    viewIdResourceName = "com.instagram.android:id/clips_audio_title",
                    text = "Original audio - kotlin_dev",
                    contentDescription = null,
                ),
            ),
        )

        val result = extractor.extract(reelsTree, extractionTimeMs = 12L)

        assertEquals(ScreenContext.REELS_FEED, result.metadata.screenContext)
        assertEquals("@kotlin_dev", result.metadata.creatorHandle)
        assertTrue(result.metadata.captionText!!.contains("Jetpack Compose"))
        assertEquals(listOf("#kotlin", "#androiddev", "#programming"), result.metadata.hashtags)
        assertEquals("Original audio - kotlin_dev", result.metadata.audioLabel)
        assertFalse(result.metadata.isCaptionTruncated)

        val snapshot = result.toDiagnosticSnapshot(id = 1L)
        assertTrue(snapshot.captionDetected)
        assertEquals(3, snapshot.hashtagCount)
        assertTrue(snapshot.creatorDetected)
    }

    @Test
    fun `detects truncated caption ending with ellipsis or more`() {
        val tree = NodeSnapshot(
            className = "android.widget.FrameLayout",
            viewIdResourceName = "com.instagram.android:id/clips_root",
            text = null,
            contentDescription = null,
            children = listOf(
                NodeSnapshot(
                    className = "android.widget.TextView",
                    viewIdResourceName = "com.instagram.android:id/clips_caption",
                    text = "Deep dive into distributed systems and consensus algorithms... more",
                    contentDescription = null,
                ),
            ),
        )

        val result = extractor.extract(tree)

        assertEquals(ScreenContext.REELS_FEED, result.metadata.screenContext)
        assertTrue(result.metadata.isCaptionTruncated)
    }

    @Test
    fun `direct messages screen strips all text and returns DIRECT_MESSAGES context`() {
        val dmTree = NodeSnapshot(
            className = "android.widget.FrameLayout",
            viewIdResourceName = "com.instagram.android:id/direct_thread_container",
            text = null,
            contentDescription = null,
            children = listOf(
                NodeSnapshot(
                    className = "android.widget.TextView",
                    viewIdResourceName = "com.instagram.android:id/message_list_item",
                    text = "Hey, my secret private message #private",
                    contentDescription = null,
                ),
            ),
        )

        val result = extractor.extract(dmTree)

        assertEquals(ScreenContext.DIRECT_MESSAGES, result.metadata.screenContext)
        assertNull(result.metadata.captionText)
        assertNull(result.metadata.creatorHandle)
        assertTrue(result.metadata.hashtags.isEmpty())
    }

    @Test
    fun `never extracts text from EditText or password nodes even inside Reels`() {
        val treeWithSensitiveNodes = NodeSnapshot(
            className = "android.widget.FrameLayout",
            viewIdResourceName = "com.instagram.android:id/clips_container",
            text = null,
            contentDescription = null,
            children = listOf(
                NodeSnapshot(
                    className = "android.widget.EditText",
                    viewIdResourceName = "com.instagram.android:id/caption_input",
                    text = "Typed private draft #secret",
                    contentDescription = null,
                    isEditable = true,
                ),
                NodeSnapshot(
                    className = "android.widget.TextView",
                    viewIdResourceName = "com.instagram.android:id/password_field",
                    text = "SuperSecretPassword123!",
                    contentDescription = null,
                    isPassword = true,
                ),
            ),
        )

        val result = extractor.extract(treeWithSensitiveNodes)

        assertEquals(ScreenContext.REELS_FEED, result.metadata.screenContext)
        assertNull(result.metadata.captionText)
        assertTrue(result.metadata.hashtags.isEmpty())
    }

    @Test
    fun `comments sheet is detected and excluded from Reels extraction`() {
        val commentsTree = NodeSnapshot(
            className = "android.widget.FrameLayout",
            viewIdResourceName = "com.instagram.android:id/clips_container",
            text = null,
            contentDescription = null,
            children = listOf(
                NodeSnapshot(
                    className = "android.widget.TextView",
                    viewIdResourceName = "com.instagram.android:id/comments_header",
                    text = "Comments",
                    contentDescription = null,
                ),
                NodeSnapshot(
                    className = "android.widget.TextView",
                    viewIdResourceName = "com.instagram.android:id/comment_text",
                    text = "Great video on science and physics!",
                    contentDescription = null,
                ),
            ),
        )

        val result = extractor.extract(commentsTree)

        assertEquals(ScreenContext.COMMENTS_SHEET, result.metadata.screenContext)
        assertNull(result.metadata.captionText)
    }
}

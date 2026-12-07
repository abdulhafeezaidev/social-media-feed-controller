package com.feedcontroller.classifier

import com.feedcontroller.core.model.ContentCategory
import com.feedcontroller.core.model.FilterDecisionType
import com.feedcontroller.core.model.FilterStrictness
import com.feedcontroller.core.model.ReelMetadata
import com.feedcontroller.core.model.ScreenContext
import com.feedcontroller.core.model.UserFilterPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterPolicyEngineTest {

    private val classifier = LocalTopicClassifier()
    private val engine = FilterPolicyEngine(classifier)

    private fun reel(
        caption: String? = null,
        hashtags: List<String> = emptyList(),
        creator: String? = "@creator",
        context: ScreenContext = ScreenContext.REELS_FEED,
    ) = ReelMetadata(
        creatorHandle = creator,
        captionText = caption,
        hashtags = hashtags,
        audioLabel = null,
        isCaptionTruncated = false,
        screenContext = context,
        extractionTimeMs = 5L,
        capturedAtEpochMs = 1_000L,
    )

    @Test
    fun `classifies programming reel with hashtags and allows when selected`() {
        val prefs = UserFilterPreferences(
            selectedCategories = setOf(ContentCategory.PROGRAMMING, ContentCategory.TECHNOLOGY),
            strictness = FilterStrictness.BALANCED,
        )
        val decision = engine.evaluate(
            reel(
                caption = "Clean architecture in Kotlin and Jetpack Compose",
                hashtags = listOf("#kotlin", "#androiddev", "#programming"),
            ),
            prefs,
        )

        assertEquals(FilterDecisionType.ALLOW, decision.type)
        assertEquals(ContentCategory.PROGRAMMING, decision.classification?.topCategory)
        assertTrue((decision.classification?.confidence ?: 0.0) >= 0.6)
    }

    @Test
    fun `nudges entertainment meme reel when user wants science and programming`() {
        val prefs = UserFilterPreferences(
            selectedCategories = setOf(ContentCategory.SCIENCE, ContentCategory.PROGRAMMING),
            strictness = FilterStrictness.BALANCED,
        )
        val decision = engine.evaluate(
            reel(
                caption = "Wait for it lmao funniest prank comedy skit",
                hashtags = listOf("#meme", "#funny", "#prank"),
            ),
            prefs,
        )

        assertEquals(FilterDecisionType.NUDGE_OFF_TOPIC, decision.type)
        assertEquals(ContentCategory.MEMES_COMEDY, decision.classification?.topCategory)
    }

    @Test
    fun `generic viral hashtags and POV never cause false skips in balanced mode`() {
        val prefs = UserFilterPreferences(
            selectedCategories = setOf(ContentCategory.TECHNOLOGY, ContentCategory.PROGRAMMING),
            strictness = FilterStrictness.BALANCED,
        )
        val decision = engine.evaluate(
            reel(
                caption = "POV: Wait for it! Something interesting happens",
                hashtags = listOf("#viral", "#trending", "#fyp", "#shorts", "#reels"),
            ),
            prefs,
        )

        assertEquals(FilterDecisionType.ALLOW, decision.type)
        assertEquals(null, decision.classification?.topCategory)
    }

    @Test
    fun `funny programming video gets benefit of the doubt when programming is selected`() {
        val prefs = UserFilterPreferences(
            selectedCategories = setOf(ContentCategory.PROGRAMMING),
            strictness = FilterStrictness.BALANCED,
        )
        val decision = engine.evaluate(
            reel(
                caption = "Funny debugging meme when Kotlin code compiles on first try",
                hashtags = listOf("#meme", "#kotlin"),
            ),
            prefs,
        )

        assertEquals(FilterDecisionType.ALLOW, decision.type)
    }

    @Test
    fun `trusted creator overrides empty caption even in strict mode`() {
        val prefs = UserFilterPreferences(
            selectedCategories = setOf(ContentCategory.TECHNOLOGY),
            strictness = FilterStrictness.STRICT,
            allowlistedCreators = setOf("@android_official"),
        )
        val decision = engine.evaluate(
            reel(caption = null, hashtags = emptyList(), creator = "Android_Official"),
            prefs,
        )

        assertEquals(FilterDecisionType.ALLOW, decision.type)
        assertTrue(decision.isCreatorRuleApplied)
    }

    @Test
    fun `muted creator triggers nudge even if caption matches preferred topic`() {
        val prefs = UserFilterPreferences(
            selectedCategories = setOf(ContentCategory.PROGRAMMING),
            blocklistedCreators = setOf("@spam_dev"),
        )
        val decision = engine.evaluate(
            reel(caption = "Kotlin tutorial #programming", creator = "@spam_dev"),
            prefs,
        )

        assertEquals(FilterDecisionType.NUDGE_OFF_TOPIC, decision.type)
        assertTrue(decision.isCreatorRuleApplied)
    }

    @Test
    fun `strict mode nudges empty caption while balanced mode allows it`() {
        val emptyReel = reel(caption = "Check this out", hashtags = emptyList())

        val balancedDecision = engine.evaluate(
            emptyReel,
            UserFilterPreferences(strictness = FilterStrictness.BALANCED),
        )
        val strictDecision = engine.evaluate(
            emptyReel,
            UserFilterPreferences(strictness = FilterStrictness.STRICT),
        )

        assertEquals(FilterDecisionType.ALLOW, balancedDecision.type)
        assertEquals(FilterDecisionType.NUDGE_OFF_TOPIC, strictDecision.type)
    }

    @Test
    fun `custom block keyword triggers nudge and non-reel screens are ignored`() {
        val prefs = UserFilterPreferences(
            customBlockKeywords = setOf("crypto giveaway"),
        )
        val blocked = engine.evaluate(
            reel(caption = "Huge crypto giveaway drop! #tech"),
            prefs,
        )
        val dmIgnored = engine.evaluate(
            reel(caption = "Private chat", context = ScreenContext.DIRECT_MESSAGES),
            prefs,
        )

        assertEquals(FilterDecisionType.NUDGE_OFF_TOPIC, blocked.type)
        assertEquals(FilterDecisionType.IGNORE_NON_REEL, dmIgnored.type)
    }
}

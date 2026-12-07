package com.feedcontroller.data

import android.util.Xml
import com.feedcontroller.core.model.MasteryChannel
import com.feedcontroller.core.model.MasteryTrack
import com.feedcontroller.core.model.MasteryVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Fetches curated, high-signal video streams from YouTube's official Atom XML feeds.
 * Hardened: bounded 512KB response cap, XML TEXT chunk buffering (handles &amp;/&#39;),
 * strict videoId validation, and coroutine cancellation awareness.
 */
class YouTubeAtomFeedFetcher {

    suspend fun fetchTrackVideos(track: MasteryTrack): List<MasteryVideo> = withContext(Dispatchers.IO) {
        coroutineScope {
            track.channels.map { channel ->
                async {
                    ensureActive()
                    fetchChannelFeed(track, channel)
                }
            }.awaitAll().flatten()
        }
    }

    private fun fetchChannelFeed(track: MasteryTrack, channel: MasteryChannel): List<MasteryVideo> {
        val feedUrl = "https://www.youtube.com/feeds/videos.xml?channel_id=${channel.channelId}"
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(feedUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6_000
                readTimeout = 6_000
                setRequestProperty("User-Agent", "FocusFeed/2.0 (Android)")
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                connection.errorStream?.close()
                emptyList()
            } else {
                val bytes = connection.inputStream.use { readBounded(it, MAX_FEED_BYTES) }
                parseAtomXml(ByteArrayInputStream(bytes), track, channel)
            }
        } catch (_: Exception) {
            emptyList()
        } finally {
            connection?.disconnect()
        }
    }

    private fun readBounded(input: InputStream, maxBytes: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        var total = 0
        while (total < maxBytes) {
            val read = input.read(buffer, 0, minOf(buffer.size, maxBytes - total))
            if (read <= 0) break
            out.write(buffer, 0, read)
            total += read
        }
        return out.toByteArray()
    }

    private fun parseAtomXml(
        input: InputStream,
        track: MasteryTrack,
        channel: MasteryChannel,
    ): List<MasteryVideo> {
        val results = mutableListOf<MasteryVideo>()
        val parser = Xml.newPullParser().apply {
            setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            setInput(input, "UTF-8")
        }

        var insideEntry = false
        var currentTag = ""
        val textBuffer = StringBuilder()
        var videoId: String? = null
        var title: String? = null
        var published: String? = null

        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT && results.size < MAX_ENTRIES_PER_CHANNEL) {
            when (eventType) {
                XmlPullParser.START_TAG -> {
                    currentTag = parser.name.orEmpty()
                    textBuffer.setLength(0)
                    if (currentTag == "entry") {
                        insideEntry = true
                        videoId = null
                        title = null
                        published = null
                    }
                }
                XmlPullParser.TEXT -> {
                    if (insideEntry && currentTag in CAPTURED_TAGS) {
                        textBuffer.append(parser.text.orEmpty())
                    }
                }
                XmlPullParser.END_TAG -> {
                    val endTag = parser.name.orEmpty()
                    if (insideEntry) {
                        val value = textBuffer.toString().trim()
                        when (endTag) {
                            "yt:videoId" -> if (VALID_VIDEO_ID_REGEX.matches(value)) videoId = value
                            "title" -> if (value.isNotEmpty() && title == null) title = value
                            "published" -> if (value.isNotEmpty()) published = value
                            "entry" -> {
                                val id = videoId
                                val vidTitle = title
                                if (id != null && !vidTitle.isNullOrBlank()) {
                                    results.add(
                                        MasteryVideo(
                                            videoId = id,
                                            title = vidTitle,
                                            channelId = channel.channelId,
                                            channelName = channel.name,
                                            track = track,
                                            level = channel.tier,
                                            publishedAtIso = published.orEmpty(),
                                            thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
                                        ),
                                    )
                                }
                                insideEntry = false
                            }
                        }
                    }
                    textBuffer.setLength(0)
                    currentTag = ""
                }
            }
            eventType = parser.next()
        }
        return results
    }

    companion object {
        private const val MAX_FEED_BYTES = 512 * 1024
        private const val MAX_ENTRIES_PER_CHANNEL = 15
        private val CAPTURED_TAGS = setOf("yt:videoId", "title", "published")
        private val VALID_VIDEO_ID_REGEX = Regex("^[A-Za-z0-9_-]{6,20}$")
    }
}

package com.youssef.tarannum

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueParseTest {

    private fun parse(json: String): JsonObject = Json.parseToJsonElement(json) as JsonObject

    private val radio = """
    {
      "contents": { "singleColumnMusicWatchNextResultsRenderer": { "tabbedRenderer": { "watchNextTabbedResultsRenderer": { "tabs": [
        { "tabRenderer": { "content": { "musicQueueRenderer": { "content": { "playlistPanelRenderer": {
          "isInfinite": true,
          "contents": [
            { "playlistPanelVideoRenderer": {
              "videoId": "x5R3jze2DsY",
              "title": { "runs": [ { "text": "كولومبي" } ] },
              "longBylineText": { "runs": [ { "text": "فيروز" } ] },
              "lengthText": { "runs": [ { "text": "3:37" } ] },
              "thumbnail": { "thumbnails": [ { "url": "https://yt3.example/a" }, { "url": "https://yt3.example/b" } ] }
            } },
            { "playlistPanelVideoRenderer": {
              "videoId": "fQnWF498zeQ",
              "title": { "runs": [ { "text": "صوت العيد" } ] },
              "longBylineText": { "runs": [ { "text": "فيروز" } ] },
              "lengthText": { "runs": [ { "text": "2:43" } ] }
            } }
          ],
          "continuations": [ { "nextRadioContinuationData": { "continuation": "TOKEN-1" } } ]
        } } } } } }
      ] } } } }
    }
    """.trimIndent()

    @Test
    fun aRadioQueueIsReadWithItsTracks() {
        val root = parse(radio)
        val tracks = InnerTube.queueTracksForTest(root)
        assertEquals(2, tracks.size)
        assertEquals("x5R3jze2DsY", tracks[0].videoId)
        assertEquals("كولومبي", tracks[0].title)
        assertEquals("فيروز", tracks[0].artist)
        assertEquals("3:37", tracks[0].duration)
        assertEquals("https://yt3.example/b", tracks[0].art)
        assertEquals("fQnWF498zeQ", tracks[1].videoId)
    }

    @Test
    fun theRadioTokenIsFoundWhereThePanelKeepsIt() {
        assertEquals("TOKEN-1", InnerTube.nextToken(parse(radio), "nextRadioContinuationData"))
    }

    @Test
    fun anAnswerWithoutATokenGivesNull() {
        assertEquals(null, InnerTube.nextToken(parse("""{"contents":{}}"""), "nextRadioContinuationData"))
        assertTrue(InnerTube.queueTracksForTest(parse("""{"contents":{}}""")).isEmpty())
    }
}

package com.youssef.tarannum

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InnerTubeParseTest {

    private fun parse(json: String): List<Track> =
        InnerTube.songs(Json.parseToJsonElement(json) as JsonObject)

    /** A search answer shaped as music.youtube.com sends it, cut to the fields we read. */
    private val answer = """
    {
      "contents": {
        "sectionListRenderer": {
          "contents": [{
            "musicShelfRenderer": {
              "contents": [
                {
                  "musicResponsiveListItemRenderer": {
                    "playlistItemData": { "videoId": "x5R3jze2DsY" },
                    "flexColumns": [
                      { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "كولومبي" } ] } } },
                      { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "فيروز • فيروز • 3:37" } ] } } }
                    ],
                    "thumbnail": { "musicThumbnailRenderer": { "thumbnail": { "thumbnails": [
                      { "url": "https://lh3.googleusercontent.com/small" },
                      { "url": "https://lh3.googleusercontent.com/large" }
                    ] } } }
                  }
                },
                {
                  "musicResponsiveListItemRenderer": {
                    "overlay": { "musicItemThumbnailOverlayRenderer": { "content": { "musicPlayButtonRenderer": {
                      "playNavigationEndpoint": { "watchEndpoint": { "videoId": "fQnWF498zeQ" } }
                    } } } },
                    "flexColumns": [
                      { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "صوت العيد" } ] } } },
                      { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "فيروز • ترانيم الميلاد • 2:43" } ] } } }
                    ]
                  }
                }
              ]
            }
          }]
        }
      }
    }
    """.trimIndent()

    @Test
    fun songsAreReadWithTitleArtistDurationAndCover() {
        val found = parse(answer)
        assertEquals(2, found.size)
        assertEquals("x5R3jze2DsY", found[0].videoId)
        assertEquals("كولومبي", found[0].title)
        assertEquals("فيروز", found[0].artist)
        assertEquals("3:37", found[0].duration)
        assertEquals("https://lh3.googleusercontent.com/large", found[0].art)
    }

    @Test
    fun aSongWhoseIdSitsInTheOverlayIsStillRead() {
        val found = parse(answer)
        assertEquals("fQnWF498zeQ", found[1].videoId)
        assertEquals("صوت العيد", found[1].title)
        assertEquals("2:43", found[1].duration)
    }

    @Test
    fun anAnswerWithoutSongsGivesAnEmptyList() {
        assertTrue(parse("""{"contents":{}}""").isEmpty())
    }
}

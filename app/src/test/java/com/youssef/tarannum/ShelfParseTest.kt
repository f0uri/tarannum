package com.youssef.tarannum

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfParseTest {

    private fun parse(json: String): List<Shelf> =
        InnerTube.shelvesOf(Json.parseToJsonElement(json) as JsonObject)

    private val page = """
    {
      "contents": { "sectionListRenderer": { "contents": [
        { "musicCarouselShelfRenderer": {
          "header": { "musicCarouselShelfBasicHeaderRenderer": { "title": { "runs": [ { "text": "موسم الأعياد" } ] } } },
          "contents": [
            { "musicTwoRowItemRenderer": {
              "thumbnailRenderer": { "musicThumbnailRenderer": { "thumbnail": { "thumbnails": [
                { "url": "https://yt3.example/small" },
                { "url": "https://yt3.example/large" }
              ] } } },
              "title": { "runs": [ { "text": "أغاني الكريسماس" } ] },
              "subtitle": { "runs": [ { "text": "بينغ كروسبي، بينتاتونيكس" } ] },
              "navigationEndpoint": { "browseEndpoint": { "browseId": "VLRDCLAK5uy_abc" } }
            } },
            { "musicResponsiveListItemRenderer": {
              "playlistItemData": { "videoId": "x5R3jze2DsY" },
              "flexColumns": [
                { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "كولومبي" } ] } } },
                { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "فيروز • 3:37" } ] } } }
              ]
            } }
          ]
        } },
        { "musicCarouselShelfRenderer": {
          "header": { "musicCarouselShelfBasicHeaderRenderer": { "title": { "runs": [ { "text": "فارغة" } ] } } },
          "contents": []
        } }
      ] } }
    }
    """.trimIndent()

    @Test
    fun aShelfKeepsItsTitleAndItsCards() {
        val shelves = parse(page)
        assertEquals(2, shelves.size)
        assertEquals("موسم الأعياد", shelves[0].title)
        assertEquals(2, shelves[0].cards.size)
    }

    @Test
    fun aPlaylistCardKeepsItsBrowseIdAndItsCover() {
        val card = parse(page)[0].cards[0]
        assertEquals("أغاني الكريسماس", card.title)
        assertEquals("بينغ كروسبي، بينتاتونيكس", card.subtitle)
        assertEquals("https://yt3.example/large", card.art)
        assertEquals("VLRDCLAK5uy_abc", card.browseId)
        assertEquals(null, card.videoId)
    }

    @Test
    fun aSongCardKeepsItsVideoId() {
        val card = parse(page)[0].cards[1]
        assertEquals("x5R3jze2DsY", card.videoId)
        assertEquals("كولومبي", card.title)
    }

    @Test
    fun anEmptyShelfStaysEmpty() {
        assertTrue(parse(page)[1].cards.isEmpty())
    }
}

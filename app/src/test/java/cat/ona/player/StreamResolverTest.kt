package cat.ona.player

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class StreamResolverTest {
    private fun source(zone: String, format: String = "HLS") = JSONObject()
        .put("geo", zone).put("format", format).put("url", "https://example.test/$zone.m3u8")

    private fun response(vararg sources: JSONObject) =
        JSONObject().put("media", JSONArray(sources.toList()))

    @Test fun readsProgrammeWithEpisodeFallback() {
        val now = JSONObject().put("programa", "Titó").put("titol", "Excursió")
        val response = JSONObject().put("informacio", JSONObject().put("arafem", now))
        assertEquals("Titó", StreamResolver.programme(response))
        now.put("programa", JSONObject.NULL)
        assertEquals("Excursió", StreamResolver.programme(response))
        now.remove("titol")
        assertEquals(null, StreamResolver.programme(response))
    }

    @Test fun prefersRegionalTvRegardlessOfOrder() {
        val tv = response(source("TOTS"), source("ESPANYA"), source("CATALUNYA"))
        assertEquals("https://example.test/CATALUNYA.m3u8", StreamResolver.selectStream("CATALUNYA", tv))
    }

    @Test fun playsWorldwideRadioFromCatalonia() {
        val radio = response(source("TOTS"))
        assertEquals("https://example.test/TOTS.m3u8", StreamResolver.selectStream("CATALUNYA", radio))
    }

    @Test fun acceptsSingleObjectAndSkipsUnsupportedFormats() {
        val single = JSONObject().put("media", source("TOTS"))
        assertEquals("https://example.test/TOTS.m3u8", StreamResolver.selectStream("TOTS", single))
        val mixed = response(source("CATALUNYA", "DASH"), source("ESPANYA"))
        assertEquals("https://example.test/ESPANYA.m3u8", StreamResolver.selectStream("CATALUNYA", mixed))
    }

    @Test fun refusesNarrowerZonesAndUnknownLocations() {
        for (zone in listOf("ESPANYA", "TOTS")) {
            assertThrows(IllegalStateException::class.java) {
                StreamResolver.selectStream(zone, response(source("CATALUNYA")))
            }
        }
        assertThrows(IllegalArgumentException::class.java) {
            StreamResolver.selectStream("DESCONEGUT", response(source("TOTS")))
        }
    }

    @Test fun honoursProgrammeDenialEvenWithWorldwideStream() {
        val denied = JSONObject("""{"arafem":{"drets":{"geo":{"CATALUNYA":false,"TOTS":true}}}}""")
        val radio = response(source("TOTS")).put("informacio", denied)
        assertThrows(IllegalArgumentException::class.java) { StreamResolver.selectStream("CATALUNYA", radio) }
    }

    @Test fun rejectsInsecureUrl() {
        val invalid = response(source("TOTS").put("url", "http://example.test/live.m3u8"))
        assertThrows(IllegalArgumentException::class.java) { StreamResolver.selectStream("TOTS", invalid) }
    }
}

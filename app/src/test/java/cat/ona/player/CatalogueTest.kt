package cat.ona.player

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogueTest {
    @Test fun selectsEpisodeThumbnailAcrossBothImageFormats() {
        val images = """[
            {"text":"https://example.test/show","rel_name":"IMAGE","mida":"326x184"},
            {"text":"https://example.test/large","rel_name":"KEYVIDEO","mida":"1014x570"},
            {"text":"https://example.test/small","rel_name":"KEYVIDEO","mida":"320x180"}
        ]"""
        for (field in listOf(images, """{"imatge":$images}""")) {
            assertEquals("https://example.test/small", JSONObject("""{"imatges":$field}""").catalogueImage())
        }
    }

    @Test fun missingArtworkAndProgrammeStillGiveUsableRows() {
        val clip = JSONObject("""{"canals":{"canal":[{"desc":"TV3","main":true}]}}""")
        assertEquals(null, clip.catalogueImage())
        assertEquals("Canal · TV3", clip.episodeSource(null))
        assertEquals("Crims", clip.episodeSource("Crims"))
        clip.put("programes", JSONObject("""{"programa":[{"titol":"Altres"},{"desc":"El búnquer","main":true}]}"""))
        assertEquals("El búnquer", clip.episodeSource(null))
    }
}

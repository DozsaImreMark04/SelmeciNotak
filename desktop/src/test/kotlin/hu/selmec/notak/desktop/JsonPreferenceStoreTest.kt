package hu.selmec.notak.desktop

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class JsonPreferenceStoreTest {
    private val dir = createTempDirectory("prefs").toFile()
    private val file = File(dir, "sub/settings.json")

    @AfterTest
    fun cleanUp() {
        dir.deleteRecursively()
    }

    @Test
    fun `everything survives a restart`() {
        JsonPreferenceStore(file).put(
            "text" to "Bányász „himnusz”", "set" to setOf("a", "b"), "flag" to true,
            "int" to 2, "long" to 1_767_000_000_000L, "float" to 18.5f,
        )
        val store = JsonPreferenceStore(file)
        assertEquals("Bányász „himnusz”", store.getString("text"))
        assertEquals(setOf("a", "b"), store.getStringSet("set"))
        assertEquals(true, store.getBoolean("flag", false))
        assertEquals(2, store.getInt("int", 0))
        assertEquals(1_767_000_000_000L, store.getLong("long", 0))
        assertEquals(18.5f, store.getFloat("float", 0f))
        assertFalse(store.contains("other"))
        assertNull(store.getString("other"))
    }

    @Test
    fun `a broken file is backed up, not overwritten for good`() {
        file.parentFile.mkdirs()
        file.writeText("{broken")
        JsonPreferenceStore(file).put("int" to 1)
        assertEquals("{broken", File(file.path + ".broken").readText())
        assertEquals(1, JsonPreferenceStore(file).getInt("int", 0))
    }
}

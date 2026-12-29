package hu.selmec.notak.desktop

import hu.selmec.notak.data.InstallLaunchResult
import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopInstallerTest {
    private val dir = createTempDirectory("installer").toFile()
    private val download = File(dir, "download").apply { writeText("new") }
    private val launched = mutableListOf<List<String>>()
    private var quits = 0

    private fun installer(appImage: File?, windows: Boolean = false) =
        DesktopInstaller("1.0.0", { quits++ }, appImage, windows) { launched += it }

    @AfterTest
    fun cleanUp() {
        dir.deleteRecursively()
    }

    @Test
    fun `replaces the AppImage, restarts it and quits`() {
        val app = File(dir, "My App.AppImage").apply { writeText("old") }
        assertEquals(InstallLaunchResult.LAUNCHED, installer(app).install(download))
        assertEquals("new", app.readText())
        assertTrue(app.canExecute())
        assertEquals(listOf(listOf(app.absolutePath)), launched)
        assertEquals(1, quits)
        assertEquals(setOf("download", "My App.AppImage"), dir.list()!!.toSet())
    }

    @Test
    fun `a failed replacement leaves the app running`() {
        val app = File(dir, "missing-folder/App.AppImage")
        assertEquals(InstallLaunchResult.FAILED, installer(app).install(download))
        assertEquals(0, quits)
        assertTrue(launched.isEmpty())
    }

    @Test
    fun `runs the setup on Windows`() {
        assertEquals(InstallLaunchResult.LAUNCHED, installer(null, windows = true).install(download))
        assertEquals(listOf(listOf(download.absolutePath)), launched)
        assertEquals(1, quits)
    }

    @Test
    fun `development runs do not update themselves`() {
        assertNull(installer(appImage = null).packageSuffix)
        assertNull(installer(appImage = null, windows = true).packageSuffix)
    }
}

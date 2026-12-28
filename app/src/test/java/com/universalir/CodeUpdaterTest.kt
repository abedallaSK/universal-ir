package com.universalir

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.universalir.data.catalog.BundledCatalog
import com.universalir.data.catalog.CatalogFiles
import com.universalir.data.catalog.CatalogIndex
import com.universalir.data.catalog.CatalogSeeder
import com.universalir.data.catalog.CodeUpdateResult
import com.universalir.data.catalog.CodeUpdater
import com.universalir.data.local.AppDatabase
import com.universalir.data.repository.CodeRepository
import com.universalir.data.repository.LoadResult
import com.universalir.data.repository.SettingsRepository
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

/** "Update codes" against a made-up server: one remote more, one unknown device type, damaged files, older and newer catalogues. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], application = Application::class)
class CodeUpdaterTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val json = Json { ignoreUnknownKeys = true }
    private val dir = File(context.filesDir, "codes")
    private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
    private val settings = SettingsRepository(context)

    private inner class Phone {
        val files = CatalogFiles(context)
        val seeder = CatalogSeeder(files, db, settings)
        val codes = CodeRepository(files, db, settings)
        val updater = CodeUpdater(files, seeder, codes)
        val asked: MutableList<String> = java.util.Collections.synchronizedList(mutableListOf<String>())
        fun serve(server: Map<String, ByteArray>) { updater.fetch = { asked += it; server[it] ?: throw IOException("HTTP 404") } }
        fun update() = runBlocking { updater.update() }
    }

    private val newPath = "catalog/generated/test-new.json"

    /** The catalogue of [phone] plus one remote. */
    private fun server(phone: Phone, version: Int = phone.files.version() + 1, minApp: Int = 0, damaged: Boolean = false): Map<String, ByteArray> {
        val old = json.decodeFromString(BundledCatalog.serializer(), context.assets.open(CatalogFiles.CATALOG).bufferedReader().use { it.readText() })
        val sample = old.entries.first { it.id == "kernel-x96max" }
        val new = sample.copy(id = "test-new", brand = "Testbrand", models = listOf("T1"), asset = newPath, extraBrands = emptyList())
        val catalog = json.encodeToString(BundledCatalog.serializer(), old.copy(version = version, entries = old.entries + new + new.copy(id = "test-future", category = "TELEPORTER"))).toByteArray()
        val remote = context.assets.open(sample.asset).use { it.readBytes() }
        val index = CatalogIndex(version, minApp, phone.files.bundledIndex.files + mapOf(CatalogFiles.CATALOG to CatalogFiles.hashOf(catalog), newPath to CatalogFiles.hashOf(remote)))
        return mapOf(CatalogFiles.INDEX to json.encodeToString(CatalogIndex.serializer(), index).toByteArray(), CatalogFiles.CATALOG to catalog, newPath to if (damaged) remote.copyOf(50) else remote)
    }

    @Before fun clean() { dir.deleteRecursively(); runBlocking { settings.setCatalogSeedVersion(0) } }
    @After fun close() { db.close(); dir.deleteRecursively() }

    @Test
    fun newRemoteArrivesAndSurvivesARestart() {
        val phone = Phone()
        phone.serve(server(phone))
        assertEquals(CodeUpdateResult.Updated(listOf("Testbrand T1"), emptyList()), phone.update())
        // Only what the phone did not have.
        assertEquals(setOf(CatalogFiles.INDEX, CatalogFiles.CATALOG, newPath), phone.asked.toSet())
        val restarted = Phone()
        runBlocking {
            assertTrue(restarted.seeder.isUpToDate())
            assertTrue(restarted.codes.load("test-new") is LoadResult.Ok)
            assertTrue(restarted.codes.load("smartir-climate-1400") is LoadResult.Ok) // still read from the APK
            assertNotNull(restarted.codes.codeSetEntity("test-new"))
            assertNull(restarted.codes.codeSetEntity("test-future"))
        }
        restarted.serve(server(restarted, version = restarted.files.version()))
        assertEquals(CodeUpdateResult.UpToDate, restarted.update())
    }

    @Test
    fun changedRemotesAreNamed() {
        val phone = Phone()
        val better = context.assets.open("catalog/generated/kernel-x96max.json").use { it.readBytes() } + "\n".toByteArray()
        val served = server(phone)
        val index = phone.files.parse(served.getValue(CatalogFiles.INDEX).decodeToString())
        val changed = index.copy(files = index.files + ("catalog/generated/kernel-x96max.json" to CatalogFiles.hashOf(better)))
        phone.serve(served + (CatalogFiles.INDEX to json.encodeToString(CatalogIndex.serializer(), changed).toByteArray()) + ("catalog/generated/kernel-x96max.json" to better))
        val before = runBlocking { phone.updater.installed() }
        val r = phone.update() as CodeUpdateResult.Updated
        assertEquals(listOf("Testbrand T1"), r.added)
        assertEquals(1, r.improved.size)
        assertEquals(before.first + 1 to before.second + 1, runBlocking { phone.updater.installed() })
    }

    @Test
    fun damagedDownloadChangesNothingAndCanBeRetried() {
        val phone = Phone()
        val before = phone.files.version()
        phone.serve(server(phone, damaged = true))
        assertTrue(phone.update() is CodeUpdateResult.Failed)
        assertEquals(before, phone.files.version())
        assertFalse(File(dir, "updates.json").exists())
        phone.serve(server(phone))
        assertEquals(CodeUpdateResult.Updated(listOf("Testbrand T1"), emptyList()), phone.update())
    }

    @Test
    fun olderAppsAndOlderCataloguesAreLeftAlone() {
        val phone = Phone()
        phone.serve(server(phone, minApp = Int.MAX_VALUE))
        assertEquals(CodeUpdateResult.NeedsApp, phone.update())
        // Codes downloaded before an app update that brought newer ones.
        dir.mkdirs()
        File(dir, "updates.json").writeText("""{"version": 1, "files": {"catalog/catalog.json": "${"0".repeat(32)}"}}""")
        val updated = Phone()
        assertEquals(phone.files.bundledIndex.version, updated.files.version())
        assertTrue(updated.seeder.readCatalog().entries.size > 4000)
    }

    @Test
    fun aServerCannotNameOtherFiles() {
        val phone = Phone()
        val hash = "0".repeat(32)
        for (bad in listOf("catalog/../../x", "/etc/passwd", "other/a.json"))
            assertTrue(bad, runCatching { phone.files.parse("""{"version":99,"files":{"catalog/catalog.json":"$hash","$bad":"$hash"}}""") }.isFailure)
        assertTrue(runCatching { phone.files.parse("""{"version":99,"files":{"catalog/catalog.json":"../../x"}}""") }.isFailure)
    }
}

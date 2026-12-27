package com.universalir.data.catalog

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/** tools/build_index.py: the catalogue version and a checksum (first half of SHA-256) of every code file, by asset path. */
@Serializable
data class CatalogIndex(val version: Int, val minApp: Int = 0, val files: Map<String, String>)

/**
 * The code files the app reads: the ones in the APK, or newer ones that "Update codes" downloaded.
 *
 * Downloads are stored by checksum in `files/codes`, and `codes/updates.json` says which checksum each path has. That file is
 * replaced last and in one step, so an interrupted download never leaves a half-updated catalogue. When an app update brings
 * the same or a newer catalogue, the downloaded one is ignored.
 */
@Singleton
class CatalogFiles @Inject constructor(@ApplicationContext private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }
    private val dir = File(context.filesDir, "codes")
    private val indexFile = File(dir, "updates.json")

    /** The APK never changes while the app runs. */
    private val bundledVersion: Int by lazy { versionOf(context.assets.open(CATALOG).bufferedReader()) ?: 0 }
    val bundledIndex: CatalogIndex by lazy { parse(context.assets.open(INDEX).bufferedReader().use { it.readText() }) }

    private var loaded = false
    private var downloaded: CatalogIndex? = null

    @Synchronized
    private fun downloadedIndex(): CatalogIndex? {
        if (!loaded) {
            downloaded = runCatching {
                if (indexFile.exists() && (versionOf(indexFile.bufferedReader()) ?: 0) > bundledVersion) parse(indexFile.readText()) else null
            }.getOrNull()
            loaded = true
        }
        return downloaded
    }

    /** Version of the catalogue in use; only reads the first bytes of the files, because every start asks for it. */
    fun version(): Int = maxOf(bundledVersion, runCatching { if (indexFile.exists()) versionOf(indexFile.bufferedReader()) else null }.getOrNull() ?: 0)

    fun index(): CatalogIndex = downloadedIndex() ?: bundledIndex

    fun open(path: String): InputStream {
        val hash = downloadedIndex()?.files?.get(path)
        val file = hash?.let { File(dir, it) }
        return if (file != null && file.exists()) file.inputStream() else context.assets.open(path)
    }

    fun parse(text: String): CatalogIndex {
        val index = json.decodeFromString(CatalogIndex.serializer(), text)
        require(index.files.size <= MAX_FILES && CATALOG in index.files) { "Not a code index" }
        index.files.forEach { (path, hash) -> require(PATH.matches(path) && ".." !in path && HASH.matches(hash)) { "Bad entry $path" } }
        return index
    }

    /** The files of [next] that are neither in the APK nor already downloaded. */
    fun missing(next: CatalogIndex): Map<String, String> =
        next.files.filter { (path, hash) -> bundledIndex.files[path] != hash && !File(dir, hash).exists() }

    /** Stores one downloaded file if it is exactly what the index promised. */
    fun store(hash: String, bytes: ByteArray): Boolean {
        if (hashOf(bytes) != hash) return false
        dir.mkdirs()
        val part = File(dir, "$hash.part")
        part.writeBytes(bytes)
        return part.renameTo(File(dir, hash))
    }

    /** Starts using [next], whose files must all be stored, and removes files that no longer belong to it. */
    @Synchronized
    fun activate(next: CatalogIndex) {
        check(missing(next).isEmpty()) { "Files are missing" }
        val part = File(dir.apply { mkdirs() }, "updates.part")
        part.writeText(json.encodeToString(CatalogIndex.serializer(), next))
        check(part.renameTo(indexFile)) { "Could not save the new codes" }
        loaded = false
        val used = next.files.values.toSet()
        dir.listFiles().orEmpty().filter { it.name != indexFile.name && it.name !in used }.forEach { it.delete() }
    }

    companion object {
        const val CATALOG = "catalog/catalog.json"
        const val INDEX = "catalog/updates.json"
        private const val MAX_FILES = 50_000
        private val PATH = Regex("catalog/[A-Za-z0-9_./-]+")
        private val HASH = Regex("[0-9a-f]{32}")

        fun hashOf(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).take(16).joinToString("") { "%02x".format(java.util.Locale.ROOT, it) }

        private fun versionOf(reader: java.io.Reader): Int? =
            reader.use { r -> CharArray(400).let { String(it, 0, r.read(it).coerceAtLeast(0)) } }.let(CatalogSeeder::catalogVersionOf)
    }
}

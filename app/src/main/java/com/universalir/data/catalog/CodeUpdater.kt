package com.universalir.data.catalog

import com.universalir.BuildConfig
import com.universalir.data.repository.CodeRepository
import com.universalir.data.repository.UpdateChecker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

sealed interface CodeUpdateResult {
    data object UpToDate : CodeUpdateResult
    /** Names of the remotes that were added, and of the ones whose codes changed. */
    data class Updated(val added: List<String>, val improved: List<String>) : CodeUpdateResult
    /** The new codes need a newer app. */
    data object NeedsApp : CodeUpdateResult
    data class Failed(val reason: String) : CodeUpdateResult
}

/**
 * "Update codes": downloads new and changed code files from this project's main branch on GitHub. Only runs when the user taps it.
 * The files are data only, are checked against the index, and go through the same importers as the ones in the APK.
 */
@Singleton
class CodeUpdater @Inject constructor(
    private val files: CatalogFiles,
    private val seeder: CatalogSeeder,
    private val codes: CodeRepository,
) {
    /** Replaced in tests. */
    internal var fetch: suspend (path: String) -> ByteArray = ::download

    suspend fun update(onProgress: (Float) -> Unit = {}): CodeUpdateResult = withContext(Dispatchers.IO) {
        try {
            val next = files.parse(fetch(CatalogFiles.INDEX).decodeToString())
            if (next.version <= files.version()) return@withContext CodeUpdateResult.UpToDate
            if (next.minApp > BuildConfig.VERSION_CODE) return@withContext CodeUpdateResult.NeedsApp
            val before = seeder.readCatalog().entries.mapTo(HashSet()) { it.id }
            val oldFiles = files.index().files
            val missing = files.missing(next).entries.distinctBy { it.value }
            val done = AtomicInteger()
            val turn = AtomicInteger()
            coroutineScope {
                List(PARALLEL) {
                    async {
                        while (true) {
                            val (path, hash) = missing.getOrNull(turn.getAndIncrement()) ?: break
                            // A file that differs from the index: GitHub's cache still has the previous one for a few minutes.
                            if (!files.store(hash, fetch(path))) throw IOException("$path does not match the index")
                            onProgress(done.incrementAndGet() / missing.size.toFloat())
                        }
                    }
                }.awaitAll()
            }
            files.activate(next)
            codes.clearCache()
            when (val seeded = seeder.seedIfNeeded()) {
                is SeedResult.Failed -> CodeUpdateResult.Failed(seeded.reason) // tried again at the next start
                else -> {
                    val (old, new) = seeder.readCatalog().entries.partition { it.id in before }
                    CodeUpdateResult.Updated(new.map(::nameOf), old.filter { oldFiles[it.asset] != next.files[it.asset] }.map(::nameOf))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            CodeUpdateResult.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    /** How many remotes the app has now, and the version of its codes. */
    suspend fun installed(): Pair<Int, Int> = withContext(Dispatchers.IO) { seeder.readCatalog().let { it.entries.size to it.version } }

    private fun nameOf(e: BundledEntry) = listOfNotNull(e.brand, e.models.firstOrNull()).joinToString(" ")

    private suspend fun download(path: String): ByteArray = coroutineScope {
        val conn = URL("$BASE_URL$path").openConnection() as HttpURLConnection
        conn.connectTimeout = 10_000; conn.readTimeout = 20_000
        conn.setRequestProperty("User-Agent", "UniversalIR/${BuildConfig.VERSION_NAME}")
        try {
            if (conn.responseCode != 200) throw IOException("HTTP ${conn.responseCode}")
            conn.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                while (true) {
                    ensureActive()
                    val n = input.read(buf)
                    if (n < 0) break
                    if (out.size() + n > MAX_BYTES) throw IOException("$path is too large")
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }
        } finally { conn.disconnect() }
    }

    companion object {
        const val BASE_URL = "https://raw.githubusercontent.com/${UpdateChecker.REPO}/main/app/src/main/assets/"
        private const val PARALLEL = 4
        private const val MAX_BYTES = 25_000_000
    }
}

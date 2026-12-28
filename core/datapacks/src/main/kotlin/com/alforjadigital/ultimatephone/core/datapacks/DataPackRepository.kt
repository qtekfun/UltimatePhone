package com.alforjadigital.ultimatephone.core.datapacks

import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.format.DateTimeParseException

sealed interface RefreshResult {
    /** A fresh, verified manifest (or the unchanged cached one). */
    data class Ok(val manifest: Manifest, val fromCache: Boolean) : RefreshResult

    /** The network failed; the last verified manifest is still usable. */
    data class Offline(val manifest: Manifest?) : RefreshResult

    /** The signature did not match: nothing from this manifest may be used. */
    data object InvalidSignature : RefreshResult

    data class Malformed(val reason: String) : RefreshResult
}

/** Where manifests come from. The default is the latest release of UltimatePhone-data. */
data class DataPackSource(
    val manifestUrl: String = "https://github.com/qtekfun/UltimatePhone-data/releases/latest/download/manifest.json",
    val signatureUrl: String = "$manifestUrl.sig"
)

/**
 * What the app knows about data packs: the verified manifest, what is installed and what can be updated. Every manifest
 * is verified before it is parsed or cached; a cached copy is verified again when read.
 */
class DataPackRepository(
    private val fetcher: HttpFetcher,
    private val verifier: ManifestVerifier,
    private val store: PackStore,
    private val cacheDir: File,
    private val source: DataPackSource = DataPackSource()
) {
    private val installer = PackInstaller(fetcher, store)
    private val manifestFile = File(cacheDir, "manifest.json")
    private val signatureFile = File(cacheDir, "manifest.json.sig")
    private val etagFile = File(cacheDir, "manifest.etag")

    init {
        cacheDir.mkdirs()
    }

    /** The last manifest that passed verification, or null when none has been downloaded yet. */
    fun cachedManifest(): Manifest? {
        if (!manifestFile.exists() || !signatureFile.exists()) return null
        val bytes = manifestFile.readBytes()
        if (!verifier.verify(bytes, signatureFile.readText())) return null
        return try {
            ManifestParser.parse(bytes)
        } catch (_: ManifestException) {
            null
        }
    }

    fun refresh(): RefreshResult {
        val cached = cachedManifest()
        val download = try {
            download(etag = etagFile.takeIf { it.exists() && cached != null }?.readText())
        } catch (_: IOException) {
            return RefreshResult.Offline(cached)
        }
        return when (download) {
            Download.Unchanged -> cached?.let { RefreshResult.Ok(it, fromCache = true) } ?: RefreshResult.Offline(null)
            Download.Missing -> RefreshResult.Offline(cached)
            is Download.Fresh -> accept(download, cached)
        }
    }

    private sealed interface Download {
        data object Unchanged : Download

        data object Missing : Download

        class Fresh(val body: ByteArray, val signature: String, val etag: String?) : Download
    }

    @Throws(IOException::class)
    private fun download(etag: String?): Download {
        val manifest = when (val response = fetcher.fetch(source.manifestUrl, etag)) {
            Fetched.NotModified -> return Download.Unchanged
            is Fetched.Body -> response
        }
        val signature = fetcher.fetch(source.signatureUrl) as? Fetched.Body ?: return Download.Missing
        return Download.Fresh(manifest.bytes, signature.bytes.decodeToString(), manifest.etag)
    }

    /** Nothing is parsed, cached or used before the signature has been checked. */
    private fun accept(fresh: Download.Fresh, cached: Manifest?): RefreshResult {
        if (!verifier.verify(fresh.body, fresh.signature)) return RefreshResult.InvalidSignature
        val manifest = try {
            ManifestParser.parse(fresh.body)
        } catch (e: ManifestException) {
            return RefreshResult.Malformed(e.message.orEmpty())
        }
        // An old manifest keeps its good signature: going back to it would bring back outdated lists.
        if (cached != null && isOlder(manifest, cached)) return RefreshResult.Ok(cached, fromCache = true)
        manifestFile.writeBytes(fresh.body)
        signatureFile.writeText(fresh.signature)
        if (fresh.etag != null) etagFile.writeText(fresh.etag) else etagFile.delete()
        return RefreshResult.Ok(manifest, fromCache = false)
    }

    private fun isOlder(manifest: Manifest, than: Manifest): Boolean = try {
        Instant.parse(manifest.generatedAt) < Instant.parse(than.generatedAt)
    } catch (_: DateTimeParseException) {
        false
    }

    fun installedVersions(): Map<String, String> = store.installed()

    /** Installed packs whose published version differs from the installed one. */
    fun updatesAvailable(manifest: Manifest): List<PackEntry> {
        val installed = store.installed()
        return manifest.packs.filter { entry -> installed[entry.id]?.let { it != entry.version } == true }
    }

    /** Installs [id] and, first, the packs it depends on. Stops at the first failure. */
    fun install(manifest: Manifest, id: String, onProgress: (Long) -> Unit = {}): InstallResult {
        val order = resolveOrder(manifest, id) ?: return InstallResult.Failed(InstallFailure.UNSUPPORTED)
        var last: InstallResult = InstallResult.Failed(InstallFailure.UNSUPPORTED)
        for (entry in order) {
            if (store.versionOf(entry.id) == entry.version && entry.id != id) continue
            last = installer.install(entry, onProgress)
            if (last is InstallResult.Failed) return last
        }
        return last
    }

    fun remove(id: String) = store.remove(id)

    fun fileFor(id: String): File? = store.fileFor(id).takeIf { it.exists() }

    /** Dependencies first, the requested pack last; null if something is missing or the graph has a cycle. */
    internal fun resolveOrder(manifest: Manifest, id: String): List<PackEntry>? {
        val ordered = LinkedHashMap<String, PackEntry>()
        val visiting = mutableSetOf<String>()

        fun visit(current: String): Boolean {
            if (current in ordered) return true
            if (!visiting.add(current)) return false
            val entry = manifest.find(current) ?: return false
            if (!entry.dependsOn.all { visit(it) }) return false
            visiting.remove(current)
            ordered[current] = entry
            return true
        }
        return if (visit(id)) ordered.values.toList() else null
    }
}

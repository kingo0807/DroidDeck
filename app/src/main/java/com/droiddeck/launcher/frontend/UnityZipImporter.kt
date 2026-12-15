package com.droiddeck.launcher.frontend

import android.content.Context
import android.util.Log
import com.droiddeck.launcher.R
import com.droiddeck.launcher.session.GameEnvironmentStore
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.zip.ZipException
import java.util.zip.ZipFile

object UnityZipImporter {
    private const val TAG = "UnityZipImporter"
    private const val MAX_ENTRIES = 200_000
    private const val MAX_UNCOMPRESSED = 32L * 1024 * 1024 * 1024
    private const val BUFFER = 1 shl 20

    private fun gamesRoot(context: Context): File =
        File(context.getExternalFilesDir(null) ?: context.filesDir, "UnityGames")

    fun isManaged(context: Context, folder: File?): Boolean {
        if (folder == null) return false
        return runCatching {
            val root = gamesRoot(context.applicationContext).canonicalFile
            folder.canonicalFile.path.startsWith(root.path + File.separator)
        }.getOrDefault(false)
    }

    internal fun profileKey(game: AddedGames.Game): String =
        java.lang.Integer.toUnsignedString(game.steamAppId ?: game.appId.toInt())

    private fun cleanName(name: String): String {
        val cleaned = name.substringBeforeLast('.', name)
            .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), "_")
            .trim().trimEnd('.').take(80)
        return cleaned.ifBlank { "UnityGame" }
    }

    private fun uniqueDestination(base: File, name: String): File {
        var dir = File(base, cleanName(name))
        var n = 2
        while (dir.exists()) dir = File(base, cleanName(name) + " (" + n++ + ")")
        return dir
    }

    private fun resultGame(result: AddedGames.AddResult): AddedGames.Game? = when (result) {
        is AddedGames.AddResult.Added -> result.game
        is AddedGames.AddResult.Existing -> result.game
        is AddedGames.AddResult.Switched -> result.game
        else -> null
    }

    fun import(context: Context, zip: File): AddedGames.Game {
        val app = context.applicationContext
        if (!zip.isFile || !zip.canRead()) throw IOException(context.getString(R.string.unity_import_zip_unreadable))
        val root = gamesRoot(app)
        if (!root.isDirectory && !root.mkdirs()) throw IOException(context.getString(R.string.unity_import_zip_storage))
        val staging = File(root, ".import-" + UUID.randomUUID())
        if (!staging.mkdirs()) throw IOException(context.getString(R.string.unity_import_zip_storage))
        var installed: File? = null
        try {
            unpack(context, zip, staging)
            val destination = uniqueDestination(root, zip.name)
            if (!staging.renameTo(destination)) throw IOException(context.getString(R.string.unity_import_zip_copy))
            installed = destination
            val batch = AddedGames.addFolder(app, destination)
            var game = batch.added.firstOrNull()
            if (game == null) {
                val exe = AddedGames.candidates(destination).firstOrNull()
                    ?: throw IOException(context.getString(R.string.unity_import_zip_empty))
                game = resultGame(AddedGames.addExe(app, exe))
                    ?: throw IOException(context.getString(R.string.unity_import_zip_empty))
            }
            val imported = game
            (batch.added.ifEmpty { listOf(imported) }).forEach {
                GameEnvironmentStore.setGameNoSteam(app, profileKey(it), true)
            }
            Log.i(TAG, "imported ${zip.name} as ${imported.folder}")
            installed = null
            return imported
        } catch (e: ZipException) {
            throw IOException(context.getString(R.string.unity_import_zip_bad), e)
        } finally {
            staging.deleteRecursively()
            installed?.deleteRecursively()
        }
    }

    private fun unpack(context: Context, zip: File, target: File) {
        val root = target.canonicalPath + File.separator
        var entries = 0
        var written = 0L
        ZipFile(zip).use { archive ->
            val iterator = archive.entries()
            val buffer = ByteArray(BUFFER)
            while (iterator.hasMoreElements()) {
                val entry = iterator.nextElement()
                if (++entries > MAX_ENTRIES) throw IOException(context.getString(R.string.unity_import_zip_too_large))
                val name = entry.name.replace('\\', '/')
                val parts = name.split('/').filter { it.isNotEmpty() && it != "." }
                if (parts.isEmpty()) continue
                if (name.startsWith("/") || parts.any { it == ".." } || parts.first().contains(':')) {
                    throw IOException(context.getString(R.string.unity_import_zip_unsafe))
                }
                if (parts.first().equals("__MACOSX", ignoreCase = true)) continue
                if (parts.last().equals(".DS_Store", ignoreCase = true)) continue
                val out = File(target, parts.joinToString(File.separator))
                if (!out.canonicalPath.startsWith(root)) {
                    throw IOException(context.getString(R.string.unity_import_zip_unsafe))
                }
                if (entry.isDirectory) {
                    if (!out.isDirectory && !out.mkdirs()) throw IOException(context.getString(R.string.unity_import_zip_copy))
                    continue
                }
                val parent = out.parentFile
                if (parent != null && !parent.isDirectory && !parent.mkdirs()) {
                    throw IOException(context.getString(R.string.unity_import_zip_copy))
                }
                archive.getInputStream(entry).use { input ->
                    out.outputStream().use { stream ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            written += read
                            if (written > MAX_UNCOMPRESSED) throw IOException(context.getString(R.string.unity_import_zip_too_large))
                            stream.write(buffer, 0, read)
                        }
                    }
                }
            }
        }
    }
}

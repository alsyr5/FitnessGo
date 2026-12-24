package com.example.fitnessgo.gateway

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Publishes the local manifest atomically: write a temporary file, flush it to disk,
 * then rename it over the previous manifest. A failed publish never leaves a half-written manifest.
 */
class ManifestPublisher(val manifestFile: File) {

    fun read(): LibraryManifest? {
        if (!manifestFile.exists()) return null
        return try {
            LibraryManifest.fromJson(manifestFile.readText(Charsets.UTF_8))
        } catch (e: IOException) {
            null
        }
    }

    fun publish(manifest: LibraryManifest) {
        val dir = manifestFile.parentFile ?: throw IOException("The local gateway directory is unavailable.")
        if (!dir.exists() && !dir.mkdirs()) throw IOException("Could not create ${dir.absolutePath}.")
        val temp = File(dir, manifestFile.name + ".tmp")
        FileOutputStream(temp).use { out ->
            out.write(manifest.toJsonString().toByteArray(Charsets.UTF_8))
            out.flush()
            out.fd.sync()
        }
        try {
            Files.move(
                temp.toPath(),
                manifestFile.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )
        } catch (e: AtomicMoveNotSupportedException) {
            Files.move(temp.toPath(), manifestFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    fun delete() {
        manifestFile.delete()
    }
}

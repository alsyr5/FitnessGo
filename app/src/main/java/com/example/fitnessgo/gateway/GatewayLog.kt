package com.example.fitnessgo.gateway

import android.util.Log
import java.io.File
import java.io.IOException
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Plain-text log written on the device. It is the local equivalent of the
 * gateway logs the plan asks for and is shown on the Library Updates screen.
 */
class GatewayLog(val file: File) {
    init {
        file.parentFile?.mkdirs()
    }

    fun info(step: String, message: String) = write("INFO", step, message)
    fun warn(step: String, message: String) = write("WARN", step, message)
    fun error(step: String, message: String) = write("ERROR", step, message)

    @Synchronized
    private fun write(level: String, step: String, message: String) {
        val safeMessage = message.replace('\n', ' ').replace('\r', ' ')
        val safeStep = step.replace(' ', '_')
        val line = "${TIMESTAMP.format(Instant.now())} $level [$safeStep] $safeMessage"
        val priority = when (level) {
            "ERROR" -> Log.ERROR
            "WARN" -> Log.WARN
            else -> Log.INFO
        }
        Log.println(priority, TAG, line)
        try {
            file.parentFile?.mkdirs()
            if (file.length() > MAX_BYTES) {
                val archive = File(file.parentFile, file.name + ".1")
                if (archive.exists()) archive.delete()
                file.renameTo(archive)
            }
            file.appendText(line + "\n", Charsets.UTF_8)
        } catch (e: IOException) {
            Log.w(TAG, "Unable to write the local gateway log", e)
        }
    }

    @Synchronized
    fun tail(maxLines: Int = 40): List<String> = try {
        if (!file.exists()) emptyList() else file.readLines(Charsets.UTF_8).takeLast(maxLines.coerceAtLeast(0))
    } catch (e: IOException) {
        emptyList()
    }

    companion object {
        const val TAG = "FitnessGO-Gateway"
        private const val MAX_BYTES = 512L * 1024L
        private val TIMESTAMP: DateTimeFormatter =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)
    }
}

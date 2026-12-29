package com.aritraflix.app.engine.cloudstream

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipFile

data class Cs3ArchiveInfo(
    val manifestClassName: String?,
    val dexCandidateClasses: List<String>
) {
    /** Exact manifest class first; falls back to DEX-discovered candidates only when manifest omits it. */
    val candidateClasses: List<String>
        get() = if (!manifestClassName.isNullOrBlank()) {
            listOf(manifestClassName)
        } else {
            dexCandidateClasses
        }
}

class InvalidCs3ArchiveException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Pure, JVM-unit-testable inspector for Cloudstream `.cs3` archives.
 *
 * 1. Verifies `classes.dex` exists and has a valid DEX header (`dex\n`).
 * 2. Parses `manifest.json` inside the ZIP for the exact `pluginClassName` (never guesses or appends `Plugin`).
 * 3. Falls back to scanning `classes.dex` `class_defs` only if `manifest.json` omits `pluginClassName`.
 */
object Cs3ArchiveInspector {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun inspect(file: File): Cs3ArchiveInfo {
        if (!file.exists() || file.length() == 0L) {
            throw InvalidCs3ArchiveException("Invalid plugin archive: file is missing or empty.")
        }
        return try {
            ZipFile(file).use { zip ->
                val dexEntry = zip.getEntry("classes.dex")
                    ?: throw InvalidCs3ArchiveException("Invalid plugin archive: missing classes.dex.")
                val dexBytes = zip.getInputStream(dexEntry).use { it.readBytes() }
                if (!hasValidDexMagic(dexBytes)) {
                    throw InvalidCs3ArchiveException("Invalid plugin archive: corrupted classes.dex.")
                }

                val manifestClassName = zip.getEntry("manifest.json")?.let { manifestEntry ->
                    runCatching {
                        val raw = zip.getInputStream(manifestEntry).bufferedReader(Charsets.UTF_8).use { it.readText() }
                        val obj = json.parseToJsonElement(raw).jsonObject
                        obj["pluginClassName"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                    }.getOrNull()
                }

                val dexCandidates = if (manifestClassName == null) {
                    extractCandidateClassNamesFromDex(dexBytes)
                } else {
                    emptyList()
                }

                Cs3ArchiveInfo(
                    manifestClassName = manifestClassName,
                    dexCandidateClasses = dexCandidates
                )
            }
        } catch (e: InvalidCs3ArchiveException) {
            throw e
        } catch (e: Exception) {
            throw InvalidCs3ArchiveException("Invalid plugin archive: ${e.message ?: "unreadable ZIP"}", e)
        }
    }

    internal fun hasValidDexMagic(bytes: ByteArray): Boolean {
        return bytes.size >= 112 &&
            bytes[0] == 'd'.code.toByte() &&
            bytes[1] == 'e'.code.toByte() &&
            bytes[2] == 'x'.code.toByte() &&
            bytes[3] == '\n'.code.toByte()
    }

    /**
     * Reads `string_ids`, `type_ids`, and `class_defs` directly from a Dalvik `.dex` byte array
     * without relying on Android's deprecated `dalvik.system.DexFile`.
     */
    internal fun extractCandidateClassNamesFromDex(dexBytes: ByteArray): List<String> {
        if (!hasValidDexMagic(dexBytes)) return emptyList()
        return runCatching {
            val buf = ByteBuffer.wrap(dexBytes).order(ByteOrder.LITTLE_ENDIAN)
            val stringIdsSize = buf.getInt(56)
            val stringIdsOff = buf.getInt(60)
            val typeIdsSize = buf.getInt(64)
            val typeIdsOff = buf.getInt(68)
            val classDefsSize = buf.getInt(96)
            val classDefsOff = buf.getInt(100)

            if (stringIdsSize <= 0 || typeIdsSize <= 0 || classDefsSize <= 0) return emptyList()

            fun readUleb128(start: Int): Pair<Int, Int> {
                var result = 0
                var shift = 0
                var pos = start
                while (pos < dexBytes.size) {
                    val b = dexBytes[pos++].toInt() and 0xFF
                    result = result or ((b and 0x7F) shl shift)
                    if ((b and 0x80) == 0) break
                    shift += 7
                }
                return result to pos
            }

            fun readString(idx: Int): String? {
                if (idx < 0 || idx >= stringIdsSize) return null
                val off = stringIdsOff + idx * 4
                if (off + 4 > dexBytes.size) return null
                val dataOff = buf.getInt(off)
                if (dataOff < 0 || dataOff >= dexBytes.size) return null
                val (_, strStart) = readUleb128(dataOff)
                var end = strStart
                while (end < dexBytes.size && dexBytes[end].toInt() != 0) end++
                return String(dexBytes, strStart, (end - strStart).coerceAtLeast(0), Charsets.UTF_8)
            }

            fun readTypeDescriptor(typeIdx: Int): String? {
                if (typeIdx < 0 || typeIdx >= typeIdsSize) return null
                val off = typeIdsOff + typeIdx * 4
                if (off + 4 > dexBytes.size) return null
                val strIdx = buf.getInt(off)
                return readString(strIdx)
            }

            val pluginMatches = LinkedHashSet<String>()
            val providerMatches = LinkedHashSet<String>()
            val otherTopLevel = LinkedHashSet<String>()

            for (i in 0 until classDefsSize) {
                val defOff = classDefsOff + i * 32
                if (defOff + 32 > dexBytes.size) break
                val classIdx = buf.getInt(defOff)
                val superclassIdx = buf.getInt(defOff + 8)
                val desc = readTypeDescriptor(classIdx) ?: continue
                if (!desc.startsWith("L") || !desc.endsWith(";")) continue
                val className = desc.substring(1, desc.length - 1).replace('/', '.')
                // Skip synthetic/inner helper classes
                if (className.contains('$')) continue
                if (className.startsWith("kotlin.") || className.startsWith("java.") || className.startsWith("android.")) {
                    continue
                }
                val superDesc = readTypeDescriptor(superclassIdx).orEmpty()
                when {
                    superDesc == "Lcom/lagradost/cloudstream3/plugins/BasePlugin;" ||
                        superDesc == "Lcom/lagradost/cloudstream3/plugins/Plugin;" ||
                        className.endsWith("Plugin") -> pluginMatches.add(className)
                    superDesc == "Lcom/lagradost/cloudstream3/MainAPI;" ||
                        className.endsWith("Provider") -> providerMatches.add(className)
                    else -> otherTopLevel.add(className)
                }
            }

            (pluginMatches + providerMatches + otherTopLevel).toList()
        }.getOrDefault(emptyList())
    }
}

package com.aritraflix.app

import com.aritraflix.app.engine.cloudstream.Cs3ArchiveInspector
import com.aritraflix.app.engine.cloudstream.InvalidCs3ArchiveException
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class Cs3ArchiveInspectorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun extractsExactPluginClassNameFromManifestWithoutGuessing() {
        val cs3 = createZipFile(
            "valid.cs3",
            mapOf(
                "manifest.json" to """{"pluginClassName":"com.phisher98.AllMovieLandProviderPlugin","name":"AllMovieLandProvider","version":31}""".toByteArray(),
                "classes.dex" to buildMinimalDex(
                    listOf("Lcom/phisher98/AllMovieLandProviderPlugin;" to "Lcom/lagradost/cloudstream3/plugins/BasePlugin;")
                )
            )
        )
        val info = Cs3ArchiveInspector.inspect(cs3)
        assertEquals("com.phisher98.AllMovieLandProviderPlugin", info.manifestClassName)
        assertEquals(listOf("com.phisher98.AllMovieLandProviderPlugin"), info.candidateClasses)
    }

    @Test
    fun fallsBackToDexClassScanWhenManifestOmitsPluginClassName() {
        val cs3 = createZipFile(
            "no_manifest_class.cs3",
            mapOf(
                "manifest.json" to """{"name":"NoClass","version":1}""".toByteArray(),
                "classes.dex" to buildMinimalDex(
                    listOf(
                        "Lcom/example/Helper;" to "Ljava/lang/Object;",
                        "Lcom/example/SamplePlugin;" to "Lcom/lagradost/cloudstream3/plugins/BasePlugin;"
                    )
                )
            )
        )
        val info = Cs3ArchiveInspector.inspect(cs3)
        assertEquals(null, info.manifestClassName)
        assertEquals("com.example.SamplePlugin", info.candidateClasses.first())
    }

    @Test(expected = InvalidCs3ArchiveException::class)
    fun throwsInvalidArchiveWhenClassesDexMissing() {
        val cs3 = createZipFile(
            "missing_dex.cs3",
            mapOf("manifest.json" to """{"pluginClassName":"com.example.Broken"}""".toByteArray())
        )
        Cs3ArchiveInspector.inspect(cs3)
    }

    @Test(expected = InvalidCs3ArchiveException::class)
    fun throwsInvalidArchiveWhenZipCorrupted() {
        val bad = tempFolder.newFile("corrupt.cs3")
        bad.writeText("not a zip archive at all")
        Cs3ArchiveInspector.inspect(bad)
    }

    private fun createZipFile(name: String, entries: Map<String, ByteArray>): File {
        val file = tempFolder.newFile(name)
        ZipOutputStream(file.outputStream()).use { zos ->
            entries.forEach { (entryName, bytes) ->
                zos.putNextEntry(ZipEntry(entryName))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
        return file
    }

    /** Constructs a minimal little-endian DEX binary containing the requested (class, superclass) pairs. */
    private fun buildMinimalDex(classes: List<Pair<String, String>>): ByteArray {
        val strings = classes.flatMap { listOf(it.first, it.second) }.distinct()
        val stringData = ByteArrayOutputStream()
        val stringOffsets = IntArray(strings.size)

        val stringIdsOff = 112
        val typeIdsOff = stringIdsOff + strings.size * 4
        val classDefsOff = typeIdsOff + strings.size * 4
        val dataBase = classDefsOff + classes.size * 32

        for ((i, s) in strings.withIndex()) {
            stringOffsets[i] = dataBase + stringData.size()
            val utf = s.toByteArray(Charsets.UTF_8)
            stringData.write(utf.size)
            stringData.write(utf)
            stringData.write(0)
        }

        val totalSize = dataBase + stringData.size()
        val buf = ByteBuffer.allocate(totalSize).order(ByteOrder.LITTLE_ENDIAN)
        // magic "dex\n035\0"
        buf.put("dex\n035\u0000".toByteArray(Charsets.US_ASCII))
        buf.putInt(32, totalSize)
        buf.putInt(36, 112)
        buf.putInt(40, 0x12345678)
        buf.putInt(56, strings.size)
        buf.putInt(60, stringIdsOff)
        buf.putInt(64, strings.size)
        buf.putInt(68, typeIdsOff)
        buf.putInt(96, classes.size)
        buf.putInt(100, classDefsOff)

        buf.position(stringIdsOff)
        stringOffsets.forEach { buf.putInt(it) }

        buf.position(typeIdsOff)
        for (i in strings.indices) buf.putInt(i)

        buf.position(classDefsOff)
        classes.forEach { (clsDesc, superDesc) ->
            buf.putInt(strings.indexOf(clsDesc))   // class_idx
            buf.putInt(1)                          // access_flags (PUBLIC)
            buf.putInt(strings.indexOf(superDesc)) // superclass_idx
            buf.putInt(0)                          // interfaces_off
            buf.putInt(-1)                         // source_file_idx
            buf.putInt(0)                          // annotations_off
            buf.putInt(0)                          // class_data_off
            buf.putInt(0)                          // static_values_off
        }

        buf.position(dataBase)
        buf.put(stringData.toByteArray())
        return buf.array()
    }
}

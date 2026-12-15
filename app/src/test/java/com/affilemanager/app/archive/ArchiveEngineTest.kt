package com.affilemanager.app.archive

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class ArchiveEngineTest {
    @get:Rule
    val temporary = TemporaryFolder()

    @Test fun storedRar4ListsAndExtractsTheSameBytes() = runBlocking {
        // A self-contained RAR4 fixture: one stored file with header and content CRCs.
        val archive = temporary.newFile("example.rar")
        val hex = "526172211a0700cf907300000d0000000000000056037400802a000b0000000b000000034f788dc30000" +
            "215c14300a00a481000073616d706c652e747874414620617263686976650ac43d7b00400700"
        archive.writeBytes(hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray())
        val engine = ArchiveEngine()
        assertEquals("sample.txt", engine.list(archive).single().name)
        val output = temporary.newFolder()
        engine.extract(archive, output)
        assertEquals("AF archive\n", File(output, "sample.txt").readText())
    }

    @Test
    fun archiveTargetSizeParsingIsOptionalAndBounded() {
        assertEquals(null, ArchiveTargetSizeRules.parseMib(""))
        assertEquals(1L * 1_024 * 1_024, ArchiveTargetSizeRules.parseMib("1"))
        assertEquals(8_192L * 1_024 * 1_024, ArchiveTargetSizeRules.parseMib("8192"))
        assertTrue(runCatching { ArchiveTargetSizeRules.parseMib("0") }.isFailure)
        assertTrue(runCatching { ArchiveTargetSizeRules.parseMib("8193") }.isFailure)
        assertTrue(runCatching { ArchiveTargetSizeRules.parseMib("1.5") }.isFailure)
    }

    @Test
    fun extractionFolderNameRemovesCompoundArchiveSuffix() {
        assertEquals("backup", ArchiveMutationRules.extractionBaseName("backup.tar.gz", "extracted"))
        assertEquals("backup", ArchiveMutationRules.extractionBaseName("backup.TGZ", "extracted"))
        assertEquals("backup", ArchiveMutationRules.extractionBaseName("backup.zip", "extracted"))
    }

    @Test
    fun zipRoundTripPreservesNestedContent() = runBlocking {
        val source = temporary.newFolder("source")
        File(source, "nested").mkdirs()
        File(source, "nested/duomenys.txt").writeText("AF File Manager – archyvo testas")
        val archive = File(temporary.root, "backup.zip")
        val engine = ArchiveEngine()

        engine.create(ArchiveFormat.ZIP, archive, listOf(source))
        val entries = engine.list(archive)
        assertTrue(entries.any { it.name.endsWith("duomenys.txt") })

        val output = temporary.newFolder("output")
        engine.extract(archive, output)
        val restored = output.walkTopDown().first { it.name == "duomenys.txt" }
        assertEquals("AF File Manager – archyvo testas", restored.readText())
    }

    @Test
    fun encryptedZipRejectsWrongPasswordAndAcceptsCorrectPassword() = runBlocking {
        val source = temporary.newFile("slaptas.txt").apply { writeText("tikras turinys") }
        val archive = File(temporary.root, "slaptas.zip")
        val engine = ArchiveEngine()
        engine.create(ArchiveFormat.ZIP, archive, listOf(source), "teisingas-123".toCharArray())

        val wrongOutput = temporary.newFolder("wrong")
        val failure = runCatching { engine.extract(archive, wrongOutput, "neteisingas".toCharArray()) }
        assertTrue(failure.isFailure)

        val output = temporary.newFolder("correct")
        engine.extract(archive, output, "teisingas-123".toCharArray())
        assertEquals("tikras turinys", File(output, "slaptas.txt").readText())
    }

    @Test
    fun selectedNestedEntryIsMaterializedWithoutExtractingItsSiblings() = runBlocking {
        val source = temporary.newFolder("selective-source")
        File(source, "nested").mkdirs()
        File(source, "nested/selected.txt").writeText("selected")
        File(source, "nested/ignored.txt").writeText("ignored")
        val archive = File(temporary.root, "selective.zip")
        val engine = ArchiveEngine()
        engine.create(ArchiveFormat.ZIP, archive, listOf(source))
        val selectedEntry = engine.list(archive).single { it.name.endsWith("nested/selected.txt") }
        val output = File(temporary.newFolder("selective-output"), "result.txt")

        engine.extractEntry(archive, selectedEntry.name, output)

        assertEquals("selected", output.readText())
        assertEquals(listOf("result.txt"), requireNotNull(output.parentFile).list()?.toList())
    }

    @Test
    fun selectedDirectoryIsExtractedInOnePassWithoutItsSiblingTree() = runBlocking {
        val source = temporary.newFolder("selected-tree-source")
        File(source, "wanted/nested").mkdirs()
        File(source, "wanted/nested/data.txt").writeText("wanted")
        File(source, "other").mkdirs()
        File(source, "other/ignored.txt").writeText("ignored")
        val archive = File(temporary.root, "selected-tree.zip")
        val engine = ArchiveEngine()
        engine.create(ArchiveFormat.ZIP, archive, source.listFiles().orEmpty().toList())
        val output = temporary.newFolder("selected-tree-output")

        val extracted = engine.extractEntries(archive, setOf("wanted"), output)

        assertTrue(extracted >= 2)
        assertEquals("wanted", File(output, "wanted/nested/data.txt").readText())
        assertFalse(File(output, "other/ignored.txt").exists())
    }

    @Test
    fun selectedEmptyDirectoryIsPreserved() = runBlocking {
        val empty = temporary.newFolder("empty-selected")
        val archive = File(temporary.root, "empty-selected.zip")
        val engine = ArchiveEngine()
        engine.create(ArchiveFormat.ZIP, archive, listOf(empty))
        val directoryEntry = engine.list(archive).first { it.directory }
        val output = temporary.newFolder("empty-selected-output")

        assertEquals(1, engine.extractEntries(archive, setOf(directoryEntry.name), output))
        assertTrue(File(output, directoryEntry.name.trimEnd('/')).isDirectory)
    }

    @Test
    fun createNeverOverwritesAnExistingArchive() = runBlocking {
        val source = temporary.newFile("new.txt").apply { writeText("new content") }
        val archive = temporary.newFile("existing.zip").apply { writeText("original content") }

        val result = runCatching {
            ArchiveEngine().create(ArchiveFormat.ZIP, archive, listOf(source))
        }

        assertTrue(result.isFailure)
        assertEquals("original content", archive.readText())
    }

    @Test
    fun createRejectsAnOversizedSourceTreeBeforeWritingOutput() = runBlocking {
        val source = temporary.newFolder("bounded-source")
        File(source, "one.txt").writeText("one")
        File(source, "two.txt").writeText("two")
        val archive = File(temporary.root, "bounded.zip")
        val engine = ArchiveEngine(ArchiveLimits(maxEntries = 2))

        val result = runCatching { engine.create(ArchiveFormat.ZIP, archive, listOf(source)) }

        assertTrue(result.isFailure)
        assertFalse(archive.exists())
        assertFalse(File(temporary.root, ".bounded.zip.partial").exists())
    }

    @Test
    fun createRejectsOutputInsideTheSourceAndClearsThePassword() = runBlocking {
        val source = temporary.newFolder("self-containing-source")
        File(source, "data.txt").writeText("data")
        val archive = File(source, "inside.zip")
        val password = "temporary-secret".toCharArray()

        val result = runCatching { ArchiveEngine().create(ArchiveFormat.ZIP, archive, listOf(source), password) }

        assertTrue(result.isFailure)
        assertFalse(archive.exists())
        assertTrue(password.all { it == '\u0000' })
    }

    @Test
    fun emptyArchivesAreValidForEveryWritableFormat() = runBlocking {
        val engine = ArchiveEngine()
        val formats = listOf(
            ArchiveFormat.ZIP to "empty.zip",
            ArchiveFormat.SEVEN_Z to "empty.7z",
            ArchiveFormat.TAR to "empty.tar",
            ArchiveFormat.TAR_GZ to "empty.tar.gz",
        )

        formats.forEach { (format, name) ->
            val archive = File(temporary.root, name)
            engine.create(format, archive, emptyList())
            assertTrue(archive.isFile && archive.length() > 0L)
            assertTrue(engine.list(archive).isEmpty())
        }
    }

    @Test
    fun selectedDirectoryDeletionRewritesZipAndKeepsUnrelatedContent() = runBlocking {
        val source = temporary.newFolder("delete-source")
        File(source, "remove/nested").mkdirs()
        File(source, "remove/nested/gone.txt").writeText("gone")
        File(source, "keep.txt").writeText("keep")
        val archive = File(temporary.root, "delete.zip")
        val engine = ArchiveEngine()
        engine.create(ArchiveFormat.ZIP, archive, source.listFiles().orEmpty().toList())

        val after = engine.deleteZipEntries(archive, listOf("remove"))

        assertFalse(after.any { it.name.replace('\\', '/').startsWith("remove/") })
        assertTrue(after.any { it.name == "keep.txt" })
        val output = temporary.newFolder("delete-output")
        engine.extract(archive, output)
        assertEquals("keep", File(output, "keep.txt").readText())
    }

    @Test
    fun syntheticDirectoryRenameMovesEveryDescendant() = runBlocking {
        val source = temporary.newFolder("rename-source")
        File(source, "old/sub").mkdirs()
        File(source, "old/sub/data.txt").writeText("data")
        val archive = File(temporary.root, "rename.zip")
        val engine = ArchiveEngine()
        engine.create(ArchiveFormat.ZIP, archive, File(source, "old").listFiles().orEmpty().toList())

        val listed = engine.list(archive)
        val actualRoot = listed.single { it.name.endsWith("data.txt") }.name.substringBefore('/')
        val after = engine.renameZipEntry(archive, actualRoot, "renamed")

        assertTrue(after.any { it.name.replace('\\', '/').startsWith("renamed/") })
        assertFalse(after.any { it.name.replace('\\', '/').startsWith("$actualRoot/") })
    }

    @Test
    fun renameCollisionLeavesOriginalArchiveUnchanged() = runBlocking {
        val first = temporary.newFile("first.txt").apply { writeText("first") }
        val second = temporary.newFile("second.txt").apply { writeText("second") }
        val archive = File(temporary.root, "collision.zip")
        val engine = ArchiveEngine()
        engine.create(ArchiveFormat.ZIP, archive, listOf(first, second))
        val before = archive.readBytes()

        val result = runCatching { engine.renameZipEntry(archive, "first.txt", "second.txt") }

        assertTrue(result.isFailure)
        assertTrue(before.contentEquals(archive.readBytes()))
    }

    @Test fun allSelectableZipLevelsRoundTripWithAndWithoutEncryption() = runBlocking {
        val source = temporary.newFile("levels.txt").apply { writeText("AF compression test\n".repeat(100)) }
        val engine = ArchiveEngine()
        for (level in ArchiveCompressionRules.MIN_LEVEL..ArchiveCompressionRules.MAX_LEVEL) {
            for (encrypted in listOf(false, true)) {
                val zip = File(temporary.root, "level-$level-$encrypted.zip")
                val password = if (encrypted) "fixture-only".toCharArray() else null
                engine.create(ArchiveFormat.ZIP, zip, listOf(source), password, compressionLevel = level)
                val reader = if (password == null) net.lingala.zip4j.ZipFile(zip)
                    else net.lingala.zip4j.ZipFile(zip, "fixture-only".toCharArray())
                reader.use {
                    val entry = it.fileHeaders.single()
                    assertEquals(encrypted, entry.isEncrypted)
                    val bytes = it.getInputStream(entry).use { stream -> stream.readBytes() }
                    org.junit.Assert.assertArrayEquals(source.readBytes(), bytes)
                }
            }
        }
    }

    @Test
    fun zipCompressionLevelChangesTheWrittenArchiveAndRejectsInvalidValues() = runBlocking {
        val source = temporary.newFile("compressible.txt").apply {
            outputStream().buffered().use { output -> repeat(32_768) { output.write("repeatable-data\n".toByteArray()) } }
        }
        val stored = File(temporary.root, "stored.zip")
        val compressed = File(temporary.root, "compressed.zip")
        val engine = ArchiveEngine()

        engine.create(ArchiveFormat.ZIP, stored, listOf(source), compressionLevel = 0)
        engine.create(ArchiveFormat.ZIP, compressed, listOf(source), compressionLevel = 9)

        assertTrue(compressed.length() < stored.length())
        assertTrue(
            runCatching {
                engine.create(ArchiveFormat.ZIP, File(temporary.root, "invalid.zip"), listOf(source), compressionLevel = 10)
            }.isFailure,
        )
    }

    @Test
    fun archiveSizeTargetUsesStrongestCompressionAndPublishesOnlyWhenItFits() = runBlocking {
        val source = temporary.newFile("target-source.txt").apply {
            outputStream().buffered().use { output -> repeat(100_000) { output.write("compress-me\n".toByteArray()) } }
        }
        val fitted = File(temporary.root, "fitted.zip")
        val engine = ArchiveEngine()

        engine.create(
            ArchiveFormat.ZIP,
            fitted,
            listOf(source),
            compressionLevel = 0,
            maxOutputBytes = 1L * 1_024 * 1_024,
        )

        assertTrue(fitted.length() <= 1L * 1_024 * 1_024)
    }

    @Test
    fun archiveSizeTargetRemovesPartialOutputWhenStrongestCompressionCannotFit() = runBlocking {
        val source = temporary.newFile("random-source.bin").apply {
            val bytes = ByteArray(2 * 1_024 * 1_024)
            java.util.Random(42L).nextBytes(bytes)
            writeBytes(bytes)
        }
        val output = File(temporary.root, "too-small.zip")

        val result = runCatching {
            ArchiveEngine().create(
                ArchiveFormat.ZIP,
                output,
                listOf(source),
                maxOutputBytes = 1L * 1_024 * 1_024,
            )
        }

        assertTrue(result.isFailure)
        assertFalse(output.exists())
        assertFalse(File(temporary.root, ".too-small.zip.partial").exists())
    }

    @Test
    fun archiveSizeTargetRejectsUnsupportedFormatWithoutLeavingOutput() = runBlocking {
        val source = temporary.newFile("target.tar.source").apply { writeText("data") }
        val output = File(temporary.root, "target.tar")

        val result = runCatching {
            ArchiveEngine().create(
                ArchiveFormat.TAR,
                output,
                listOf(source),
                maxOutputBytes = 1L * 1_024 * 1_024,
            )
        }

        assertTrue(result.isFailure)
        assertFalse(output.exists())
    }
}

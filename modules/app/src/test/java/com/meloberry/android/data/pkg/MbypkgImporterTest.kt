package com.meloberry.android.data.pkg

import com.meloberry.android.data.model.PackageManifest
import com.meloberry.android.data.model.PackagePreviewDto
import com.meloberry.android.data.model.PackageSessionEntryDto
import com.meloberry.android.data.source.pkg.MbypkgImportError
import com.meloberry.android.data.source.pkg.MbypkgImportResult
import com.meloberry.android.data.source.pkg.MbypkgImporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class MbypkgImporterTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun importValidSingleSessionPackage_verifiesSha256AndExtractsAssets() {
        val workspaceJson = """
            {
              "id": "Session_20261228_001",
              "name": "Cardiology Intro",
              "description": "Heart chambers",
              "subject": "Medicine",
              "topic": "Cardiology",
              "components": [
                {
                  "id": "Comp_1",
                  "index": 0,
                  "kind": "Quiz",
                  "title": "Quick Quiz",
                  "articleBlocks": [],
                  "quiz": {
                    "id": "Quiz_1",
                    "quizType": "Mixed",
                    "questions": [
                      {
                        "id": "Q_1",
                        "index": 0,
                        "questionType": "Mcq",
                        "promptText": "Which valve separates LA and LV?",
                        "maxOptions": 4,
                        "isMultiCorrect": false,
                        "options": [
                          { "index": 0, "text": "Mitral", "isCorrect": true },
                          { "index": 1, "text": "Tricuspid", "isCorrect": false }
                        ],
                        "promptImagePath": "assets/heart.png",
                        "refKey": "q_mitral"
                      }
                    ]
                  }
                }
              ]
            }
        """.trimIndent()

        val fakePng = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        val pkgFile = buildSignedPackage(
            fileName = "cardio.mbypkg",
            kind = "session",
            id = "Session_20261228_001",
            entries = mapOf(
                "workspace.json" to workspaceJson.toByteArray(Charsets.UTF_8),
                "assets/heart.png" to fakePng
            ),
            sessionsJson = """[{"id":"Session_20261228_001","title":"Cardiology Intro","description":"Heart chambers","entryPath":"workspace.json","assetPrefix":"assets/","articleCount":0,"questionCount":1}]""",
            assetsList = listOf("assets/heart.png")
        )

        val storageRoot = tempFolder.newFolder("packages")
        val importer = MbypkgImporter()
        val result = importer.importPackage(pkgFile, storageRoot)

        assertTrue("Expected success, got $result", result is MbypkgImportResult.Success)
        val imported = (result as MbypkgImportResult.Success).data
        assertEquals("Session_20261228_001", imported.manifest.id)
        assertEquals("session", imported.manifest.kind)
        assertEquals(1, imported.sessions.size)
        assertEquals("Cardiology Intro", imported.sessions[0].session.name)
        assertEquals("Medicine", imported.sessions[0].session.subject)
        assertEquals(1, imported.sessions[0].session.components.size)
        assertTrue(File(imported.extractedDir, "assets/heart.png").exists())
    }

    @Test
    fun importValidCoursePackage_withUtf8Bom_extractsAllSessions() {
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        val ws1 = """{"id":"S1","name":"Part 1","components":[]}"""
        val ws2 = """{"id":"S2","name":"Part 2","components":[]}"""

        val pkgFile = buildSignedPackage(
            fileName = "course.mbypkg",
            kind = "course",
            id = "Course_001",
            entries = mapOf(
                "sessions/S1/workspace.json" to (bom + ws1.toByteArray(Charsets.UTF_8)),
                "sessions/S2/workspace.json" to ws2.toByteArray(Charsets.UTF_8)
            ),
            sessionsJson = """[{"id":"S1","title":"Part 1","description":"","entryPath":"sessions/S1/workspace.json","assetPrefix":"sessions/S1/assets/","articleCount":0,"questionCount":0},{"id":"S2","title":"Part 2","description":"","entryPath":"sessions/S2/workspace.json","assetPrefix":"sessions/S2/assets/","articleCount":0,"questionCount":0}]""",
            assetsList = emptyList(),
            prependBomToManifest = true
        )

        val storageRoot = tempFolder.newFolder("packages_course")
        val result = MbypkgImporter().importPackage(pkgFile, storageRoot)
        assertTrue("Expected success, got $result", result is MbypkgImportResult.Success)
        val imported = (result as MbypkgImportResult.Success).data
        assertEquals("course", imported.manifest.kind)
        assertEquals(2, imported.sessions.size)
        assertEquals("Part 1", imported.sessions[0].session.name)
        assertEquals("Part 2", imported.sessions[1].session.name)
    }

    @Test
    fun importTamperedWorkspaceEntry_failsWithIntegrityMismatchAndCleansUp() {
        val pkgFile = buildSignedPackage(
            fileName = "tampered.mbypkg",
            kind = "session",
            id = "Session_Tampered",
            entries = mapOf("workspace.json" to """{"id":"Session_Tampered","components":[]}""".toByteArray()),
            sessionsJson = """[{"id":"Session_Tampered","title":"T","description":"","entryPath":"workspace.json","assetPrefix":"assets/","articleCount":0,"questionCount":0}]""",
            assetsList = emptyList(),
            tamperEntryName = "workspace.json"
        )

        val storageRoot = tempFolder.newFolder("packages_tampered")
        val result = MbypkgImporter().importPackage(pkgFile, storageRoot)
        assertTrue("Expected IntegrityMismatch, got $result", result is MbypkgImportResult.Failure && result.error is MbypkgImportError.IntegrityMismatch)
        assertFalse(File(storageRoot, "Session_Tampered").exists())
    }

    @Test
    fun importTamperedManifestMetadata_failsWithIntegrityMismatch() {
        val pkgFile = buildSignedPackage(
            fileName = "tampered_manifest.mbypkg",
            kind = "session",
            id = "Session_MetaTamper",
            entries = mapOf("workspace.json" to """{"id":"Session_MetaTamper","components":[]}""".toByteArray()),
            sessionsJson = """[{"id":"Session_MetaTamper","title":"Original","description":"","entryPath":"workspace.json","assetPrefix":"assets/","articleCount":0,"questionCount":0}]""",
            assetsList = emptyList(),
            tamperManifestTitleAfterHash = true
        )

        val storageRoot = tempFolder.newFolder("packages_meta_tamper")
        val result = MbypkgImporter().importPackage(pkgFile, storageRoot)
        assertTrue("Expected IntegrityMismatch, got $result", result is MbypkgImportResult.Failure && result.error is MbypkgImportError.IntegrityMismatch)
    }

    @Test
    fun importZipSlipPathTraversal_failsWithUnsafePath() {
        val pkgFile = File(tempFolder.root, "evil.mbypkg")
        ZipOutputStream(FileOutputStream(pkgFile)).use { zos ->
            zos.putNextEntry(ZipEntry("../escape.txt"))
            zos.write("pwn".toByteArray())
            zos.closeEntry()
        }

        val storageRoot = tempFolder.newFolder("packages_evil")
        val result = MbypkgImporter().importPackage(pkgFile, storageRoot)
        assertTrue("Expected UnsafePath, got $result", result is MbypkgImportResult.Failure && result.error is MbypkgImportError.UnsafePath)
    }

    @Test
    fun importUnsupportedPackageVersion_failsWithUnsupportedVersion() {
        val pkgFile = buildSignedPackage(
            fileName = "v1.mbypkg",
            kind = "session",
            id = "Session_V1",
            packageVersion = "1.0",
            entries = mapOf("workspace.json" to """{"id":"Session_V1","components":[]}""".toByteArray()),
            sessionsJson = """[{"id":"Session_V1","title":"V1","description":"","entryPath":"workspace.json","assetPrefix":"assets/","articleCount":0,"questionCount":0}]""",
            assetsList = emptyList()
        )

        val storageRoot = tempFolder.newFolder("packages_v1")
        val result = MbypkgImporter().importPackage(pkgFile, storageRoot)
        assertTrue("Expected UnsupportedVersion, got $result", result is MbypkgImportResult.Failure && result.error is MbypkgImportError.UnsupportedVersion)
    }

    @Test
    fun importExceedingMaxEntries_failsWithLimitExceeded() {
        val pkgFile = File(tempFolder.root, "too_many.mbypkg")
        ZipOutputStream(FileOutputStream(pkgFile)).use { zos ->
            for (i in 0..1005) {
                zos.putNextEntry(ZipEntry("assets/f_$i.txt"))
                zos.write("x".toByteArray())
                zos.closeEntry()
            }
        }

        val storageRoot = tempFolder.newFolder("packages_limit")
        val result = MbypkgImporter().importPackage(pkgFile, storageRoot)
        assertTrue("Expected LimitExceeded, got $result", result is MbypkgImportResult.Failure && result.error is MbypkgImportError.LimitExceeded)
    }

    private fun buildSignedPackage(
        fileName: String,
        kind: String,
        id: String,
        entries: Map<String, ByteArray>,
        sessionsJson: String,
        assetsList: List<String>,
        packageVersion: String = "0.0",
        prependBomToManifest: Boolean = false,
        tamperEntryName: String? = null,
        tamperManifestTitleAfterHash: Boolean = false
    ): File {
        val integrity = linkedMapOf<String, String>()
        var totalBytes = 0L
        for ((name, bytes) in entries) {
            integrity[name] = sha256Hex(bytes)
            totalBytes += bytes.size
        }

        val assetsJson = assetsList.joinToString(",") { "\"$it\"" }
        val canonicalWithoutIntegrity =
            """{"packageVersion":"$packageVersion","kind":"$kind","id":"$id","exportedAtUtc":"2026-12-28T00:00:00Z","assets":[$assetsJson],"targetPlatform":"android","preview":{"title":"$id","description":"","sessionCount":1,"articleCount":0,"questionCount":0,"assetCount":${assetsList.size},"totalContentBytes":$totalBytes},"sessions":$sessionsJson}"""

        integrity["manifest.json"] = sha256Hex(canonicalWithoutIntegrity.toByteArray(Charsets.UTF_8))

        val finalTitle = if (tamperManifestTitleAfterHash) "${id}_TAMPERED" else id
        val integrityJson = integrity.entries.joinToString(",") { "\"${it.key}\":\"${it.value}\"" }
        val manifestJson =
            """{"packageVersion":"$packageVersion","kind":"$kind","id":"$id","exportedAtUtc":"2026-12-28T00:00:00Z","assets":[$assetsJson],"targetPlatform":"android","preview":{"title":"$finalTitle","description":"","sessionCount":1,"articleCount":0,"questionCount":0,"assetCount":${assetsList.size},"totalContentBytes":$totalBytes},"sessions":$sessionsJson,"integrity":{$integrityJson}}"""

        val pkgFile = File(tempFolder.root, fileName)
        ZipOutputStream(FileOutputStream(pkgFile)).use { zos ->
            for ((name, bytes) in entries) {
                zos.putNextEntry(ZipEntry(name))
                val toWrite = if (name == tamperEntryName) bytes + byteArrayOf(0x20) else bytes
                zos.write(toWrite)
                zos.closeEntry()
            }
            zos.putNextEntry(ZipEntry("manifest.json"))
            val manifestBytes = manifestJson.toByteArray(Charsets.UTF_8)
            if (prependBomToManifest) {
                zos.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + manifestBytes)
            } else {
                zos.write(manifestBytes)
            }
            zos.closeEntry()
        }
        return pkgFile
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
}

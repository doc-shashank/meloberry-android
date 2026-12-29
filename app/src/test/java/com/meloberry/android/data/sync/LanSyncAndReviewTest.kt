package com.meloberry.android.data.sync

import com.meloberry.android.data.source.remote.LanSyncJson
import com.meloberry.android.data.source.remote.PinnedTlsCertificateVerifier
import com.meloberry.android.data.source.remote.PinnedTlsOkHttpFactory
import com.meloberry.android.data.source.remote.classifyExamMutationHttpResponse
import com.meloberry.android.domain.logic.CatalogSyncDiffCalculator
import com.meloberry.android.domain.logic.ExamTargetOfflineMerger
import com.meloberry.android.domain.logic.PairingUriParser
import com.meloberry.android.domain.model.ExamMutationKind
import com.meloberry.android.domain.model.ExamMutationPushResult
import com.meloberry.android.domain.model.ExamTarget
import com.meloberry.android.domain.model.PendingExamMutation
import com.meloberry.android.domain.model.RemoteCatalogSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.math.BigInteger
import java.security.MessageDigest
import java.security.Principal
import java.security.PublicKey
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Date

class LanSyncAndReviewTest {

    @Test
    fun pairingUriParser_parsesValidDesktopQrAndRejectsMalformedUris() {
        val fp = "a".repeat(64)
        val parsed = PairingUriParser.parse(
            "meloberry://pair?v=1&host=192.168.1.42&port=47821&pin=654321&fp=$fp&name=Study%20PC"
        )
        assertNotNull(parsed)
        assertEquals("192.168.1.42", parsed!!.host)
        assertEquals(47821, parsed.port)
        assertEquals("654321", parsed.pin)
        assertEquals(fp, parsed.certFingerprintSha256)
        assertEquals("Study PC", parsed.serverName)

        // Invalid scheme, short pin, bad port, or non-64-hex fingerprint must return null
        assertNull(PairingUriParser.parse("https://pair?v=1&host=1.2.3.4&port=47821&pin=123456&fp=$fp"))
        assertNull(PairingUriParser.parse("meloberry://pair?v=1&host=1.2.3.4&port=47821&pin=1234&fp=$fp"))
        assertNull(PairingUriParser.parse("meloberry://pair?v=1&host=1.2.3.4&port=99999&pin=123456&fp=$fp"))
        assertNull(PairingUriParser.parse("meloberry://pair?v=1&host=1.2.3.4&port=47821&pin=123456&fp=short"))

        // Leading/trailing whitespace around a pasted pairing link is trimmed cleanly
        val padded = PairingUriParser.parse("   meloberry://pair?v=1&host=10.0.0.5&port=47821&pin=012345&fp=$fp&name=Workstation%2001\n")
        assertNotNull(padded)
        assertEquals("10.0.0.5", padded!!.host)
        assertEquals("Workstation 01", padded.serverName)
    }

    @Test
    fun pinnedTlsOkHttpFactory_reusesCachedClientsForSameCredentialsAndRotatesOnTokenChange() {
        PinnedTlsOkHttpFactory.clearCacheForTesting()
        val fp = "c".repeat(64)
        val c1 = PinnedTlsOkHttpFactory.createPinnedClient(fp, "mby_lan_token_1")
        val c2 = PinnedTlsOkHttpFactory.createPinnedClient(fp.uppercase(), "mby_lan_token_1")
        val c3 = PinnedTlsOkHttpFactory.createPinnedClient(fp, "mby_lan_token_2")
        val c4 = PinnedTlsOkHttpFactory.createPinnedClient("d".repeat(64), "mby_lan_token_1")

        assertSame(c1, c2)
        assertSame(c1.connectionPool, c3.connectionPool)
        assertNotSame(c1, c3)
        assertNotSame(c1, c4)
    }

    @Test
    fun classifyExamMutationHttpResponse_distinguishesSuccess401ClientValidationAndTransientErrors() {
        assertEquals(ExamMutationPushResult.Accepted, classifyExamMutationHttpResponse(200, """{"deleted":true}"""))
        assertTrue(classifyExamMutationHttpResponse(401, """{"error":{"code":"LanSync.Unauthorized","message":"A valid companion bearer token is required."}}""") is ExamMutationPushResult.Revoked)

        val rejected = classifyExamMutationHttpResponse(
            400,
            """{"error":{"code":"LanSync.InvalidInput","message":"Exam target date must be in the future."}}"""
        )
        assertTrue(rejected is ExamMutationPushResult.Rejected)
        assertEquals(400, (rejected as ExamMutationPushResult.Rejected).statusCode)
        assertEquals("Exam target date must be in the future.", rejected.message)

        val rejected422 = classifyExamMutationHttpResponse(422, """{"error":"Unknown workspace"}""")
        assertTrue(rejected422 is ExamMutationPushResult.Rejected)
        assertEquals("Unknown workspace", (rejected422 as ExamMutationPushResult.Rejected).message)

        val transient503 = classifyExamMutationHttpResponse(503, """{"error":"Busy"}""")
        assertTrue(transient503 is ExamMutationPushResult.TransientFailure)

        val transient429 = classifyExamMutationHttpResponse(429, """{"error":"Too many requests"}""")
        assertTrue(transient429 is ExamMutationPushResult.TransientFailure)
    }

    @Test
    fun pinnedTlsCertificateVerifier_acceptsMatchingSha256AndRejectsMitmOrEmptyChain() {
        val derBytes = "fake-der-certificate-bytes-for-meloberry-test".toByteArray(Charsets.UTF_8)
        val expectedFp = MessageDigest.getInstance("SHA-256").digest(derBytes).joinToString("") { "%02x".format(it) }
        val cert = FakeX509Certificate(derBytes)

        // Exact match (case-insensitive) succeeds
        PinnedTlsCertificateVerifier.verify(arrayOf(cert), expectedFp.uppercase())

        // Wrong fingerprint throws CertificateException
        try {
            PinnedTlsCertificateVerifier.verify(arrayOf(cert), "0".repeat(64))
            fail("Expected CertificateException for mismatched fingerprint")
        } catch (_: CertificateException) {
            // expected
        }

        // Empty chain throws CertificateException
        try {
            PinnedTlsCertificateVerifier.verify(emptyArray(), expectedFp)
            fail("Expected CertificateException for empty chain")
        } catch (_: CertificateException) {
            // expected
        }
    }

    @Test
    fun lanSyncDtos_deserializeExactDesktopWirePayloads() {
        val pingJson = """{"serverName":"StudyPC","appVersion":"0.5.0","dueCount":12,"pendingSyncEpoch":1766988000}"""
        val ping = LanSyncJson.decodePing(pingJson)
        assertEquals("StudyPC", ping.serverName)
        assertEquals(12, ping.dueCount)

        val catalogJson = """
            {
              "sessions": [
                {
                  "sessionId": "Session_001",
                  "name": "Cardiology",
                  "description": "Heart",
                  "subject": "Medicine",
                  "topic": "Cardio",
                  "articleCount": 2,
                  "questionCount": 10,
                  "updatedAtUtc": "2026-12-28T10:00:00Z",
                  "contentHashSha256": "${"b".repeat(64)}"
                }
              ],
              "generatedAtUtc": "2026-12-28T10:01:00Z"
            }
        """.trimIndent()
        val catalog = LanSyncJson.decodeCatalog(catalogJson)
        assertEquals(1, catalog.sessions.size)
        assertEquals("Session_001", catalog.sessions[0].sessionId)
        assertEquals(10, catalog.sessions[0].questionCount)

        val telemetryRespJson = """
            {
              "results": [
                {
                  "workspaceId": "Session_001",
                  "completedAtUtc": "2026-12-28T10:00:00Z",
                  "alreadyIngested": false,
                  "cardsUpdated": 5,
                  "slidesSkipped": 1,
                  "reconciledRefKeys": 0,
                  "scheduleModified": true
                }
              ],
              "totalIngested": 1,
              "totalAlreadyIngested": 0,
              "dueCount": 7,
              "totalTrackedCards": 42
            }
        """.trimIndent()
        val telemetryResp = LanSyncJson.decodeTelemetryBatch(telemetryRespJson)
        assertEquals(1, telemetryResp.totalIngested)
        assertEquals(7, telemetryResp.dueCount)

        val dashboardJson = """
            {
              "workspaceFilter": null,
              "windowDays": 30,
              "leechThreshold": 4,
              "kpis": {
                "totalTrackedCards": 42,
                "dueTodayCount": 7,
                "overdueCount": 2,
                "currentStreakDays": 5,
                "bestStreakDays": 11,
                "recentFirstTryAccuracyPercent": 81.5,
                "recentFinalAccuracyPercent": 92.0,
                "activeLeechCount": 1,
                "totalReviewsInWindow": 120,
                "sessionsInWindow": 14
              },
              "forecast14Days": [{"dateIso": "2026-12-29", "dueCount": 7}],
              "accuracyTrend": [{"dateIso": "2026-12-28", "reviewCount": 20, "passedCount": 17, "accuracyPercent": 85.0}],
              "topicMastery": [{"workspaceId": "Session_001", "componentId": "Comp_1", "topicTitle": "Hemodynamics", "cardCount": 10, "masteredCount": 8, "dueCount": 2, "leechCount": 0, "masteryPercent": 80.0, "avgMultiplier": 2.4}],
              "weakCards": [{"workspaceId": "Session_001", "questionId": "Q_1", "refKey": "q_1", "componentId": "Comp_1", "topicTitle": "Hemodynamics", "questionKind": "mcq", "lapses": 4, "reps": 6, "intervalDays": 1.0, "multiplier": 1.3, "isLeech": true, "nextDueAtUtc": "2026-12-28T00:00:00Z", "avgTimeSpentMs": 22000, "reviewCount": 6, "topDistractors": ["Right atrium"], "topMissedSubItems": []}],
              "examTargets": [{"workspaceId": "Session_001", "examName": "USMLE Step 1", "targetDateUtc": "2027-06-15T00:00:00Z", "dailyCap": 50, "updatedAtUtc": "2026-12-28T00:00:00Z"}],
              "recentSessions": [{"workspaceId": "Session_001", "title": "Cardiology", "completedAtUtc": "2026-12-28T09:00:00Z", "sessionMode": "standard", "gradedAccuracyPercent": 85.0, "totalDurationMs": 95000, "gradedTotal": 10, "gradedCorrectFirstTry": 8, "gradedCorrectFinal": 9, "flashcardTotal": 2, "weakItemCount": 1}],
              "trackedWorkspaceIds": ["Session_001"]
            }
        """.trimIndent()
        val dash = LanSyncJson.decodeDashboard(dashboardJson)
        assertEquals(7, dash.kpis.dueTodayCount)
        assertEquals(5, dash.kpis.currentStreakDays)
        assertEquals("USMLE Step 1", dash.examTargets[0].examName)
        assertEquals("Right atrium", dash.weakCards[0].topDistractors[0])
    }

    @Test
    fun catalogSyncDiffCalculator_selectsOnlyPinnedSessionsWithChangedContentHash() {
        val remote = listOf(
            RemoteCatalogSession("S1", "Cardio", null, "Med", "Cardio", 1, 5, null, "hash_new_1"),
            RemoteCatalogSession("S2", "Renal", null, "Med", "Renal", 1, 4, null, "hash_same_2"),
            RemoteCatalogSession("S3", "Unpinned", null, "Med", "Neuro", 1, 3, null, "hash_3")
        )
        val localPinnedHashes = mapOf(
            "S1" to "hash_old_1",
            "S2" to "hash_same_2"
        )

        val toRefresh = CatalogSyncDiffCalculator.computeSessionsToRefresh(remote, localPinnedHashes)
        assertEquals(listOf("S1"), toRefresh.map { it.sessionId })
    }

    @Test
    fun examTargetOfflineMerger_overlaysQueuedUpsertsAndDeletesOptimistically() {
        val cached = listOf(
            ExamTarget("S1", "Midterm", "2027-03-01T00:00:00Z", 30, "2026-12-28T00:00:00Z"),
            ExamTarget("S2", "Old Quiz", "2027-02-01T00:00:00Z", 20, "2026-12-28T00:00:00Z")
        )
        val mutations = listOf(
            PendingExamMutation("S2", ExamMutationKind.DELETE, null, null, null, 1_766_883_600_000L),
            PendingExamMutation("S1", ExamMutationKind.UPSERT, "Midterm Updated", "2027-03-15T00:00:00Z", 45, 1_766_883_660_000L),
            PendingExamMutation("S3", ExamMutationKind.UPSERT, "Boards", "2027-07-01T00:00:00Z", 60, 1_766_883_720_000L)
        )

        val merged = ExamTargetOfflineMerger.applyPendingMutations(cached, mutations)
        assertEquals(2, merged.size)
        val s1 = merged.first { it.workspaceId == "S1" }
        assertEquals("Midterm Updated", s1.examName)
        assertEquals(45, s1.dailyCap)
        assertTrue(merged.any { it.workspaceId == "S3" && it.examName == "Boards" })
        assertTrue(merged.none { it.workspaceId == "S2" })
    }

    private class FakeX509Certificate(private val encodedBytes: ByteArray) : X509Certificate() {
        override fun getEncoded(): ByteArray = encodedBytes.copyOf()
        override fun verify(key: PublicKey?) {}
        override fun verify(key: PublicKey?, sigProvider: String?) {}
        override fun toString(): String = "FakeX509Certificate"
        override fun getPublicKey(): PublicKey = throw UnsupportedOperationException()
        override fun hasUnsupportedCriticalExtension(): Boolean = false
        override fun getCriticalExtensionOIDs(): MutableSet<String> = mutableSetOf()
        override fun getNonCriticalExtensionOIDs(): MutableSet<String> = mutableSetOf()
        override fun getExtensionValue(oid: String?): ByteArray? = null
        override fun checkValidity() {}
        override fun checkValidity(date: Date?) {}
        override fun getVersion(): Int = 3
        override fun getSerialNumber(): BigInteger = BigInteger.ONE
        override fun getIssuerDN(): Principal = throw UnsupportedOperationException()
        override fun getSubjectDN(): Principal = throw UnsupportedOperationException()
        override fun getNotBefore(): Date = Date(0)
        override fun getNotAfter(): Date = Date(Long.MAX_VALUE)
        override fun getTBSCertificate(): ByteArray = encodedBytes
        override fun getSignature(): ByteArray = ByteArray(0)
        override fun getSigAlgName(): String = "SHA256withECDSA"
        override fun getSigAlgOID(): String = "1.2.840.10045.4.3.2"
        override fun getSigAlgParams(): ByteArray? = null
        override fun getIssuerUniqueID(): BooleanArray? = null
        override fun getSubjectUniqueID(): BooleanArray? = null
        override fun getKeyUsage(): BooleanArray? = null
        override fun getBasicConstraints(): Int = -1
    }
}

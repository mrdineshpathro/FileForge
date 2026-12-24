package com.mrdineshpathro.fileforge.updater

import com.mrdineshpathro.fileforge.core.updater.UpdateManifest
import com.mrdineshpathro.fileforge.core.updater.UpdateVerifier
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec

class UpdateVerifierTest {

    private val verifier = UpdateVerifier()

    private val keyPair = KeyPairGenerator.getInstance("EC").apply {
        initialize(ECGenParameterSpec("secp256r1"))
    }.generateKeyPair()

    private val manifestJson = """
        {
          "schemaVersion": 1,
          "applicationId": "com.mrdineshpathro.fileforge",
          "versionName": "1.1.0",
          "versionCode": 2,
          "channel": "stable",
          "minimumSdk": 26,
          "releaseDate": "2026-01-01",
          "releaseNotes": ["Improved explorer"],
          "assets": [
            {
              "name": "FileForge.apk",
              "architecture": "universal",
              "downloadUrl": "https://github.com/mrdineshpathro/FileForge/releases/download/v1.1.0/FileForge.apk",
              "sizeBytes": 12345,
              "sha256": "abc"
            }
          ]
        }
    """.trimIndent()

    private fun sign(payload: ByteArray): ByteArray {
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(keyPair.private)
        signer.update(payload)
        return signer.sign()
    }

    @Test
    fun validSignatureVerifies() {
        val payload = manifestJson.toByteArray()
        val signature = sign(payload)
        assertTrue(verifier.verifyManifest(payload, signature, keyPair.public))
    }

    @Test
    fun tamperedPayloadIsRejected() {
        val payload = manifestJson.toByteArray()
        val signature = sign(payload)
        val tampered = manifestJson.replace("1.1.0", "9.9.9").toByteArray()
        assertFalse(verifier.verifyManifest(tampered, signature, keyPair.public))
    }

    @Test
    fun signatureFromDifferentKeyIsRejected() {
        val other = KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec("secp256r1"))
        }.generateKeyPair()
        val payload = manifestJson.toByteArray()
        val signature = sign(payload)
        assertFalse(verifier.verifyManifest(payload, signature, other.public))
    }

    @Test
    fun garbageSignatureIsRejected() {
        val payload = manifestJson.toByteArray()
        assertFalse(verifier.verifyManifest(payload, ByteArray(64) { 7 }, keyPair.public))
    }

    @Test
    fun embeddedTrustedKeyIsParseable() {
        // The production key must decode to a usable EC public key.
        assertNotNull(UpdateVerifier.trustedPublicKey())
        assertTrue(UpdateVerifier.trustedPublicKey().algorithm.equals("EC", ignoreCase = true))
    }

    @Test
    fun validManifestParses() {
        val manifest = verifier.parseAndValidate(
            manifestJson.toByteArray(),
            expectedApplicationId = "com.mrdineshpathro.fileforge",
            expectedMinimumSdk = 35
        )
        assertNotNull(manifest)
        assertTrue(manifest!!.versionCode == 2L)
    }

    @Test
    fun wrongApplicationIdIsRejected() {
        val manifest = verifier.parseAndValidate(
            manifestJson.toByteArray(),
            expectedApplicationId = "com.example.other",
            expectedMinimumSdk = 35
        )
        assertNull(manifest)
    }

    @Test
    fun deviceOlderThanMinimumSdkIsRejected() {
        val manifest = verifier.parseAndValidate(
            manifestJson.toByteArray(),
            expectedApplicationId = "com.mrdineshpathro.fileforge",
            expectedMinimumSdk = 21 // device older than manifest.minimumSdk=26
        )
        assertNull(manifest)
    }

    @Test
    fun invalidJsonIsRejected() {
        val manifest = verifier.parseAndValidate(
            "not json at all".toByteArray(),
            expectedApplicationId = "com.mrdineshpathro.fileforge",
            expectedMinimumSdk = 35
        )
        assertNull(manifest)
    }

    @Test
    fun manifestWithoutApkAssetIsRejected() {
        val noApk = manifestJson.replace(Regex("\"name\": \"FileForge\\.apk\""), "\"name\": \"notes.txt\"")
        val manifest = verifier.parseAndValidate(
            noApk.toByteArray(),
            expectedApplicationId = "com.mrdineshpathro.fileforge",
            expectedMinimumSdk = 35
        )
        assertNull(manifest)
    }

    @Test
    fun futureSchemaVersionIsRejected() {
        val future = manifestJson.replace("\"schemaVersion\": 1", "\"schemaVersion\": 99")
        val manifest = verifier.parseAndValidate(
            future.toByteArray(),
            expectedApplicationId = "com.mrdineshpathro.fileforge",
            expectedMinimumSdk = 35
        )
        assertNull(manifest)
    }

    @Test
    fun manifestDataClassRoundTrip() {
        val original = UpdateManifest(
            applicationId = "com.mrdineshpathro.fileforge",
            versionName = "1.0.0",
            versionCode = 1,
            releaseNotes = listOf("First release")
        )
        assertTrue(original.versionCode == 1L)
        assertTrue(original.releaseNotes.first() == "First release")
    }
}

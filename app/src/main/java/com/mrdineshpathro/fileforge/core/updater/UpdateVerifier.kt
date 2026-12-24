package com.mrdineshpathro.fileforge.core.updater

import kotlinx.serialization.decodeFromString
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Verifies the detached ECDSA P-256 (SHA-256) signature over `update.json`.
 *
 * The public key below is the official FileForge update-signing key; the private
 * half lives only in the maintainer's release secrets (never in this repository).
 * The algorithm is a standard JCA primitive — no custom cryptography.
 */
@Singleton
class UpdateVerifier @Inject constructor() {

    fun verifyManifest(
        payload: ByteArray,
        signature: ByteArray,
        key: java.security.PublicKey = trustedPublicKey()
    ): Boolean = try {
        val verifier = Signature.getInstance(SIG_ALGORITHM)
        verifier.initVerify(key)
        verifier.update(payload)
        verifier.verify(signature)
    } catch (e: Exception) {
        false
    }

    /**
     * Parses and structurally validates a manifest. Cross-checks against the
     * installed application so a signed-but-wrong manifest is still rejected.
     */
    fun parseAndValidate(payload: ByteArray, expectedApplicationId: String, expectedMinimumSdk: Int): UpdateManifest? {
        val manifest = try {
            manifestFormat.decodeFromString(UpdateManifest.serializer(), payload.decodeToString())
        } catch (e: Exception) {
            return null
        }
        if (manifest.schemaVersion != 1) return null
        if (manifest.applicationId != expectedApplicationId) return null
        if (manifest.minimumSdk > expectedMinimumSdk) return null
        if (manifest.versionCode <= 0) return null
        if (manifest.versionName.isBlank()) return null
        val apk = manifest.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) } ?: return null
        if (apk.downloadUrl.isBlank()) return null
        return manifest
    }

    companion object {
        private const val SIG_ALGORITHM = "SHA256withECDSA"

        /**
         * Base64 DER SubjectPublicKeyInfo of the FileForge update manifest key.
         * Regenerate with scripts/generate_update_key.py; rotating requires a
         * signed in-app trust update (documented in UPDATING.md).
         */
        const val TRUSTED_PUBLIC_KEY_BASE64: String =
            "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEJDuCestIG9GZ39omUANE9LfJwxXXO1FZs/N4t04Nn+VBOO0aG+oiXv77wUgY/fFnN06qttaYOs1GboaPQXzl7w=="

        private val manifestFormat = kotlinx.serialization.json.Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        fun trustedPublicKey(): PublicKey {
            val decoded = java.util.Base64.getDecoder().decode(TRUSTED_PUBLIC_KEY_BASE64)
            val spec = X509EncodedKeySpec(decoded)
            return KeyFactory.getInstance("EC").generatePublic(spec)
        }
    }
}

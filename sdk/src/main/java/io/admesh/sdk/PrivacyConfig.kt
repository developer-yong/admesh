package io.admesh.sdk

/**
 * Consent flags forwarded to adapters when the vendor SDK exposes a matching API.
 * Apps should collect consent before initializing AdMesh.
 */
data class PrivacyConfig(
    val personalizedAds: Boolean = true,
    val gdprApplies: Boolean = false,
    val gdprConsent: Boolean = true,
    val ccpaOptOut: Boolean = false,
    val coppa: Boolean = false,
    val limitAdTracking: Boolean = false,
)

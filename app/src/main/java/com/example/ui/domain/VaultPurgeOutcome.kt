package com.example.ui.domain

/** User-visible consequences, computed before crossing either system confirmation boundary. */
internal enum class VaultPurgeOutcome {
    NONE, DEMO_ONLY, SYSTEM, LEGACY, MIXED_SYSTEM, MIXED_LEGACY
}

internal fun vaultPurgeOutcome(deviceCount: Int, demoCount: Int, systemTrashAvailable: Boolean): VaultPurgeOutcome =
    when {
        deviceCount == 0 && demoCount == 0 -> VaultPurgeOutcome.NONE
        deviceCount == 0 -> VaultPurgeOutcome.DEMO_ONLY
        demoCount == 0 && systemTrashAvailable -> VaultPurgeOutcome.SYSTEM
        demoCount == 0 -> VaultPurgeOutcome.LEGACY
        systemTrashAvailable -> VaultPurgeOutcome.MIXED_SYSTEM
        else -> VaultPurgeOutcome.MIXED_LEGACY
    }

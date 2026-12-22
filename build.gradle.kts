plugins {
    alias(libs.plugins.android.application) apply false
    // AGP compiles Kotlin itself; this entry only selects the compiler version.
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
}

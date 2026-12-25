buildscript {
    // AGP has built-in Kotlin; this picks the Kotlin version it uses.
    dependencies {
        classpath(libs.kotlin.gradle.plugin)
    }
}
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.compose.compiler) apply false
}

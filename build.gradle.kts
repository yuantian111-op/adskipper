import org.gradle.api.tasks.wrapper.Wrapper

plugins {
    id("com.android.application") version "8.7.3" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
    id("com.google.devtools.ksp") version "2.0.21-1.0.28" apply false
}

tasks.named<Wrapper>("wrapper") {
    gradleVersion = "8.11.1"
    distributionType = Wrapper.DistributionType.BIN
}

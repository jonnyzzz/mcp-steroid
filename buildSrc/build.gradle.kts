// Modified by the fork maintainers in 2026: always run the tests that read the working tree; add the history-aware upstream check.
plugins {
    `kotlin-dsl`
}

kotlin {
    jvmToolchain(25)
}

// Pull in the shared IDE compatibility matrix from `:intellij-downloader`
// (single source of truth — see `docs/262-EAP-PLAN.md`). Both this buildSrc
// classpath and the `:intellij-downloader` runtime classpath compile the
// same .kt file; the shared folder is dependency-free so buildSrc can
// compile it without pulling additional libraries.
sourceSets.main {
    kotlin.srcDir("../intellij-downloader/src/buildsrc-shared/kotlin")
}

repositories {
    mavenCentral()
    gradlePluginPortal()
}

dependencies {
    implementation(gradleApi())
    implementation("com.squareup:kotlinpoet:2.2.0")
    // The buildsrc-shared/kotlin srcDir we pull from :intellij-downloader carries
    // the full IDE-resolution / download / unpack library (the matrix + the
    // LocalIdeProvisioner used by ij-plugin/build.gradle.kts). The transitive
    // deps below mirror :intellij-downloader/build.gradle.kts; both compilations
    // load the same source files but each maintains its own classpath.
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("org.apache.commons:commons-compress:1.28.0")
    implementation("org.slf4j:slf4j-api:2.0.17")
    implementation("org.tukaani:xz:1.10")
    testImplementation(kotlin("test"))
}

// The change-notice, legal-file and provenance tests read the repository working tree (every upstream
// file, NOTICE, the snapshot manifest, docs/) and Git history. Those are not task inputs, so Gradle would
// mark a second run UP-TO-DATE or load it FROM-CACHE and miss a removed notice or an edited upstream file.
// Declaring the whole tracked tree as inputs would mean hashing every checkout file, nested worktrees and
// build output included; instead these test tasks never track state: they always run and are never cached.
// BuildScriptIncrementalInputsTest guards this.
tasks.test {
    doNotTrackState("Reads the repository working tree and Git history, which are not declared task inputs")
}

// History-aware upstream checks (renames, copies, mode changes, symbolic links, the manifest against the
// pinned upstream tree). They need the pinned upstream commit in the clone and fail clearly without it, so
// they live in their own source set and task: a shallow build still runs the offline checks in :test, and
// CI, which checks out the full history, runs this task too (the buildsrc-tests job of .github/workflows/compile-check.yml).
val upstreamHistoryTestSourceSet: SourceSet = sourceSets.create("upstreamHistoryTest") {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}
configurations[upstreamHistoryTestSourceSet.implementationConfigurationName].extendsFrom(configurations.implementation.get())
dependencies {
    upstreamHistoryTestSourceSet.implementationConfigurationName(kotlin("test-junit"))
}

val upstreamHistoryTest = tasks.register<Test>("upstreamHistoryTest") {
    description = "Checks the change notices against the Git history since the pinned upstream commit."
    group = "verification"
    testClassesDirs = upstreamHistoryTestSourceSet.output.classesDirs
    classpath = upstreamHistoryTestSourceSet.runtimeClasspath
    useJUnit()
    doNotTrackState("Reads the Git history and working tree of the repository, which are not declared task inputs")
}

tasks.check {
    dependsOn(upstreamHistoryTest)
}

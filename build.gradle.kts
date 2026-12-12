plugins {
    application
}

group = "com.craftlauncher"
version = "0.8.1"

repositories {
    mavenCentral()
}

val javafxVersion = "21.0.8"

/// Resolve the JavaFX platform classifier for the current OS.
val javafxPlatform: String = run {
    val os = System.getProperty("os.name").lowercase()
    val arch = System.getProperty("os.arch").lowercase()
    when {
        os.contains("win") -> "win"
        os.contains("mac") -> if (arch.contains("aarch64")) "mac-aarch64" else "mac"
        else -> if (arch.contains("aarch64")) "linux-aarch64" else "linux"
    }
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

dependencies {
    // JavaFX ships one artifact per platform. Dependencies are declared manually
    // (non-transitive) because the upstream POMs use an unresolved `${javafx.platform}`
    // classifier outside of the official JavaFX Gradle plugin.
    listOf("base", "graphics", "controls").forEach { module ->
        implementation("org.openjfx:javafx-$module:$javafxVersion:$javafxPlatform") {
            isTransitive = false
        }
    }

    // JSON parsing for version manifests and metadata.
    implementation("com.google.code.gson:gson:2.11.0")
}

application {
    mainModule = "com.craftlauncher"
    mainClass = "com.craftlauncher.Launcher"
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release = 21
}

tasks.withType<JavaExec>().configureEach {
    // Keep Chinese text rendering consistent on Windows.
    systemProperties["file.encoding"] = "UTF-8"
}

/// Builds a single runnable jar that already contains JavaFX and Gson, so users can
/// start the launcher with just `java -jar` (requires a local JDK 21+).
tasks.register<Jar>("standaloneJar") {
    group = "distribution"
    description = "Builds a single runnable jar that bundles JavaFX and Gson."
    archiveClassifier.set("standalone")

    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    manifest {
        attributes["Main-Class"] = "com.craftlauncher.Launcher"
        attributes["Implementation-Title"] = "CraftLauncher"
        attributes["Implementation-Version"] = project.version
    }

    from(sourceSets.main.get().output) {
        exclude("module-info.class")
    }
    from({
        configurations.runtimeClasspath.get().map { dependency ->
            if (dependency.isDirectory) dependency else zipTree(dependency)
        }
    }) {
        // The shaded jar runs on the classpath, so module descriptors and signatures
        // from the nested artifacts must not leak into it.
        exclude("module-info.class", "META-INF/MANIFEST.MF", "META-INF/*.SF", "META-INF/*.RSA", "META-INF/*.DSA")
    }
}

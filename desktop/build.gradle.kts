import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.kotlin.plugin.serialization")
    application
}

group = "de.zeitplaner"
version = "1.4.1"

base {
    archivesName.set("ZeitPlaner-v$version")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

// The Windows app reuses the pure Kotlin domain layer of the Android app and its unit tests.
// No Android imports live in app/src/main/java/de/zeitplaner/app/domain.
sourceSets {
    main {
        kotlin.srcDir("../app/src/main/java/de/zeitplaner/app/domain")
    }
    test {
        kotlin.srcDir("../app/src/test/java/de/zeitplaner/app/domain")
    }
}

dependencies {
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("com.formdev:flatlaf:3.5.4")
    testImplementation("junit:junit:4.13.2")
}

application {
    mainClass.set("de.zeitplaner.desktop.MainKt")
}

tasks.test {
    useJUnit()
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

tasks.jar {
    manifest {
        attributes["Main-Class"] = "de.zeitplaner.desktop.MainKt"
    }
}

val fatJar by tasks.registering(Jar::class) {
    group = "build"
    description = "Builds a runnable jar with all runtime dependencies (used for the Windows package)."
    archiveFileName.set("ZeitPlaner-${project.version}.jar")
    manifest {
        attributes["Main-Class"] = "de.zeitplaner.desktop.MainKt"
    }
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    from(sourceSets.main.get().output)
    dependsOn(configurations.runtimeClasspath)
    from({
        configurations.runtimeClasspath.get().filter { it.name.endsWith(".jar") }.map { zipTree(it) }
    }) {
        exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/MANIFEST.MF")
    }
}

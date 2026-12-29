plugins {
    id("com.diffplug.spotless") version "8.12.0" apply false
    id("com.github.spotbugs") version "6.5.15" apply false
}

/** Derives the next patch version from the last released one, e.g. "1.0.0" -> "1.0.1". */
fun nextPatchAfter(released: String): String {
    val parts = released.trim().removePrefix("v").split(".")
    require(parts.size == 3 && parts.all { it.toIntOrNull() != null }) {
        "releaseVersion in gradle.properties must be MAJOR.MINOR.PATCH, got '$released'"
    }
    return "${parts[0]}.${parts[1]}.${parts[2].toInt() + 1}"
}

val releaseVersion: String by project
val resolvedVersion = project.findProperty("version")?.toString()?.takeIf { it != "unspecified" }
    ?: "${nextPatchAfter(releaseVersion)}-SNAPSHOT"

allprojects {
    group = "com.bbrownsound"
    version = resolvedVersion
}

subprojects {
    apply(plugin = "java-library")
    apply(plugin = "checkstyle")
    apply(plugin = "jacoco")
    apply(plugin = "com.diffplug.spotless")
    apply(plugin = "com.github.spotbugs")

    repositories {
        mavenCentral()
    }

    configure<JavaPluginExtension> {
        toolchain {
            languageVersion = JavaLanguageVersion.of(25)
        }
    }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
    }

    configure<com.diffplug.gradle.spotless.SpotlessExtension> {
        java {
            googleJavaFormat()
            target("src/*/java/**/*.java")
        }
    }

    configure<CheckstyleExtension> {
        configFile = rootProject.file("config/checkstyle/checkstyle.xml")
        maxWarnings = 0
    }

    configure<com.github.spotbugs.snom.SpotBugsExtension> {
        excludeFilter = rootProject.file("config/spotbugs/exclude.xml")
    }

    tasks.withType<com.github.spotbugs.snom.SpotBugsTask>().configureEach {
        reports.create("html") { required = true }
        reports.create("xml") { required = true }
    }

    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
        finalizedBy(tasks.named("jacocoTestReport"))
    }

    tasks.named<JacocoReport>("jacocoTestReport") {
        dependsOn(tasks.named("test"))
        reports {
            xml.required = true
            html.required = true
        }
    }
}

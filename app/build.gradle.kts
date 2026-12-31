import org.gradle.internal.os.OperatingSystem

description = "The desktop app"

val javafxVersion = "27.0.1.1"

// JavaFX has separate files for each system, because part of it is native code.
val os: OperatingSystem = OperatingSystem.current()
val arm = System.getProperty("os.arch") == "aarch64"
val javafxPlatform = when {
    os.isMacOsX -> if (arm) "mac-aarch64" else "mac"
    os.isWindows -> "win"
    else -> if (arm) "linux-aarch64" else "linux"
}

dependencies {
    implementation(project(":core"))
    // Arranges the diagrams.
    implementation("org.eclipse.elk:org.eclipse.elk.alg.layered:0.12.2")
    // ELK does not start without this, and does not ask for it.
    runtimeOnly("org.eclipse.xtext:org.eclipse.xtext.xbase.lib:2.45.0")
    constraints {
        implementation("com.google.guava:guava:33.8.0-jre") {
            because("ELK accepts any version, so the build would change by itself")
        }
    }
    listOf("base", "graphics", "controls").forEach {
        implementation("org.openjfx:javafx-$it:$javafxVersion:$javafxPlatform")
    }

    testImplementation("org.junit.jupiter:junit-jupiter:6.1.3")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:6.1.3")
}

val mainClassName = "com.bbrownsound.aafviewer.app.Launcher"

/** JavaFX goes on the module path and everything else on the class path, as in the installed app. */
val runtime = configurations.runtimeClasspath
val javafxJars = files(runtime).filter { it.name.startsWith("javafx-") }
val otherJars = files(runtime).filter { !it.name.startsWith("javafx-") }

tasks.processResources {
    from(rootProject.file("samples/opentimelineio/multitrack.aaf")) {
        into("com/bbrownsound/aafviewer/app")
        rename { "sample.aaf" }
    }
    from(files(rootProject.file("NOTICE"), rootProject.file("LICENSE"))) { into("META-INF") }
    from(rootProject.file("samples/opentimelineio/LICENSE.txt")) { into("META-INF/opentimelineio") }
}

tasks.jar {
    archiveBaseName = "aaf-viewer"
    manifest.attributes("Main-Class" to mainClassName, "Implementation-Version" to project.version)
}

// Opens the app: ./gradlew :app:run --args=path/to/file.aaf
tasks.register<JavaExec>("run") {
    group = "application"
    description = "Runs the app"
    dependsOn(tasks.classes)
    classpath = sourceSets.main.get().output + otherJars
    mainClass = mainClassName
    workingDir = rootProject.projectDir
    javaLauncher = javaToolchains.launcherFor(java.toolchain)
    val modulePath = javafxJars
    jvmArgumentProviders.add {
        listOf(
            "--module-path", modulePath.asPath,
            "--add-modules", "javafx.controls",
            "--enable-native-access=javafx.graphics",
        )
    }
}

val samplesDir = rootProject.layout.projectDirectory.dir("samples")

tasks.test {
    inputs.dir(samplesDir).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("samples")
    systemProperty("aaf.samples", samplesDir.asFile.path)
    // Its example lesson has to work.
    val teachersPage = rootProject.layout.projectDirectory.file("docs/content/for-teachers.md")
    inputs.file(teachersPage).withPathSensitivity(PathSensitivity.NONE).withPropertyName("teachersPage")
    systemProperty("aaf.teachers-page", teachersPage.asFile.path)
    // Draws in memory, so the tests need no screen.
    systemProperty("glass.platform", "Headless")
    systemProperty("prism.order", "sw")
    systemProperty("aaf.screenshots", layout.buildDirectory.dir("screenshots").get().asFile.path)
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}

// Packaging. jpackage makes an app with its own Java inside, for the system it runs on:
// The result is in app/build/package.
//   ./gradlew :app:packageApp                       the app itself, without an installer
//   ./gradlew :app:packageApp -PpackageType=msi     an installer: msi, deb or rpm
// scripts/package.sh makes everything a release needs, including the disk image for macOS.

val packageLibs = tasks.register<Sync>("packageLibs") {
    into(layout.buildDirectory.dir("package-input"))
    from(tasks.jar) { into("lib") }
    from(otherJars) { into("lib") }
    from(javafxJars) { into("modules") }
}

tasks.register<Exec>("packageApp") {
    group = "distribution"
    description = "Packages the app with its own Java"
    dependsOn(packageLibs)
    val type = providers.gradleProperty("packageType").getOrElse("app-image")
    val packaging = layout.projectDirectory.dir("packaging").asFile
    val input = packageLibs.get().destinationDir
    val output = layout.buildDirectory.dir("package/$type").get().asFile
    val jpackage = javaToolchains.launcherFor(java.toolchain).map {
        it.metadata.installationPath.file("bin/jpackage" + if (os.isWindows) ".exe" else "").asFile.path
    }
    val icon = if (os.isMacOsX) "icon.icns" else if (os.isWindows) "icon.ico" else "icon.png"

    // Installers accept only numbers, so 1.2.3-SNAPSHOT becomes 1.2.3.
    val version = project.version.toString().substringBefore("-")
    val resources = layout.buildDirectory.dir("package-resources").get().asFile

    val options = mutableListOf(
        "--type", type,
        "--dest", output.path,
        // Linux package and command names have no capitals or spaces.
        "--name", if (os.isLinux) "aaf-viewer" else "AAF Viewer",
        // jpackage refuses 0.x on macOS. The real version is in packaging/mac/Info.plist.
        "--app-version", if (os.isMacOsX) version.replace(Regex("^0\\."), "1.") else version,
        "--vendor", "brbrown25",
        "--copyright", "Copyright 2026 brbrown25",
        "--description", "See what is inside an AAF file",
        "--icon", File(packaging, icon).path,
        "--input", File(input, "lib").path,
        "--main-jar", tasks.jar.get().archiveFileName.get(),
        "--main-class", mainClassName,
        "--module-path", File(input, "modules").path,
        "--add-modules", "javafx.controls,java.desktop,java.logging,java.xml",
        "--jlink-options", "--strip-native-commands --strip-debug --no-man-pages --no-header-files --compress zip-6",
        "--java-options", "--enable-native-access=javafx.graphics",
    )
    if (type != "app-image" || os.isMacOsX) {
        options += listOf("--file-associations", File(packaging, "aaf.properties").path)
    }
    if (os.isMacOsX) {
        options += listOf("--mac-package-identifier", "com.bbrownsound.aafviewer", "--resource-dir", resources.path)
    }
    if (type != "app-image") {
        options += listOf("--license-file", rootProject.file("LICENSE").path)
        options += listOf("--about-url", "https://github.com/brbrown25/aaf-viewer")
        if (os.isWindows) {
            // Installs for the current user, which needs no administrator.
            options += listOf(
                "--win-per-user-install", "--win-menu", "--win-shortcut-prompt", "--win-dir-chooser",
                "--win-upgrade-uuid", "7d0c6c52-5b8e-4c0e-9a3f-2f1f6a5e8b41",
            )
        } else if (os.isLinux) {
            options += listOf("--linux-shortcut", "--linux-menu-group", "AudioVideo", "--linux-app-category", "video")
        }
    }

    // jpackage does not replace an app that is already there.
    doFirst {
        output.deleteRecursively()
        resources.mkdirs()
        val plist = File(packaging, "mac/Info.plist").readText().replace("<string>REAL_VERSION<", "<string>$version<")
        File(resources, "Info.plist").writeText(plist)
    }
    commandLine(listOf(jpackage.get()) + options)
}

description = "Reads AAF files: container, object tree, dictionary and typed property values"

dependencies {
    // Reads the Compound File container that AAF files are stored in.
    implementation("org.apache.poi:poi:5.4.1")

    testImplementation("org.junit.jupiter:junit-jupiter:6.1.3")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:6.1.3")
}

val samplesDir = rootProject.layout.projectDirectory.dir("samples")

tasks.test {
    inputs.dir(samplesDir).withPathSensitivity(PathSensitivity.RELATIVE).withPropertyName("samples")
    systemProperty("aaf.samples", samplesDir.asFile.path)
}

tasks.jacocoTestCoverageVerification {
    dependsOn(tasks.jacocoTestReport)
    violationRules {
        rule {
            limit {
                minimum = "0.80".toBigDecimal()
            }
        }
    }
}

tasks.check {
    dependsOn(tasks.jacocoTestCoverageVerification)
}

// Prints a file's whole object tree: ./gradlew -q :core:dump --args=path/to/file.aaf
tasks.register<JavaExec>("dump") {
    group = "application"
    description = "Prints the object tree of an AAF file"
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass = "com.bbrownsound.aafviewer.core.AafDump"
    workingDir = rootProject.projectDir
    javaLauncher = javaToolchains.launcherFor(java.toolchain)
}

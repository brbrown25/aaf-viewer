description = "Reads AAF files: container, object tree, dictionary and typed property values"

dependencies {
    // Reads the Compound File container that AAF files are stored in.
    implementation("org.apache.poi:poi:6.0.0") {
        // Only other parts of POI use these, such as the ones for spreadsheets.
        exclude(group = "commons-codec", module = "commons-codec")
        exclude(group = "org.apache.commons", module = "commons-collections4")
        exclude(group = "org.apache.commons", module = "commons-math3")
        exclude(group = "com.zaxxer", module = "SparseBitSet")
    }
    constraints {
        implementation("org.apache.logging.log4j:log4j-api:2.26.1") {
            because("POI asks for a version affected by GHSA-qv9r-c865-cp47")
        }
    }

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

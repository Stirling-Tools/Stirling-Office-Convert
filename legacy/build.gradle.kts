plugins {
    `java-library`
    `maven-publish`
}

dependencies {
    api(project(":core"))
    implementation(libs.poi.scratchpad)
    // direct so Maven consumers also get the patched version POI pulls in
    implementation(libs.log4j.api)

    testImplementation(testFixtures(project(":core")))
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

base {
    archivesName.set("stirling-office-convert-legacy")
}

// Tests that look for leftover temporary files need a folder no other module writes to
tasks.test {
    val tmp = layout.buildDirectory.dir("tmp/test-java-io-tmpdir").get().asFile
    systemProperty("java.io.tmpdir", tmp.absolutePath)
    doFirst {
        tmp.deleteRecursively()
        tmp.mkdirs()
    }
}

tasks.jar {
    manifest {
        attributes("Automatic-Module-Name" to "stirling.software.officeconvert.legacy")
    }
}

publishing.publications.named<MavenPublication>("mavenJava") {
    artifactId = "stirling-office-convert-legacy"
    pom {
        name.set("Stirling Office Convert Legacy")
        description.set("Legacy PowerPoint (.ppt) output for Stirling Office Convert, through Apache POI")
    }
}

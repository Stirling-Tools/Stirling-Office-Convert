plugins {
    `java-library`
    `maven-publish`
}

dependencies {
    api(libs.pdfbox)
    implementation(project(":core"))
    api(project(":topdf"))
    implementation(libs.verapdf.validation.model)
    // direct so Maven consumers also get the patched versions veraPDF pulls in
    implementation(libs.jackson.core)
    implementation(libs.jackson.databind)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.jai.imageio.jpeg2000)
    testImplementation(libs.poi.ooxml)
    testRuntimeOnly(libs.junit.platform.launcher)
}

base {
    archivesName.set("stirling-office-convert-pdfa")
}

tasks.jar {
    manifest {
        attributes("Automatic-Module-Name" to "stirling.software.officeconvert.pdfa")
    }
}

publishing.publications.named<MavenPublication>("mavenJava") {
    artifactId = "stirling-office-convert-pdfa"
    pom {
        name.set("Stirling Office Convert PDF/A")
        description.set("PDF to PDF/A (1a, 1b, 2a, 2b, 2u, 3a, 3b, 3u, 4) in plain Java on Apache PDFBox")
    }
}

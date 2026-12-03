import stirling.software.gradle.FatJar
import stirling.software.gradle.Shrink

plugins {
    application
}

dependencies {
    implementation(project(":core"))
    implementation(project(":topdf"))
    implementation(project(":legacy"))

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.poi.ooxml)
    testImplementation(libs.poi.scratchpad)
    testRuntimeOnly(libs.junit.platform.launcher)
}

application {
    mainClass.set("stirling.software.officeconvert.app.App")
}

val mergeServices = FatJar.registerMergeServices(project)

tasks.named<Jar>("jar") {
    archiveFileName.set("stirling-office-convert-app-unshrunk.jar")
    destinationDirectory.set(layout.buildDirectory.dir("unshrunk"))
    manifest {
        attributes("Main-Class" to "stirling.software.officeconvert.app.App")
    }
    dependsOn(":cli:extraLicences")
    FatJar.bundleRuntime(this, mergeServices, project(":cli").layout.buildDirectory.dir("extra-licences"))
}

val proguard by configurations.creating

dependencies {
    proguard(libs.proguard.base)
    constraints {
        listOf(libs.log4j.api, libs.log4j.core, libs.org.json).forEach { proguard(it) }
    }
}

Shrink.register(project, "stirling-office-convert-app.jar", "stirling.software.officeconvert.app.App", proguard, mergeServices)

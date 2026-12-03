package stirling.software.gradle

import org.gradle.api.Project
import org.gradle.api.Task
import org.gradle.api.file.RegularFile
import org.gradle.api.provider.Provider
import org.gradle.api.tasks.Exec
import org.gradle.api.tasks.JavaExec
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskProvider
import org.gradle.jvm.tasks.Jar
import org.gradle.jvm.toolchain.JavaLanguageVersion
import org.gradle.jvm.toolchain.JavaToolchainService
import org.gradle.process.CommandLineArgumentProvider

class Shrink {

    static TaskProvider<Jar> register(Project project, String fileName, String mainClass, Object proguardClasspath,
                                      TaskProvider<Task> mergeServices) {
        def launcher = project.extensions.getByType(JavaToolchainService).launcherFor {
            it.languageVersion.set(JavaLanguageVersion.of(25))
        }
        def unshrunk = project.tasks.named('jar', Jar).flatMap { it.archiveFile }
        def rules = project.layout.projectDirectory.file('proguard.pro')
        def services = project.layout.buildDirectory.file('proguard/services.pro')
        def jdk = project.layout.buildDirectory.dir('jdk-classes')
        def shrunk = project.layout.buildDirectory.file("proguard/${fileName}")

        def jdkClasses = project.tasks.register('jdkClasses', Exec) { Exec task ->
            def home = launcher.map { it.metadata.installationPath.asFile }
            task.inputs.property('jdk', launcher.map { it.metadata.javaRuntimeVersion })
            task.outputs.dir(jdk)
            task.doFirst { jdk.get().asFile.deleteDir() }
            task.executable(home.get().toPath().resolve('bin/jimage').toFile())
            task.args('extract', '--include', 'regex:.*\\.class', '--dir', jdk.get().asFile,
                home.get().toPath().resolve('lib/modules').toFile())
        }

        def proguardJar = project.tasks.register('proguardJar', JavaExec) { JavaExec task ->
            task.dependsOn(jdkClasses, mergeServices)
            task.inputs.file(unshrunk).withPathSensitivity(PathSensitivity.NONE)
            task.inputs.file(rules).withPathSensitivity(PathSensitivity.NONE)
            task.inputs.dir(mergeServices.map { it.outputs.files.singleFile }).withPathSensitivity(PathSensitivity.RELATIVE)
            task.inputs.dir(jdk).withPathSensitivity(PathSensitivity.RELATIVE)
            task.outputs.file(shrunk)
            task.outputs.cacheIf { true }
            task.classpath = project.files(proguardClasspath)
            task.mainClass.set('proguard.ProGuard')
            task.javaLauncher.set(launcher)
            task.maxHeapSize = '2g'
            task.doFirst {
                def providers = new File(mergeServices.get().outputs.files.singleFile, 'META-INF/services')
                    .listFiles().toList().collectMany { it.readLines() }.collect { it.trim() }.findAll { !it.isEmpty() }
                    .toSorted().unique()
                def file = services.get().asFile
                file.parentFile.mkdirs()
                file.text = providers.collect { "-keep class ${it} { *; }\n" }.join('')
                shrunk.get().asFile.delete()
            }
            task.argumentProviders.add({
                def modules = (jdk.get().asFile.listFiles() ?: new File[0]).findAll { it.directory }.sort { it.name }
                ['-injars', "${unshrunk.get().asFile}(!META-INF/versions/**)".toString(), '-outjars', shrunk.get().asFile.path] +
                    modules.collectMany { ['-libraryjars', "${it}(**.class,!module-info.class)".toString()] } +
                    ["@${rules.asFile}".toString(), "@${services.get().asFile}".toString()]
            } as CommandLineArgumentProvider)
        }

        def shrunkJar = project.tasks.register('shrunkJar', Jar) { Jar task ->
            task.dependsOn(proguardJar)
            task.archiveFileName.set(fileName)
            task.destinationDirectory.set(project.layout.buildDirectory.dir('libs'))
            task.manifest.attributes('Main-Class': mainClass)
            task.from({ project.zipTree(shrunk.get().asFile) }) { it.exclude('META-INF/MANIFEST.MF') }
        }

        project.tasks.named('jar').configure { it.finalizedBy(shrunkJar) }
        project.tasks.named('assemble').configure { it.dependsOn(shrunkJar) }
        shrunkJar
    }
}

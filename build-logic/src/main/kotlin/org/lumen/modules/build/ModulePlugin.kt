// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.modules.build

import java.io.File
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/**
 * Plugin lumen.module: one Gradle project per module folder (apps/modules/<id>, template/module), named :<id>.
 *   :<id>:assemble   the unsigned APK build/apks/<id>.apk (the recipe app.layers, then ModuleApk)
 *   :<id>:coreLevel  the level of Lumen Core that it needs, `min_core` of the catalog ([CoreLevels])
 *   :<id>:check      the module's own tests (lumen.tests, TestsPlugin)
 *   :<id>:mutants    whether they see what test/faults.txt breaks on purpose
 *   :<id>:ready      all that a pull request with it is asked, and the two tables that repeat what it says are written: README.md and checks/places.txt
 * Settings: ANDROID_HOME (or ANDROID_SDK_ROOT, -Plumen.sdk), -Plumen.buildTools (36.0.0), -Plumen.platform (android-34).
 */
class ModulePlugin : Plugin<Project> {
    override fun apply(project: Project) {
        val root = project.rootDir
        val lumenOs = LumenOs.of(project)
        val work = File(root, "build/modules/${project.name}")
        project.pluginManager.apply("base")
        val sdkPath = (project.findProperty("lumen.sdk") as String?) ?: System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT") ?: ""
        val tools = (project.findProperty("lumen.buildTools") as String?) ?: System.getenv("LUMEN_BUILD_TOOLS") ?: "36.0.0"
        val api = (project.findProperty("lumen.platform") as String?) ?: System.getenv("LUMEN_PLATFORM") ?: "android-34"
        val recipe = project.file("app.layers")
        val tree = project.tasks.register("moduleTree", ModuleTreeTask::class.java) {
            description = "the sources of ${project.name} as its recipe puts them together (build/modules/${project.name}/tree)"
            places.set(project.provider {
                try { Recipe(root, lumenOs, recipe).assemble().mapValues { it.value.path } }
                catch (e: IllegalArgumentException) { throw GradleException("${recipe.relativeTo(root).path}:\n${e.message}", e) }
            })
            files.from(places.map { it.values })
            this.tree.set(File(work, "tree"))
            lock.set(File(lumenOs, "inputs.lock"))
            kept.set(File(root, "build/inputs"))
        }
        // each comes alone, so what a library needs while it runs has to be named too
        val libraries = project.configurations.create("moduleLibraries") { isCanBeConsumed = false; isTransitive = false }
        libraries.dependencies.addAllLater(project.provider { Recipe(root, lumenOs, recipe).libraries().map { project.dependencies.create(project.library(it)) } })
        val apk = project.tasks.register("moduleApk", ModuleApkTask::class.java) {
            group = "lumen"
            description = "the unsigned APK of ${project.name} (build/apks/${project.name}.apk)"
            this.tree.set(tree.flatMap { it.tree })
            this.libraries.from(libraries)
            hiddenApi.set(File(root, "build-logic/hidden-api.txt"))
            sdk.set(sdkPath)
            buildTools.set(tools)
            platform.set(api)
            jdk.set(System.getProperty("java.home"))
            cache.set(File(root, "build/sdk"))
            this.work.set(File(work, "apk"))
            this.apk.set(File(root, "build/apks/${project.name}.apk"))
        }
        project.tasks.named("assemble").configure { dependsOn(apk) }
        val core = project.tasks.register("coreLevel", CoreLevelTask::class.java) {
            dependsOn(apk)
            group = "verification"
            description = "the level of Lumen Core that ${project.name} needs, out of its finished classes (build/modules/${project.name}/${CoreLevelTask.FILE})"
            this.root.set(root)
            this.lumenOs.set(lumenOs)
            moduleDir.set(project.projectDir)
            moduleName.set(project.name)
        }
        project.tasks.named("check").configure { dependsOn(core) }
        project.pluginManager.apply(TestsPlugin::class.java)
        project.tasks.register(READY) {
            group = "verification"
            description = "all that a pull request with ${project.name} is asked. Writes README.md and checks/places.txt"
            dependsOn("assemble", "check", "mutants", ":checkModules", ":checkStore", ":checkLumenOs")
        }
    }

    companion object { const val READY = "ready" }
}

/** group:name:version of a library of gradle/libs.versions.toml. */
internal fun Project.library(alias: String): String = rootProject.extensions.getByType(VersionCatalogsExtension::class.java).named("libs").findLibrary(alias)
    .orElseThrow { GradleException("gradle/libs.versions.toml has no library $alias") }.get().toString()

/** The files of one module package before it is built, each from where its recipe has it. */
@DisableCachingByDefault(because = "it copies some files")
abstract class ModuleTreeTask : DefaultTask() {
    /** A path in the package, and the file that comes there. */
    @get:Input abstract val places: MapProperty<String, String>
    @get:InputFiles @get:PathSensitive(PathSensitivity.NONE) abstract val files: ConfigurableFileCollection
    /** Where Lumen OS says from where the files come that Git does not hold, and where they stay here. */
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val lock: RegularFileProperty
    @get:Internal abstract val kept: Property<File>
    @get:OutputDirectory abstract val tree: DirectoryProperty

    @TaskAction
    fun assemble() {
        val to = tree.get().asFile.apply { deleteRecursively() }
        for ((rel, src) in places.get()) File(src).copyTo(File(to, rel))
        KernelModules(lock.get().asFile, kept.get()).bring(to)
    }
}

@DisableCachingByDefault(because = "the packages stay on the computer that needs them")
abstract class ModuleApkTask : DefaultTask() {
    @get:InputDirectory @get:PathSensitive(PathSensitivity.RELATIVE) abstract val tree: DirectoryProperty
    /** The libraries of others whose classes the package gets. */
    @get:Classpath abstract val libraries: ConfigurableFileCollection
    @get:InputFile @get:PathSensitive(PathSensitivity.NONE) abstract val hiddenApi: RegularFileProperty
    @get:Input abstract val sdk: Property<String>
    @get:Input abstract val buildTools: Property<String>
    @get:Input abstract val platform: Property<String>
    @get:Input abstract val jdk: Property<String>
    /** What all modules share: Android's java.base for the compiler. */
    @get:Internal abstract val cache: Property<File>
    @get:OutputDirectory abstract val work: DirectoryProperty
    @get:OutputFile abstract val apk: RegularFileProperty

    @TaskAction
    fun build() {
        if (sdk.get().isEmpty()) throw GradleException("set ANDROID_HOME to an Android SDK")
        val to = apk.get().asFile
        try {
            ModuleApk(File(sdk.get()), buildTools.get(), platform.get(), File(jdk.get()), cache.get(), hiddenApi.get().asFile) { logger.lifecycle(it) }.build(tree.get().asFile, libraries.files.sorted(), work.get().asFile, to)
        } catch (e: IllegalStateException) {
            throw GradleException("${to.nameWithoutExtension}: ${e.message}", e)
        }
    }
}

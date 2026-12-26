// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.modules.build

import java.io.File
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Exec
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction

/**
 * Plugin lumen.module: one Gradle project per module folder (apps/modules/<id>, template/module), named :<id>.
 *   :<id>:assemble   the unsigned APK build/apks/<id>.apk (the recipe app.layers, then ModuleApk)
 *   :<id>:check      the module's own tests (lumen.tests, TestsPlugin)
 *   :<id>:mutants    whether they see what test/faults.txt breaks on purpose
 * Settings: ANDROID_HOME (or ANDROID_SDK_ROOT, -Plumen.sdk), -Plumen.buildTools (36.0.0), -Plumen.platform (android-34).
 */
class ModulePlugin : Plugin<Project> {
    override fun apply(project: Project) {
        val root = project.rootDir
        project.pluginManager.apply("base")
        val sdkPath = (project.findProperty("lumen.sdk") as String?) ?: System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT") ?: ""
        val tools = (project.findProperty("lumen.buildTools") as String?) ?: System.getenv("LUMEN_BUILD_TOOLS") ?: "36.0.0"
        val api = (project.findProperty("lumen.platform") as String?) ?: System.getenv("LUMEN_PLATFORM") ?: "android-34"
        val tree = project.tasks.register("moduleTree", ModuleTreeTask::class.java) {
            description = "the sources of ${project.name} as its recipe puts them together (build/modules/${project.name}/tree)"
            moduleDir.set(project.projectDir)
            repoRoot.set(root)
            this.tree.set(File(root, "build/modules/${project.name}/tree"))
        }
        val apk = project.tasks.register("moduleApk", ModuleApkTask::class.java) {
            dependsOn(tree)
            group = "lumen"
            description = "the unsigned APK of ${project.name} (build/apks/${project.name}.apk)"
            moduleDir.set(project.projectDir)
            repoRoot.set(root)
            moduleName.set(project.name)
            sdk.set(sdkPath)
            buildTools.set(tools)
            platform.set(api)
        }
        project.tasks.named("assemble").configure { dependsOn(apk) }
        project.pluginManager.apply(TestsPlugin::class.java)
        // the modules whose tests are scripts still
        val java = System.getProperty("java.home")
        val run = File(project.projectDir, "test/run.sh")
        if (run.isFile) {
            val host = project.tasks.register("hostTest", Exec::class.java) {
                group = "verification"
                description = "the host test of ${project.name} (test/run.sh)"
                workingDir = root
                environment("JAVA_HOME", java)
                commandLine("sh", run.path)
            }
            project.tasks.named("check").configure { dependsOn(host) }
        }
        val mutate = File(project.projectDir, "test/mutate.sh")
        if (mutate.isFile) project.tasks.register("mutants", Exec::class.java) {
            group = "verification"
            description = "the mutation check of ${project.name} (test/mutate.sh)"
            workingDir = root
            environment("JAVA_HOME", java)
            commandLine("sh", mutate.path)
        }
    }
}

/** The files of one module package before it is built, each from where its recipe has it. */
abstract class ModuleTreeTask : DefaultTask() {
    @get:Internal abstract val moduleDir: Property<File>
    @get:Internal abstract val repoRoot: Property<File>
    @get:Internal abstract val tree: Property<File>

    init {
        outputs.upToDateWhen { false }
    }

    @TaskAction
    fun assemble() {
        val recipe = File(moduleDir.get(), "app.layers")
        val files = try { Recipe(repoRoot.get(), recipe).assemble() } catch (e: IllegalArgumentException) {
            throw GradleException("${recipe.relativeTo(repoRoot.get()).path}:\n${e.message}", e)
        }
        tree.get().deleteRecursively()
        for ((rel, src) in files) src.copyTo(File(tree.get(), rel), overwrite = true)
    }
}

abstract class ModuleApkTask : DefaultTask() {
    @get:Internal abstract val moduleDir: Property<File>
    @get:Internal abstract val repoRoot: Property<File>
    @get:Internal abstract val moduleName: Property<String>
    @get:Internal abstract val sdk: Property<String>
    @get:Internal abstract val buildTools: Property<String>
    @get:Internal abstract val platform: Property<String>

    init {
        outputs.upToDateWhen { false }
    }

    @TaskAction
    fun build() {
        val root = repoRoot.get()
        val id = moduleName.get()
        val recipe = Recipe(root, File(moduleDir.get(), "app.layers"))
        val work = File(root, "build/modules/$id")
        val tree = File(work, "tree")
        if (sdk.get().isEmpty()) throw GradleException("set ANDROID_HOME to an Android SDK")
        val maker = ModuleApk(File(sdk.get()), buildTools.get(), platform.get(), File(System.getProperty("java.home")),
            File(root, "build/sdk"), File(root, "build-logic/hidden-api.txt")) { logger.lifecycle(it) }
        val manifest = File(tree, "AndroidManifest.xml").takeIf { it.isFile }?.readText() ?: ""
        val code = if ("android:versionCode" in manifest) "1" else recipe.versionCode ?: "1"
        val name = if ("android:versionName" in manifest) "1.0" else recipe.versionName ?: "1.0"
        try {
            maker.build(tree, File(work, "apk"), File(root, "build/apks/$id.apk"), code, name)
        } catch (e: IllegalStateException) {
            throw GradleException("$id: ${e.message}", e)
        }
    }
}

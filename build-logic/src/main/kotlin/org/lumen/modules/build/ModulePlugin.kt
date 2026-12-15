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
 *   :<id>:hostTest   the module's own host test, test/run.sh (part of check)
 *   :<id>:mutants    the module's mutation check, test/mutate.sh or test/mutate.py, when it has one
 * Settings: ANDROID_HOME (or ANDROID_SDK_ROOT, -Plumen.sdk), -Plumen.buildTools (36.0.0), -Plumen.platform (android-34).
 */
class ModulePlugin : Plugin<Project> {
    override fun apply(project: Project) {
        val root = project.rootDir
        project.layout.buildDirectory.set(File(root, "build/modules/${project.name}"))
        project.pluginManager.apply("base")
        val sdkPath = (project.findProperty("lumen.sdk") as String?) ?: System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT") ?: ""
        val tools = (project.findProperty("lumen.buildTools") as String?) ?: System.getenv("LUMEN_BUILD_TOOLS") ?: "36.0.0"
        val api = (project.findProperty("lumen.platform") as String?) ?: System.getenv("LUMEN_PLATFORM") ?: "android-34"
        val apk = project.tasks.register("moduleApk", ModuleApkTask::class.java) {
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
        val mutSh = File(project.projectDir, "test/mutate.sh")
        val mutPy = File(project.projectDir, "test/mutate.py")
        project.tasks.register("mutants", Exec::class.java) {
            group = "verification"
            description = "the mutation check of ${project.name} (test/mutate.sh or test/mutate.py)"
            workingDir = root
            environment("JAVA_HOME", java)
            when {
                mutSh.isFile -> commandLine("sh", mutSh.path)
                mutPy.isFile -> commandLine("python3", "-B", mutPy.path)
                else -> commandLine("sh", "-c", "echo '${project.name}: no mutation check (test/mutate.sh)'")
            }
        }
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
        val recipeFile = File(moduleDir.get(), "app.layers")
        val recipe = try { Recipe(root, recipeFile) } catch (e: IllegalArgumentException) { throw GradleException(e.message ?: "", e) }
        val files = try { recipe.assemble() } catch (e: IllegalArgumentException) {
            throw GradleException("${recipeFile.relativeTo(root).path}:\n${e.message}", e)
        }
        val work = File(root, "build/modules/$id")
        val tree = File(work, "tree")
        tree.deleteRecursively()
        for ((rel, src) in files) src.copyTo(File(tree, rel), overwrite = true)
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

// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.modules.build

import java.io.File
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault

/** The names of a new module, all of them out of its folder name [id], `scene-light`, and what people call it, `Scene light`. */
internal class ModuleNames(val id: String, val title: String) {
    /** The last word of the package: scenelight. */
    val pkg = id.replace("-", "")
    /** The beginning of its texts and its rows: scene_light. */
    val prefix = id.replace("-", "_")
    /** The beginning of its classes: SceneLight. */
    val type = id.split("-").joinToString("") { it.replaceFirstChar(Char::uppercase) }

    init {
        require(Regex("[a-z][a-z0-9]*(-[a-z0-9]+)*").matches(id) && id.length in 3..40) { "-Pid is lower case words with a - between them, such as scene-light, not \"$id\"" }
        require(id != "example" && id != "template") { "$id is the name of the template" }
        require(Regex("[A-Za-z0-9][A-Za-z0-9 ]{1,39}").matches(title)) { "-Pname is what people see, in English and short, such as \"Scene light\", not \"$title\"" }
    }

    /** A text of the template, or one of its paths, for this module. */
    fun of(text: String): String = RULES.fold(text) { now, (what, how) -> now.replace(what) { how(this) } }

    private companion object {
        val RULES: List<Pair<Regex, (ModuleNames) -> String>> = listOf(
            Regex("template/module") to { "apps/modules/${it.id}" },
            Regex(":template:") to { ":${it.id}:" },
            Regex("(?<=org[./]lumen[./]module[./])example\\b") to { it.pkg },
            Regex("LumenModuleExample") to { "LumenModule${it.type}" },
            Regex("Example module|Пример модуля") to { it.title },
            Regex("\\bExample(?=[A-Z])|(?<=\\bLumen)Example\\b") to { it.type },
            Regex("\\bexample(?=_|\\b)") to { it.prefix })
    }
}

/** `newModule -Pid=scene-light "-Pname=Scene light"`: a new module in apps/modules, made of template/module, with every name in it set. It builds, passes its tests and has all that the Store asks for. */
@DisableCachingByDefault(because = "it writes sources")
abstract class NewModule : DefaultTask() {
    @get:Internal abstract val root: Property<File>
    @get:Internal abstract val id: Property<String>
    @get:Internal abstract val title: Property<String>

    @TaskAction
    fun make() {
        val names = try { ModuleNames(id.orNull.orEmpty(), title.orNull.orEmpty()) } catch (e: IllegalArgumentException) { throw GradleException("${e.message}", e) }
        val to = File(root.get(), "apps/modules/${names.id}")
        if (to.exists()) throw GradleException("$to is there already")
        val taken = File(root.get(), "apps/modules").listFiles().orEmpty().firstOrNull { it.name.replace("-", "") == names.pkg }
        if (taken != null) throw GradleException("${taken.name} has the package org.lumen.module.${names.pkg} already")
        val files = copy(File(root.get(), "template/module"), to, names)
        logger.lifecycle("apps/modules/${names.id}: $files files\n" +
            "  ./gradlew :${names.id}:assemble :${names.id}:check     builds and tests it, the package is build/apks/${names.id}.apk\n" +
            "  ./gradlew checkStore -Pupdate                 writes its line into README.md\n" +
            "docs/NEW_MODULE.md goes on from here.")
    }

    internal companion object {
        /** Every file of [template] but its README, each name set. Returns how many. */
        fun copy(template: File, to: File, names: ModuleNames): Int {
            val files = template.walkTopDown().onEnter { it.name != "build" }.filter { it.isFile && !(it.name == "README.md" && it.parentFile == template) && it.name != ".DS_Store" }.toList()
            for (file in files) {
                val place = File(to, names.of(file.relativeTo(template).invariantSeparatorsPath)).apply { parentFile.mkdirs() }
                if (file.extension == "png") file.copyTo(place) else place.writeText(names.of(file.readText()))
            }
            return files.size
        }
    }
}

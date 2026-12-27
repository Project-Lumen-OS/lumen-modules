// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.modules.build

import java.io.File
import java.nio.file.Files
import java.util.zip.ZipFile
import javax.inject.Inject
import org.gradle.api.DefaultTask
import org.gradle.api.Plugin
import org.gradle.api.Project
import org.gradle.api.artifacts.transform.InputArtifact
import org.gradle.api.artifacts.transform.TransformAction
import org.gradle.api.artifacts.transform.TransformOutputs
import org.gradle.api.artifacts.transform.TransformParameters
import org.gradle.api.attributes.Attribute
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileCollection
import org.gradle.api.file.FileSystemLocation
import org.gradle.api.plugins.JavaBasePlugin
import org.gradle.api.provider.MapProperty
import org.gradle.api.provider.Provider
import org.gradle.api.services.BuildService
import org.gradle.api.services.BuildServiceParameters
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.SourceSet
import org.gradle.api.tasks.SourceSetContainer
import org.gradle.api.tasks.TaskAction
import org.gradle.api.tasks.TaskProvider
import org.gradle.api.tasks.compile.JavaCompile
import org.gradle.api.tasks.testing.Test
import org.gradle.api.tasks.testing.TestDescriptor
import org.gradle.api.tasks.testing.TestListener
import org.gradle.api.tasks.testing.TestResult
import org.gradle.api.tasks.testing.logging.TestExceptionFormat
import org.gradle.api.tasks.testing.logging.TestLogEvent
import org.gradle.work.DisableCachingByDefault

/**
 * Plugin lumen.tests: the tests of a project, on a computer and without a projector (docs/TESTING.md). The plugin lumen.module brings it to every module.
 *   test/java         JUnit 5, for plain classes, and with Rhino for the JavaScript of a page: the task `test`
 *   test/lumen-os     JUnit 5 as well, over the finished menus and the Store of Lumen OS: the task `lumenOsTest`, a part of `checkLumenOs` and not of `check`
 *   test/robolectric  JUnit 4 with Robolectric, for classes that need Android 14: the task `robolectricTest`, with the texts and pictures of the finished package
 *   test/faults.txt   what is broken on purpose, to ask whether the tests see it: the task `mutants` ([PlantedFaults])
 * A test names a class and has it: the compiler takes it out of the sources that the recipe of the module puts together, then out of the shared modules of Lumen OS, Lumen Core
 * among them. A test reads a file with ModuleFiles (tools/testkit).
 */
abstract class TestsPlugin @Inject constructor() : Plugin<Project> {
    override fun apply(project: Project) = Tests(project).register()
}

private class Tests(private val project: Project) {
    private val root = project.rootDir
    private val module = File(project.projectDir, "app.layers").isFile
    private val work = File(root, "build/modules/${project.name}")
    private val kit = File(root, "tools/testkit/src")
    private val lumenOs = LumenOs.of(project)
    private val androidKit = File(lumenOs, "apps/core/lumen-testkit/robolectric")
    private val sets: SourceSetContainer

    init {
        project.layout.buildDirectory.set(work)
        project.pluginManager.apply(JavaBasePlugin::class.java)
        sets = project.extensions.getByType(SourceSetContainer::class.java)
    }

    /** Where the compiler looks for a class that a test names: the module as its package has it, then the shared modules. */
    private fun sources(): FileCollection {
        val shared = (File(lumenOs, "apps/core").listFiles() ?: emptyArray()).map { File(it, "src") }.filter { it.isDirectory }.sorted()
        val own = if (module) project.files(File(work, "tree/src")).builtBy(project.tasks.named("moduleTree")) else project.files()
        return own + project.files(kit, shared)
    }

    fun register() {
        val plain = project.file("test/java")
        val android = project.file("test/robolectric")
        val runs = ArrayList<FaultRun>()
        if (plain.isDirectory) runs += plainTests("test", "the JUnit tests of ${project.name} (test/java)", plain)
        val asksLumenOs = project.file("test/lumen-os")
        if (asksLumenOs.isDirectory) lumenOsTests(asksLumenOs)
        if (android.isDirectory) runs += androidTests(android)
        faults(runs)
    }

    private fun lumenOsTests(folder: File) {
        val menus = File(lumenOs, LumenOsMenus.PLACE)
        val names = project.tasks.register("menuNames", MenuNames::class.java) {
            sources.from(project.fileTree(File(lumenOs, "apps/core")) { include("*/src/**/*.java") })
            output.set(File(work, "menuNames"))
        }
        val more = project.files(File(lumenOs, "apps/store/src"), names)
        plainTests("lumenOsTest", "the rows and pictures of the modules in the menus and the Store of Lumen OS (test/lumen-os)", folder, part = false, more).task.configure {
            dependsOn(":lumenOsMenus")
            val update = StorePlugin.updates(project)
            systemProperty("lumen.menus", menus.path)
            inputs.dir(menus).withPropertyName("menus").withPathSensitivity(PathSensitivity.RELATIVE)
            inputs.property("update", update)
            jvmArgumentProviders.add { listOf("-Dlumen.update=${update.get()}") }
        }
    }

    private fun plainTests(name: String, what: String, folder: File, part: Boolean = true, more: FileCollection = project.files()): FaultRun {
        val set = sets.create(name) { java.setSrcDirs(listOf(folder)); resources.setSrcDirs(emptyList<Any>()) }
        library(set, "org.junit.jupiter:junit-jupiter")
        library(set, library("truth"))
        library(set, library("rhino"))
        val from = sources() + more
        compile(set, from)
        val task = test(name, what, set, part)
        return FaultRun(set, from, emptyMap(), task)
    }

    private fun androidTests(folder: File): FaultRun {
        val set = sets.create("robolectricTest") {
            java.setSrcDirs(listOf(folder, androidKit))
            // from the kit only what every such test has, the rest when a test names it
            java.exclude { it.file.startsWith(androidKit) && !it.isDirectory && it.name !in listOf("HeldThreads.java", "Hangs.java") }
            resources.setSrcDirs(listOf(androidKit))
            resources.include("robolectric.properties", "META-INF/services/*")
        }
        // the classes are compiled against the plain jar, because in the instrumented one every class of Android has methods of Robolectric. It stands last where the tests run:
        // JUnit looks at the test classes before Robolectric gives them its own Android
        val plainAndroid = single("androidAll", "android-all-34")
        val instrumented = single("robolectricAndroidAll", "robolectric-android-34")
        library(set, library("junit4"))
        library(set, library("robolectric"))
        library(set, "org.junit.platform:junit-platform-launcher")
        library(set, library("truth"))
        project.dependencies.add(set.runtimeOnlyConfigurationName, "org.junit.vintage:junit-vintage-engine")
        val described = project.tasks.register("robolectricConfig", RobolectricConfig::class.java) {
            dependsOn(project.tasks.named("moduleApk"))
            // the package as it is finished, but for its code: resources, texts, manifest and assets are the real ones
            values.put("android_merged_manifest", File(work, "tree/AndroidManifest.xml").path)
            values.put("android_merged_assets", File(work, "tree/assets").path)
            values.put("android_resource_apk", File(work, "apk/base.apk").path)
            place.set(File(work, "robolectric"))
        }
        set.compileClasspath = project.files(plainAndroid, set.compileClasspath)
        set.runtimeClasspath = project.files(set.output, described, set.runtimeClasspath, plainAndroid)
        val from = sources() + project.files(File(work, "apk/gen")).builtBy(project.tasks.named("moduleApk")) + project.files(androidKit)
        compile(set, from)
        // androidx.test comes as .aar: its classes.jar on the class path
        val type = Attribute.of("artifactType", String::class.java)
        project.dependencies.registerTransform(AarClasses::class.java) { this.from.attribute(type, "aar"); to.attribute(type, "jar") }
        for (c in listOf(set.compileClasspathConfigurationName, set.runtimeClasspathConfigurationName)) project.configurations.named(c).configure { attributes.attribute(type, "jar") }
        val words = mapOf("robolectric.offline" to "true", "robolectric.enabledSdks" to "34")
        val task = test("robolectricTest", "the Robolectric tests of ${project.name} (test/robolectric)", set)
        task.configure {
            shouldRunAfter("test")
            systemProperties(words)
            inputs.files(File(work, "apk/base.apk")).withPropertyName("package").withPathSensitivity(PathSensitivity.NONE)
            inputs.files(instrumented).withPropertyName("android").withPathSensitivity(PathSensitivity.NONE)
            jvmArgumentProviders.add { listOf("-Drobolectric.dependency.dir=${instrumented.singleFile.parent}") }
        }
        return FaultRun(set, from, words, task, instrumented)
    }

    private fun library(alias: String) = project.library(alias)

    private fun library(set: SourceSet, name: String) {
        project.dependencies.add(set.implementationConfigurationName, project.dependencies.platform(library("junit-bom")))
        project.dependencies.add(set.implementationConfigurationName, name)
        project.dependencies.add(set.runtimeOnlyConfigurationName, "org.junit.platform:junit-platform-launcher")
    }

    /** The jar of one library alone, without what it depends on. */
    private fun single(name: String, alias: String): FileCollection {
        val own = project.configurations.create(name) { isCanBeConsumed = false; isTransitive = false }
        project.dependencies.add(name, library(alias))
        return own
    }

    private fun compile(set: SourceSet, from: FileCollection) {
        // what a shared module may call, as the recipes say it
        val recipes = listOfNotNull(project.file("app.layers").takeIf { module }, File(lumenOs, "apps/store/app.layers"))
        for (name in Recipe.testLibraries(root, lumenOs, recipes)) library(set, library(name))
        project.tasks.named(set.compileJavaTaskName, JavaCompile::class.java).configure {
            options.encoding = "UTF-8"
            options.isWarnings = false
            options.compilerArgs.addAll(OPTIONS)
            options.sourcepath = from
            // Gradle would compile only the files it was given again and lose the classes that the compiler took by itself
            options.isIncremental = false
        }
    }

    /** [part]: `check` asks it too. */
    private fun test(name: String, what: String, set: SourceSet, part: Boolean = true): TaskProvider<Test> = project.tasks.register(name, Test::class.java) {
        group = "verification"
        description = what
        testClassesDirs = set.output.classesDirs
        classpath = set.runtimeClasspath
        useJUnitPlatform()
        workingDir = project.projectDir
        include("**/*Test.class")          // the classes under test lie beside them
        systemProperties(places())
        // a test that hangs ends. Robolectric's have a limit of their own (Hangs in lumen-testkit)
        systemProperty("junit.jupiter.execution.timeout.default", "5 m")
        // what a test can open with ModuleFiles
        inputs.files(project.fileTree(project.projectDir) { exclude("build") }, project.fileTree(File(lumenOs, "apps/core")) { exclude("*/test/**") },
            project.fileTree(File(lumenOs, "vendors")) { include("*/modules/*/assets/**") }).withPropertyName("read").withPathSensitivity(PathSensitivity.RELATIVE)
        testLogging.setEvents(setOf(TestLogEvent.FAILED))
        testLogging.exceptionFormat = TestExceptionFormat.SHORT
        addTestListener(Tally(path))
    }.also { task -> if (part) project.tasks.named("check").configure { dependsOn(task) } }

    /** What ModuleFiles goes by. */
    private fun places() = mapOf("lumen.root" to root.path, "lumen.os" to lumenOs.path, "lumen.module" to project.projectDir.relativeTo(root).invariantSeparatorsPath, "lumen.tree" to File(work, "tree").path)

    private fun faults(runs: List<FaultRun>) {
        val table = project.file("test/faults.txt")
        if (!table.isFile || runs.isEmpty()) {
            project.tasks.register("mutants") { doLast { logger.lifecycle("$path: no faults to plant (test/faults.txt)") } }
            return
        }
        val console = project.configurations.create("faultConsole") { isCanBeConsumed = false }
        project.dependencies.add(console.name, project.dependencies.platform(library("junit-bom")))
        project.dependencies.add(console.name, "org.junit.platform:junit-platform-console")
        // one module at a time, and it takes every worker of the build
        val alone = project.gradle.sharedServices.registerIfAbsent("plantedFaults", Alone::class.java) { maxParallelUsages.set(1) }
        project.tasks.register("mutants", PlantedFaults::class.java) {
            group = "verification"
            description = "whether the tests of ${project.name} see code that is broken on purpose (test/faults.txt). -Ponly=WORDS for some of the faults"
            usesService(alone)
            this.root.set(project.rootDir)
            this.lumenOs.set(this@Tests.lumenOs)
            this.table.set(table)
            only.set(project.providers.gradleProperty("only").orElse(""))
            threads.set(project.gradle.startParameter.maxWorkerCount)
            words.set(places())
            options.set(OPTIONS)
            report.set(File(work, "faults.txt"))
            this.console.from(console)
            for (run in runs) {
                dependsOn(run.task)          // red without any fault is no answer
                asks(FaultySet(run.set.java, run.from, run.set.compileClasspath, run.set.output.classesDirs, run.set.runtimeClasspath, run.words, run.android))
            }
        }
    }

    /** One set of tests, for the planted faults. */
    private class FaultRun(val set: SourceSet, val from: FileCollection, val words: Map<String, String>, val task: TaskProvider<Test>, val android: FileCollection? = null)

    private companion object {
        val OPTIONS = listOf("-proc:none", "-nowarn")
    }
}

/** One line for each task with tests, also for a good one. */
private class Tally(private val task: String) : TestListener {
    override fun beforeSuite(suite: TestDescriptor) = Unit
    override fun beforeTest(test: TestDescriptor) = Unit
    override fun afterTest(test: TestDescriptor, result: TestResult) = Unit
    override fun afterSuite(suite: TestDescriptor, result: TestResult) {
        if (suite.parent == null) println("$task: ${result.testCount} tests, ${result.failedTestCount} failed, ${result.skippedTestCount} left out")
    }
}

/** For tasks that take the whole computer. */
abstract class Alone : BuildService<BuildServiceParameters.None>

/** com/android/tools/test_config.properties: by this file Robolectric finds the package under test, as the Android plugin of Gradle tells it. */
@DisableCachingByDefault(because = "it writes the places of this checkout")
abstract class RobolectricConfig : DefaultTask() {
    @get:Input abstract val values: MapProperty<String, String>
    @get:OutputDirectory abstract val place: DirectoryProperty

    @TaskAction
    fun write() {
        val file = place.file("com/android/tools/test_config.properties").get().asFile.apply { parentFile.mkdirs() }
        file.writeText(values.get().toSortedMap().entries.joinToString("") { "${it.key}=${it.value}\n" })
    }
}

/** The classes.jar of an Android library (.aar) for the class path of a plain JVM: the androidx.test parts of Robolectric come so. */
@DisableCachingByDefault(because = "an unzip is cheaper than a look into the cache")
abstract class AarClasses : TransformAction<TransformParameters.None> {
    @get:InputArtifact abstract val inputArtifact: Provider<FileSystemLocation>

    override fun transform(outputs: TransformOutputs) {
        val aar = inputArtifact.get().asFile
        val jar = outputs.file(aar.name.removeSuffix(".aar") + ".jar")
        ZipFile(aar).use { zip -> zip.getInputStream(zip.getEntry("classes.jar")).use { Files.copy(it, jar.toPath()) } }
    }
}

/** The R of the projector app with the names that the shared modules say, and no resource behind them: the lists of the menu name their words and pictures by it. */
@CacheableTask
abstract class MenuNames : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun write() {
        val names = sources.files.map(File::readText).filter { "import $PACKAGE.R;" in it }.flatMap { NAME.findAll(it) }.groupBy({ it.groupValues[1] }) { it.groupValues[2] }.toSortedMap()
        var id = 0
        val types = names.map { (type, all) -> "    public static final class $type {\n" + all.toSortedSet().joinToString("") { "        public static final int $it = ${++id};\n" } + "    }\n" }
        val file = output.file("${PACKAGE.replace('.', '/')}/R.java").get().asFile
        file.parentFile.mkdirs()
        file.writeText("package $PACKAGE;\n\npublic final class R {\n${types.joinToString("")}}\n")
    }

    private companion object {
        const val PACKAGE = "org.lumen.projector"
        val NAME = Regex("""(?<![\w.])R\.([a-z]+)\.(\w+)""")
    }
}

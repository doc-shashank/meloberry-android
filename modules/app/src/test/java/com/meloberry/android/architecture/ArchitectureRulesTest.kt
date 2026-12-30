package com.meloberry.android.architecture

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Automated Clean Architecture & Android App Architecture Schema guardrails.
 * Mirrors Meloberry.ArchitectureTests in the desktop monorepo with zero external dependencies.
 */
class ArchitectureRulesTest {

    private val repoRoot: File by lazy {
        var dir: File? = File(".").canonicalFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").isFile) {
                return@lazy dir
            }
            dir = dir.parentFile
        }
        error("Could not locate repository root (settings.gradle.kts) from working dir: ${File(".").absolutePath}")
    }

    private fun resolveModuleDir(name: String): File {
        val grouped = File(repoRoot, "modules/$name")
        if (grouped.isDirectory) return grouped
        val legacy = File(repoRoot, name)
        if (legacy.isDirectory) return legacy
        error("Could not locate module '$name' under ${repoRoot.absolutePath}")
    }

    private val mainSourceRoot: File by lazy {
        val root = File(resolveModuleDir("app"), "src/main/java/com/meloberry/android")
        if (root.exists() && root.isDirectory) {
            root
        } else {
            error("Could not locate main Kotlin source root at ${root.absolutePath}")
        }
    }

    private fun kotlinFilesIn(relativeDir: String? = null): List<File> {
        val root = if (relativeDir == null) mainSourceRoot else File(mainSourceRoot, relativeDir)
        if (!root.exists()) return emptyList()
        return root.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .sortedBy { it.path }
            .toList()
    }

    private fun File.relativeUnixPath(): String =
        relativeTo(mainSourceRoot).path.replace('\\', '/')

    private fun File.imports(): List<String> =
        readLines()
            .map { it.trim() }
            .filter { it.startsWith("import ") }
            .map { it.removePrefix("import ").trim() }

    private fun File.codeLinesWithoutComments(): List<String> =
        readLines().filterNot { line ->
            val t = line.trim()
            t.startsWith("//") || t.startsWith("*") || t.startsWith("/*")
        }

    @Test
    fun noGlobalScopeUsage() {
        val violations = mutableListOf<String>()
        for (file in kotlinFilesIn()) {
            val content = file.codeLinesWithoutComments().joinToString("\n")
            if (Regex("""\bGlobalScope\b""").containsMatchIn(content)) {
                violations.add(file.relativeUnixPath())
            }
        }
        assertTrue(
            "DATA-05 / ANTI-06: GlobalScope is forbidden. Violations: $violations",
            violations.isEmpty()
        )
    }

    @Test
    fun noHardcodedDispatchersOutsideDi() {
        val dispatcherRegex = Regex("""\bDispatchers\.(IO|Default|Main|Unconfined)\b""")
        val violations = mutableListOf<String>()
        for (file in kotlinFilesIn()) {
            val rel = file.relativeUnixPath()
            if (rel.startsWith("di/")) continue
            val content = file.codeLinesWithoutComments().joinToString("\n")
            if (dispatcherRegex.containsMatchIn(content)) {
                violations.add(rel)
            }
        }
        assertTrue(
            "DATA-04 / ANTI-06: Hardcoded Dispatchers.* forbidden outside di/. Violations: $violations",
            violations.isEmpty()
        )
    }

    @Test
    fun noPublicMutableStateFlow() {
        val publicMutableRegex = Regex("""(?<!private\s)(?<!internal\s)\b(val|var)\s+\w+\s*(?::\s*MutableStateFlow|\s*=\s*MutableStateFlow)""")
        val violations = mutableListOf<String>()
        for (file in kotlinFilesIn()) {
            for ((idx, line) in file.readLines().withIndex()) {
                val trimmed = line.trim()
                if (trimmed.startsWith("//") || trimmed.startsWith("*")) continue
                if (trimmed.startsWith("private ") || trimmed.startsWith("internal ") || trimmed.startsWith("protected ")) continue
                if (publicMutableRegex.containsMatchIn(trimmed)) {
                    violations.add("${file.relativeUnixPath()}:${idx + 1}: $trimmed")
                }
            }
        }
        assertTrue(
            "ARCH-05 / ANTI-03: MutableStateFlow must never be exposed publicly. Violations: $violations",
            violations.isEmpty()
        )
    }

    @Test
    fun noOneShotChannelsOrSharedFlowsInViewModels() {
        val forbidden = Regex("""\b(Channel\s*<|Channel\s*\(|MutableSharedFlow\s*<|MutableSharedFlow\s*\(|SingleLiveEvent)""")
        val violations = mutableListOf<String>()
        for (file in kotlinFilesIn("ui").filter { it.name.endsWith("ViewModel.kt") }) {
            val content = file.codeLinesWithoutComments().joinToString("\n")
            if (forbidden.containsMatchIn(content)) {
                violations.add(file.relativeUnixPath())
            }
        }
        assertTrue(
            "UI-07 / ANTI-04: ViewModels must expose events via UiState instead of Channel/MutableSharedFlow. Violations: $violations",
            violations.isEmpty()
        )
    }

    @Test
    fun domainLayerIsPureKotlin_noAndroidOrLifecycleOrUiOrDbImports() {
        val forbiddenPrefixes = listOf(
            "android.",
            "androidx.",
            "com.meloberry.android.ui.",
            "com.meloberry.android.data.db.",
            "com.meloberry.android.data.source.",
            "com.meloberry.android.data.repository.",
            "com.meloberry.android.data.mapper."
        )
        val violations = mutableListOf<String>()
        for (file in kotlinFilesIn("domain") + kotlinFilesIn("data/model")) {
            for (imp in file.imports()) {
                if (forbiddenPrefixes.any { imp.startsWith(it) }) {
                    violations.add("${file.relativeUnixPath()} imports $imp")
                }
            }
        }
        assertTrue(
            "DOM-04 / ANTI-08: domain/ and data/model/ must remain pure Kotlin. Violations: $violations",
            violations.isEmpty()
        )
    }

    @Test
    fun dataLayerNeverImportsUiLayer() {
        val violations = mutableListOf<String>()
        for (file in kotlinFilesIn("data")) {
            for (imp in file.imports()) {
                if (imp.startsWith("com.meloberry.android.ui.")) {
                    violations.add("${file.relativeUnixPath()} imports $imp")
                }
            }
        }
        assertTrue(
            "Schema §2.2: data/ must never depend on ui/. Violations: $violations",
            violations.isEmpty()
        )
    }

    @Test
    fun uiLayerNeverImportsDaosEntitiesOrRemoteDataSources() {
        val forbiddenPrefixes = listOf(
            "com.meloberry.android.data.db.",
            "com.meloberry.android.data.source.",
            "com.meloberry.android.data.repository.",
            "com.meloberry.android.data.mapper.",
            "okhttp3."
        )
        val violations = mutableListOf<String>()
        for (file in kotlinFilesIn("ui")) {
            for (imp in file.imports()) {
                if (forbiddenPrefixes.any { imp.startsWith(it) }) {
                    violations.add("${file.relativeUnixPath()} imports $imp")
                }
            }
        }
        assertTrue(
            "Schema §2.2 / DATA-03 / ANTI-07: ui/ must never import DAOs, Room entities, data sources, or OkHttp. Violations: $violations",
            violations.isEmpty()
        )
    }

    @Test
    fun viewModelsNeverReferenceContextViewIntentOrNavController() {
        val forbiddenPrefixes = listOf(
            "android.content.",
            "android.view.",
            "android.app.",
            "android.net.Uri",
            "androidx.core.content.FileProvider",
            "androidx.navigation.NavController",
            "dagger.hilt.android.qualifiers.ApplicationContext"
        )
        val violations = mutableListOf<String>()
        for (file in kotlinFilesIn("ui").filter { it.name.endsWith("ViewModel.kt") }) {
            for (imp in file.imports()) {
                if (forbiddenPrefixes.any { imp.startsWith(it) }) {
                    violations.add("${file.relativeUnixPath()} imports $imp")
                }
            }
        }
        assertTrue(
            "UI-03 / ANTI-02: ViewModels must never hold Context, Intent, Uri, FileProvider, or NavController. Violations: $violations",
            violations.isEmpty()
        )
    }

    @Test
    fun repositoriesNeverReferenceAndroidContext() {
        val forbiddenPrefixes = listOf(
            "android.content.",
            "android.os.",
            "android.net.",
            "dagger.hilt.android.qualifiers.ApplicationContext",
            "okhttp3."
        )
        val violations = mutableListOf<String>()
        for (file in kotlinFilesIn("data/repository")) {
            for (imp in file.imports()) {
                if (forbiddenPrefixes.any { imp.startsWith(it) }) {
                    violations.add("${file.relativeUnixPath()} imports $imp")
                }
            }
        }
        assertTrue(
            "DATA-02 / ANTI-02: Repositories must delegate Android/OkHttp specifics to data sources. Violations: $violations",
            violations.isEmpty()
        )
    }

    @Test
    fun composeUiUsesLifecycleAwareFlowCollection() {
        val violations = mutableListOf<String>()
        val bareCollectAsState = Regex("""\.collectAsState\s*\(""")
        for (file in kotlinFilesIn("ui") + listOf(File(mainSourceRoot, "MainActivity.kt"))) {
            if (!file.exists()) continue
            val content = file.codeLinesWithoutComments().joinToString("\n")
            if (bareCollectAsState.containsMatchIn(content)) {
                violations.add(file.relativeUnixPath())
            }
        }
        assertTrue(
            "UI-06 / ANTI-05: Use collectAsStateWithLifecycle() instead of collectAsState(). Violations: $violations",
            violations.isEmpty()
        )
    }

    @Test
    fun composeScreensPerformNoMainThreadFileExistenceChecks() {
        val mainThreadDiskCheck = Regex("""\bFile\([^)]*\)\s*\.\s*(exists|isFile|canonicalFile|canonicalPath|readBytes|readText)\b""")
        val violations = mutableListOf<String>()
        for (file in kotlinFilesIn("ui")) {
            val content = file.codeLinesWithoutComments().joinToString("\n")
            if (mainThreadDiskCheck.containsMatchIn(content)) {
                violations.add(file.relativeUnixPath())
            }
        }
        assertTrue(
            "ARCH-07: Compose UI files must not perform main-thread disk checks. Violations: $violations",
            violations.isEmpty()
        )
    }
}

package hireline

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.name
import kotlin.io.path.readText
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class HarnessTest {
    @Test
    fun `AGENTS md exists and every doc include points to an existing file`() {
        assertTrue(AGENTS_MD.exists(), "AGENTS.md must exist at repository root")
        val includes =
            AGENTS_INCLUDE_REGEX.findAll(AGENTS_MD.readText()).map { it.groupValues[1] }.toList()
        assertTrue(includes.isNotEmpty(), "Expected @[...](docs/...) includes in AGENTS.md")

        val missing = includes.filterNot { REPO_ROOT.resolve(it).exists() }

        assertEquals(emptyList<String>(), missing, "Missing doc includes referenced in AGENTS.md")
    }

    @Test
    fun `CLAUDE md exists, imports AGENTS md, and every @docs import points to an existing file`() {
        assertTrue(CLAUDE_MD.exists(), "CLAUDE.md must exist at repository root")
        val content = CLAUDE_MD.readText()
        assertTrue(
            AT_AGENTS_IMPORT_REGEX.containsMatchIn(content),
            "CLAUDE.md must import @AGENTS.md",
        )
        val imports = AT_DOCS_IMPORT_REGEX.findAll(content).map { it.groupValues[1] }.toList()
        assertTrue(imports.isNotEmpty(), "Expected @docs/... imports in CLAUDE.md")

        val missing = imports.filterNot { REPO_ROOT.resolve(it).exists() }

        assertEquals(emptyList<String>(), missing, "Missing @docs imports referenced in CLAUDE.md")
    }

    @Test
    fun `every relative markdown link in AGENTS md, CLAUDE md, and docs resolves to an existing file`() {
        val markdownFiles = buildList {
            add(AGENTS_MD)
            add(CLAUDE_MD)
            addAll(markdownFilesUnder(DOCS_DIR))
        }
        assertTrue(markdownFiles.isNotEmpty())

        val broken = mutableListOf<String>()
        for (file in markdownFiles) {
            val content = stripFencedCodeBlocks(file.readText())
            for (match in MARKDOWN_LINK_REGEX.findAll(content)) {
                val rawTarget = match.groupValues[1].trim()
                if (isExternalOrAnchor(rawTarget)) continue
                val relativePath = rawTarget.substringBefore('#').trim()
                if (relativePath.isEmpty()) continue
                val resolved = file.parent.resolve(relativePath).normalize()
                if (!resolved.exists()) {
                    broken += "${REPO_ROOT.relativize(file)} -> $rawTarget"
                }
            }
        }

        assertEquals(emptyList<String>(), broken, "Broken relative markdown links found")
    }

    @Test
    fun `JDK version stays in sync across sdkmanrc, CI workflow, and Gradle version catalog`() {
        val sdkmanVersion =
            SDKMAN_JAVA_REGEX.find(SDKMANRC.readText())?.groupValues?.get(1)
                ?: error("Missing java=... entry in .sdkmanrc")
        val ciVersions =
            CI_JAVA_REGEX.findAll(CI_WORKFLOW.readText()).map { it.groupValues[1] }.toList()
        assertTrue(ciVersions.isNotEmpty(), "Missing java-version in .github/workflows/ci.yml")
        val gradleJdkMajor =
            TOML_JDK_REGEX.find(LIBS_VERSIONS_TOML.readText())?.groupValues?.get(1)
                ?: error("Missing jdk version in gradle/libs.versions.toml")

        val expectedCiVersion = sdkmanVersion.substringBefore('-')
        for (ciVersion in ciVersions) {
            assertEquals(
                expectedCiVersion,
                ciVersion,
                ".sdkmanrc and .github/workflows/ci.yml JDK versions drifted",
            )
            assertEquals(
                gradleJdkMajor,
                ciVersion.substringBefore('.'),
                "gradle/libs.versions.toml jdk major version drifted from CI JDK version",
            )
        }
    }

    @Test
    fun `pgvector image tag stays in sync across Gradle version catalog and compose yaml`() {
        val tomlImage =
            TOML_PGVECTOR_REGEX.find(LIBS_VERSIONS_TOML.readText())?.groupValues?.get(1)
                ?: error("Missing pgvector-image in gradle/libs.versions.toml")
        val composeImage =
            COMPOSE_IMAGE_REGEX.find(COMPOSE_YAML.readText())?.groupValues?.get(1)
                ?: error("Missing postgres image in compose.yaml")

        assertEquals(
            tomlImage,
            composeImage,
            "gradle/libs.versions.toml pgvector-image drifted from compose.yaml",
        )
    }

    private fun markdownFilesUnder(directory: Path): List<Path> =
        Files.walk(directory).use { stream ->
            stream.filter { Files.isRegularFile(it) && it.name.endsWith(".md") }.toList()
        }

    private fun stripFencedCodeBlocks(markdown: String): String =
        FENCED_CODE_BLOCK_REGEX.replace(markdown, "")

    private fun isExternalOrAnchor(target: String): Boolean =
        target.startsWith("http://") ||
            target.startsWith("https://") ||
            target.startsWith("mailto:") ||
            target.startsWith("#")

    companion object {
        private val REPO_ROOT: Path = Path.of("").toAbsolutePath()
        private val AGENTS_MD: Path = REPO_ROOT.resolve("AGENTS.md")
        private val CLAUDE_MD: Path = REPO_ROOT.resolve("CLAUDE.md")
        private val DOCS_DIR: Path = REPO_ROOT.resolve("docs")
        private val SDKMANRC: Path = REPO_ROOT.resolve(".sdkmanrc")
        private val CI_WORKFLOW: Path = REPO_ROOT.resolve(".github/workflows/ci.yml")
        private val LIBS_VERSIONS_TOML: Path = REPO_ROOT.resolve("gradle/libs.versions.toml")
        private val COMPOSE_YAML: Path = REPO_ROOT.resolve("compose.yaml")

        private val AGENTS_INCLUDE_REGEX = Regex("""(?m)^@\[[^]]+]\((docs/[^)]+)\)""")
        private val AT_AGENTS_IMPORT_REGEX = Regex("""(?m)^@AGENTS\.md\s*$""")
        private val AT_DOCS_IMPORT_REGEX = Regex("""(?m)^@(docs/\S+)""")
        private val FENCED_CODE_BLOCK_REGEX = Regex("""(?s)```.*?```""")
        private val MARKDOWN_LINK_REGEX = Regex("""\[[^]]+]\(([^)]+)\)""")
        private val SDKMAN_JAVA_REGEX = Regex("""(?m)^java=(\S+)\s*$""")
        private val CI_JAVA_REGEX = Regex("""(?m)^\s*java-version:\s*(\S+)\s*$""")
        private val TOML_JDK_REGEX = Regex("""(?m)^jdk\s*=\s*"([^"]+)"\s*$""")
        private val TOML_PGVECTOR_REGEX = Regex("""(?m)^pgvector-image\s*=\s*"([^"]+)"\s*$""")
        private val COMPOSE_IMAGE_REGEX = Regex("""(?m)^\s*image:\s*(\S+)\s*$""")
    }
}

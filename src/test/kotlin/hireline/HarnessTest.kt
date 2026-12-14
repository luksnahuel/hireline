package hireline

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.isDirectory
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
    fun `agents skills symlink exists and resolves to the same real directory as claude skills`() {
        assertTrue(AGENTS_SKILLS_DIR.exists(), ".agents/skills must exist")
        assertTrue(CLAUDE_SKILLS_DIR.exists(), ".claude/skills must exist")

        assertEquals(
            CLAUDE_SKILLS_DIR.toRealPath(),
            AGENTS_SKILLS_DIR.toRealPath(),
            ".agents/skills must resolve to .claude/skills",
        )
    }

    @Test
    fun `every relative markdown link in AGENTS md, CLAUDE md, docs, and skills resolves to an existing file`() {
        val markdownFiles = buildList {
            add(AGENTS_MD)
            add(CLAUDE_MD)
            addAll(markdownFilesUnder(DOCS_DIR))
            addAll(markdownFilesUnder(CLAUDE_SKILLS_DIR))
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
    fun `the skill lists in AGENTS md and docs shapes md match the directories under claude skills`() {
        val actualSkills =
            Files.list(CLAUDE_SKILLS_DIR)
                .use { stream -> stream.filter { it.isDirectory() }.map { it.name }.toList() }
                .sorted()
        assertTrue(actualSkills.isNotEmpty(), "Expected skill directories under .claude/skills/")

        val agentsSkills = extractSkillNames(AGENTS_MD.readText())
        val shapesSkills = extractSkillNames(SHAPES_MD.readText())

        assertEquals(
            actualSkills,
            agentsSkills,
            "AGENTS.md skill list drifted from .claude/skills/",
        )
        assertEquals(
            actualSkills,
            shapesSkills,
            "docs/shapes.md skill list drifted from .claude/skills/",
        )
    }

    @Test
    fun `skills stay 100 percent portable with zero project-specific domain terms`() {
        val skillFiles =
            Files.walk(CLAUDE_SKILLS_DIR).use { stream ->
                stream.filter { Files.isRegularFile(it) }.toList()
            }
        assertTrue(skillFiles.isNotEmpty(), "Expected files under .claude/skills/")

        val leaks = mutableListOf<String>()
        for (file in skillFiles) {
            file.readText().lines().forEachIndexed { index, line ->
                for (match in FORBIDDEN_SKILL_TERMS.findAll(line)) {
                    leaks += "${REPO_ROOT.relativize(file)}:${index + 1} matched '${match.value}'"
                }
            }
        }

        assertEquals(emptyList<String>(), leaks, "Project-specific domain terms leaked into skills")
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

    private fun extractSkillNames(markdown: String): List<String> =
        SKILL_PATH_REGEX.findAll(markdown).map { it.groupValues[1] }.distinct().sorted().toList()

    companion object {
        private val REPO_ROOT: Path = Path.of("").toAbsolutePath()
        private val AGENTS_MD: Path = REPO_ROOT.resolve("AGENTS.md")
        private val CLAUDE_MD: Path = REPO_ROOT.resolve("CLAUDE.md")
        private val DOCS_DIR: Path = REPO_ROOT.resolve("docs")
        private val SHAPES_MD: Path = DOCS_DIR.resolve("shapes.md")
        private val CLAUDE_SKILLS_DIR: Path = REPO_ROOT.resolve(".claude/skills")
        private val AGENTS_SKILLS_DIR: Path = REPO_ROOT.resolve(".agents/skills")

        private val AGENTS_INCLUDE_REGEX = Regex("""(?m)^@\[[^]]+]\((docs/[^)]+)\)""")
        private val AT_AGENTS_IMPORT_REGEX = Regex("""(?m)^@AGENTS\.md\s*$""")
        private val AT_DOCS_IMPORT_REGEX = Regex("""(?m)^@(docs/\S+)""")
        private val FENCED_CODE_BLOCK_REGEX = Regex("""(?s)```.*?```""")
        private val MARKDOWN_LINK_REGEX = Regex("""\[[^]]+]\(([^)]+)\)""")
        private val SKILL_PATH_REGEX = Regex("""\.claude/skills/([a-z0-9-]+)/""")
        private val FORBIDDEN_SKILL_TERMS =
            Regex(
                """(?i)(hireline|conversation|chatcompletions|posting|digest)|\b(MessageId|MemoryMessages|JooqMessages|SendMessage|Regenerate)\b""",
            )
    }
}

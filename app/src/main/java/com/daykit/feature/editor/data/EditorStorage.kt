package com.daykit.feature.editor.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class EditorFontSize(val label: String, val sp: Int) {
    Small("Small", 14),
    Medium("Medium", 16),
    Large("Large", 19),
    ;

    companion object {
        fun fromName(name: String?): EditorFontSize =
            entries.firstOrNull { it.name == name } ?: Medium
    }
}

enum class EditorFontFamily(val label: String) {
    Monospace("Mono"),
    Sans("Sans"),
    ;

    companion object {
        fun fromName(name: String?): EditorFontFamily =
            entries.firstOrNull { it.name == name } ?: Monospace
    }
}

data class RecentEditorFile(
    val uriString: String,
    val name: String,
    val lastOpenedMillis: Long,
)

data class EditorDraft(
    val fileName: String,
    val uriString: String?,
    val content: String,
    val savedContent: String,
)

/** Bounded text-snapshot undo/redo stack (pure Kotlin, JVM-testable). */
class TextUndoStack(private val maxEntries: Int = 50) {
    private val history = ArrayDeque<String>()
    private var cursor = -1

    init {
        reset("")
    }

    val canUndo: Boolean get() = cursor > 0
    val canRedo: Boolean get() = cursor in 0 until history.lastIndex

    fun reset(initialText: String) {
        history.clear()
        history.addLast(initialText)
        cursor = 0
    }

    fun record(text: String) {
        if (cursor >= 0 && history[cursor] == text) return
        while (history.lastIndex > cursor) {
            history.removeLast()
        }
        history.addLast(text)
        cursor = history.lastIndex
        while (history.size > maxEntries) {
            history.removeFirst()
            cursor--
        }
    }

    fun undo(): String? {
        if (!canUndo) return null
        cursor--
        return history[cursor]
    }

    fun redo(): String? {
        if (!canRedo) return null
        cursor++
        return history[cursor]
    }
}

object EditorStats {
    fun lineCount(text: String): Int {
        if (text.isEmpty()) return 0
        return text.count { it == '\n' } + 1
    }

    fun wordCount(text: String): Int {
        if (text.isBlank()) return 0
        var count = 0
        var inWord = false
        for (ch in text) {
            if (ch.isWhitespace()) {
                inWord = false
            } else if (!inWord) {
                inWord = true
                count++
            }
        }
        return count
    }
}

object EditorSearch {
    fun findMatches(text: String, query: String, ignoreCase: Boolean = true): List<IntRange> {
        if (query.isEmpty() || text.isEmpty()) return emptyList()
        val results = mutableListOf<IntRange>()
        var start = 0
        while (start <= text.length - query.length) {
            val found = text.indexOf(query, startIndex = start, ignoreCase = ignoreCase)
            if (found < 0) break
            results.add(found until (found + query.length))
            start = found + query.length
        }
        return results
    }

    fun replaceRange(text: String, range: IntRange, replacement: String): String {
        if (range.first < 0 || range.last >= text.length || range.first > range.last) return text
        return buildString(text.length - (range.last - range.first + 1) + replacement.length) {
            append(text, 0, range.first)
            append(replacement)
            append(text, range.last + 1, text.length)
        }
    }

    fun replaceAll(
        text: String,
        query: String,
        replacement: String,
        ignoreCase: Boolean = true,
    ): Pair<String, Int> {
        val matches = findMatches(text, query, ignoreCase)
        if (matches.isEmpty()) return text to 0
        val out = buildString(text.length) {
            var pos = 0
            for (range in matches) {
                append(text, pos, range.first)
                append(replacement)
                pos = range.last + 1
            }
            append(text, pos, text.length)
        }
        return out to matches.size
    }
}

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Bullet(val text: String) : MarkdownBlock
    data class Numbered(val marker: String, val text: String) : MarkdownBlock
    data class Checkbox(val checked: Boolean, val text: String) : MarkdownBlock
    data class Quote(val text: String) : MarkdownBlock
    data class CodeBlock(val code: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data object Divider : MarkdownBlock
}

object MarkdownParser {
    private val NUMBERED_REGEX = Regex("""^(\d+\.)\s+(.*)$""")
    private val DIVIDER_REGEX = Regex("""^([-*_])\1{2,}\s*$""")

    fun parse(markdown: String): List<MarkdownBlock> {
        if (markdown.isBlank()) return emptyList()
        val lines = markdown.lines()
        val blocks = mutableListOf<MarkdownBlock>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()
            if (trimmed.isEmpty()) {
                i++
                continue
            }
            if (trimmed.startsWith("```")) {
                val codeLines = mutableListOf<String>()
                i++
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    codeLines += lines[i]
                    i++
                }
                if (i < lines.size) i++ // consume closing fence
                blocks += MarkdownBlock.CodeBlock(codeLines.joinToString("\n"))
                continue
            }
            if (DIVIDER_REGEX.matches(trimmed)) {
                blocks += MarkdownBlock.Divider
                i++
                continue
            }
            when {
                trimmed.startsWith("### ") -> {
                    blocks += MarkdownBlock.Heading(3, trimmed.drop(4).trim())
                    i++
                }
                trimmed.startsWith("## ") -> {
                    blocks += MarkdownBlock.Heading(2, trimmed.drop(3).trim())
                    i++
                }
                trimmed.startsWith("# ") -> {
                    blocks += MarkdownBlock.Heading(1, trimmed.drop(2).trim())
                    i++
                }
                trimmed.startsWith("- [x] ", ignoreCase = true) || trimmed.startsWith("* [x] ", ignoreCase = true) -> {
                    blocks += MarkdownBlock.Checkbox(true, trimmed.drop(6).trim())
                    i++
                }
                trimmed.startsWith("- [ ] ") || trimmed.startsWith("* [ ] ") -> {
                    blocks += MarkdownBlock.Checkbox(false, trimmed.drop(6).trim())
                    i++
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                    blocks += MarkdownBlock.Bullet(trimmed.drop(2).trim())
                    i++
                }
                trimmed.startsWith("> ") -> {
                    blocks += MarkdownBlock.Quote(trimmed.drop(2).trim())
                    i++
                }
                else -> {
                    val numMatch = NUMBERED_REGEX.matchEntire(trimmed)
                    if (numMatch != null) {
                        blocks += MarkdownBlock.Numbered(numMatch.groupValues[1], numMatch.groupValues[2].trim())
                        i++
                    } else {
                        val paraLines = mutableListOf(trimmed)
                        i++
                        while (i < lines.size) {
                            val next = lines[i].trim()
                            if (next.isEmpty() ||
                                next.startsWith("#") ||
                                next.startsWith("```") ||
                                next.startsWith("- ") ||
                                next.startsWith("* ") ||
                                next.startsWith("> ") ||
                                DIVIDER_REGEX.matches(next) ||
                                NUMBERED_REGEX.matches(next)
                            ) {
                                break
                            }
                            paraLines += next
                            i++
                        }
                        blocks += MarkdownBlock.Paragraph(paraLines.joinToString(" "))
                    }
                }
            }
        }
        return blocks
    }
}

object EditorStorage {
    private const val MAX_RECENT_FILES = 10
    private const val MAX_DRAFT_BYTES = 2 * 1024 * 1024
    private const val DRAFT_DIR = "editor-draft"
    private const val DRAFT_FILE = "draft.json"

    fun serializeRecent(items: List<RecentEditorFile>): String {
        val array = JSONArray()
        items.take(MAX_RECENT_FILES).forEach { file ->
            array.put(
                JSONObject()
                    .put("uri", file.uriString)
                    .put("name", file.name)
                    .put("lastOpenedMillis", file.lastOpenedMillis),
            )
        }
        return array.toString()
    }

    fun parseRecent(raw: String?): List<RecentEditorFile> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            val seen = HashSet<String>()
            buildList(array.length()) {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val uri = obj.optString("uri").trim()
                    if (uri.isBlank() || !seen.add(uri)) continue
                    val name = obj.optString("name").trim().ifBlank { "document.txt" }
                    val opened = obj.optLong("lastOpenedMillis", 0L)
                    add(RecentEditorFile(uri, name, opened))
                }
            }.sortedByDescending { it.lastOpenedMillis }.take(MAX_RECENT_FILES)
        }.getOrDefault(emptyList())
    }

    fun addRecent(
        current: List<RecentEditorFile>,
        uriString: String,
        name: String,
        nowMillis: Long = System.currentTimeMillis(),
    ): List<RecentEditorFile> {
        val updated = listOf(RecentEditorFile(uriString, name, nowMillis)) +
            current.filterNot { it.uriString == uriString }
        return updated.take(MAX_RECENT_FILES)
    }

    private fun draftFile(context: Context): File =
        File(File(context.filesDir, DRAFT_DIR).apply { mkdirs() }, DRAFT_FILE)

    fun saveDraft(context: Context, draft: EditorDraft) {
        if (draft.content.toByteArray(Charsets.UTF_8).size > MAX_DRAFT_BYTES) return
        runCatching {
            val json = JSONObject()
                .put("fileName", draft.fileName)
                .put("uri", draft.uriString ?: JSONObject.NULL)
                .put("content", draft.content)
                .put("savedContent", draft.savedContent)
                .toString()
            val target = draftFile(context)
            val tmp = File(target.parentFile, "$DRAFT_FILE.tmp")
            tmp.writeText(json)
            if (!tmp.renameTo(target)) {
                target.writeText(json)
                tmp.delete()
            }
        }
    }

    fun loadDraft(context: Context): EditorDraft? = runCatching {
        val file = draftFile(context)
        if (!file.exists()) return null
        val obj = JSONObject(file.readText())
        val content = obj.optString("content", "")
        val savedContent = obj.optString("savedContent", "")
        if (content.isEmpty() && savedContent.isEmpty()) return null
        EditorDraft(
            fileName = obj.optString("fileName", "untitled.txt").ifBlank { "untitled.txt" },
            uriString = obj.optString("uri").takeIf { it.isNotBlank() && it != "null" },
            content = content,
            savedContent = savedContent,
        )
    }.getOrNull()

    fun clearDraft(context: Context) {
        runCatching { draftFile(context).delete() }
    }
}

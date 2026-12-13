package com.daykit.feature.editor.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorStorageTest {
    @Test
    fun undoStackRecordsUndoesRedoesAndTruncatesFuture() {
        val stack = TextUndoStack(maxEntries = 4)
        assertFalse(stack.canUndo)
        assertFalse(stack.canRedo)

        stack.record("one")
        stack.record("one") // duplicate ignored
        stack.record("two")
        stack.record("three")
        assertTrue(stack.canUndo)

        assertEquals("two", stack.undo())
        assertEquals("one", stack.undo())
        assertTrue(stack.canRedo)
        assertEquals("two", stack.redo())

        stack.record("branch")
        assertFalse(stack.canRedo)
        assertEquals("two", stack.undo())
    }

    @Test
    fun undoStackEnforcesMaxCapacity() {
        val stack = TextUndoStack(maxEntries = 3)
        stack.record("a")
        stack.record("b")
        stack.record("c")
        stack.record("d")
        assertEquals("c", stack.undo())
        assertEquals("b", stack.undo())
        assertNull(stack.undo())
    }

    @Test
    fun searchFindsReplacesOneAndReplacesAll() {
        val text = "Hello world, hello DayKit, HELLO!"
        val ciMatches = EditorSearch.findMatches(text, "hello", ignoreCase = true)
        assertEquals(3, ciMatches.size)

        val csMatches = EditorSearch.findMatches(text, "hello", ignoreCase = false)
        assertEquals(1, csMatches.size)
        assertEquals(13..17, csMatches.first())

        val singleReplaced = EditorSearch.replaceRange(text, ciMatches[1], "hi")
        assertEquals("Hello world, hi DayKit, HELLO!", singleReplaced)

        val (allReplaced, count) = EditorSearch.replaceAll(text, "hello", "hey", ignoreCase = true)
        assertEquals(3, count)
        assertEquals("hey world, hey DayKit, hey!", allReplaced)
    }

    @Test
    fun statsCountLinesAndWordsAccurately() {
        assertEquals(0, EditorStats.lineCount(""))
        assertEquals(0, EditorStats.wordCount("   \n\t "))
        assertEquals(1, EditorStats.lineCount("hello"))
        assertEquals(3, EditorStats.lineCount("a\nb\nc"))
        assertEquals(4, EditorStats.wordCount("one  two\nthree\tfour"))
    }

    @Test
    fun markdownParserHandlesHeadingsListsCheckboxesQuotesCodeAndDividers() {
        val md = """
            # Title
            ## Subtitle
            Intro line one
            line two

            - Bullet item
            1. First step
            - [ ] Todo
            - [x] Done
            > Quoted note
            ---
            ```
            val x = 1
            ```
        """.trimIndent()
        val blocks = MarkdownParser.parse(md)
        assertEquals(MarkdownBlock.Heading(1, "Title"), blocks[0])
        assertEquals(MarkdownBlock.Heading(2, "Subtitle"), blocks[1])
        assertEquals(MarkdownBlock.Paragraph("Intro line one line two"), blocks[2])
        assertEquals(MarkdownBlock.Bullet("Bullet item"), blocks[3])
        assertEquals(MarkdownBlock.Numbered("1.", "First step"), blocks[4])
        assertEquals(MarkdownBlock.Checkbox(false, "Todo"), blocks[5])
        assertEquals(MarkdownBlock.Checkbox(true, "Done"), blocks[6])
        assertEquals(MarkdownBlock.Quote("Quoted note"), blocks[7])
        assertEquals(MarkdownBlock.Divider, blocks[8])
        assertEquals(MarkdownBlock.CodeBlock("val x = 1"), blocks[9])
    }

    @Test
    fun recentFilesRoundTripDeduplicatesAndSortsNewestFirst() {
        val list = EditorStorage.addRecent(emptyList(), "content://a", "notes.txt", nowMillis = 100L)
        val list2 = EditorStorage.addRecent(list, "content://b", "todo.md", nowMillis = 200L)
        val list3 = EditorStorage.addRecent(list2, "content://a", "notes.txt", nowMillis = 300L)
        val json = EditorStorage.serializeRecent(list3)
        val parsed = EditorStorage.parseRecent(json)

        assertEquals(2, parsed.size)
        assertEquals("content://a", parsed[0].uriString)
        assertEquals("content://b", parsed[1].uriString)
    }
}

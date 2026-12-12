package dev.folio.notes.feature.editor.domain

import dev.folio.notes.core.model.MarkdownBlockType
import dev.folio.notes.core.model.MarkdownInlineStyle
import dev.folio.notes.core.model.MarkdownSpanKind
import dev.folio.notes.core.model.TaskSummary
import dev.folio.notes.core.model.TextSelectionRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.experimental.runners.Enclosed
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

@RunWith(Enclosed::class)
class DefaultMarkdownEngineTest {

    @RunWith(Parameterized::class)
    class BlockAndInlineParsingParameterizedTest(
        private val label: String,
        private val input: String,
        private val expectedBlockType: MarkdownBlockType,
        private val expectedPrefixLength: Int,
        private val expectedVisibleText: String,
        private val expectedSpanKinds: Set<MarkdownSpanKind>,
    ) {
        private val engine = DefaultMarkdownEngine()

        @Test
        fun parsesBlockInlineAndPreviewAccurately() {
            val layout = engine.analyze(input)
            assertEquals("[$label] line count", 1, layout.lines.size)
            val line = layout.lines.single()
            assertEquals("[$label] blockType", expectedBlockType, line.blockType)
            assertEquals("[$label] prefixLength", expectedPrefixLength, line.prefixLength)

            val preview = engine.extractPreview(input)
            assertEquals("[$label] visibleText", expectedVisibleText, preview.visibleText)
            assertEquals("[$label] searchText", expectedVisibleText, preview.searchText)

            val actualKinds = layout.spans.map { it.kind }.toSet()
            for (expectedKind in expectedSpanKinds) {
                assertTrue(
                    "[$label] expected span kind $expectedKind in $actualKinds",
                    expectedKind in actualKinds,
                )
            }
        }

        companion object {
            @JvmStatic
            @Parameterized.Parameters(name = "{0}")
            fun cases(): List<Array<Any>> = listOf(
                arrayOf("H1", "# Título principal", MarkdownBlockType.HEADING_1, 2, "Título principal", setOf(MarkdownSpanKind.BLOCK_PREFIX, MarkdownSpanKind.HEADING_1)),
                arrayOf("H2", "## Antes de salir", MarkdownBlockType.HEADING_2, 3, "Antes de salir", setOf(MarkdownSpanKind.BLOCK_PREFIX, MarkdownSpanKind.HEADING_2)),
                arrayOf("H3", "### Subsección", MarkdownBlockType.HEADING_3, 4, "Subsección", setOf(MarkdownSpanKind.BLOCK_PREFIX, MarkdownSpanKind.HEADING_3)),
                arrayOf("H4_unknown_literal", "#### Cuatro", MarkdownBlockType.PARAGRAPH, 0, "#### Cuatro", emptySet<MarkdownSpanKind>()),
                arrayOf("Heading_no_space_literal", "#SinEspacio", MarkdownBlockType.PARAGRAPH, 0, "#SinEspacio", emptySet<MarkdownSpanKind>()),
                arrayOf("Bullet_dash", "- Comprar café ☕", MarkdownBlockType.BULLET_LIST, 2, "Comprar café ☕", setOf(MarkdownSpanKind.BLOCK_PREFIX)),
                arrayOf("Bullet_star", "* Elemento con asterisco", MarkdownBlockType.BULLET_LIST, 2, "Elemento con asterisco", setOf(MarkdownSpanKind.BLOCK_PREFIX)),
                arrayOf("Ordered_1", "1. Primer paso", MarkdownBlockType.ORDERED_LIST, 3, "Primer paso", setOf(MarkdownSpanKind.BLOCK_PREFIX)),
                arrayOf("Ordered_12", "12. Paso doce", MarkdownBlockType.ORDERED_LIST, 4, "Paso doce", setOf(MarkdownSpanKind.BLOCK_PREFIX)),
                arrayOf("Checklist_unchecked", "- [ ] Revisar el **informe**", MarkdownBlockType.CHECKLIST_UNCHECKED, 6, "Revisar el informe", setOf(MarkdownSpanKind.CHECKBOX_TOKEN, MarkdownSpanKind.BOLD, MarkdownSpanKind.SYNTAX_DELIMITER)),
                arrayOf("Checklist_checked_lower", "- [x] Subir el PDF", MarkdownBlockType.CHECKLIST_CHECKED, 6, "Subir el PDF", setOf(MarkdownSpanKind.CHECKBOX_TOKEN)),
                arrayOf("Checklist_checked_upper", "- [X] Enviar correo", MarkdownBlockType.CHECKLIST_CHECKED, 6, "Enviar correo", setOf(MarkdownSpanKind.CHECKBOX_TOKEN)),
                arrayOf("Quote", "> Llevar el adaptador", MarkdownBlockType.QUOTE, 2, "Llevar el adaptador", setOf(MarkdownSpanKind.BLOCK_PREFIX, MarkdownSpanKind.QUOTE_TEXT)),
                arrayOf("Inline_bold", "Texto **negrita** aquí", MarkdownBlockType.PARAGRAPH, 0, "Texto negrita aquí", setOf(MarkdownSpanKind.BOLD, MarkdownSpanKind.SYNTAX_DELIMITER)),
                arrayOf("Inline_italic", "Texto *cursiva* aquí", MarkdownBlockType.PARAGRAPH, 0, "Texto cursiva aquí", setOf(MarkdownSpanKind.ITALIC, MarkdownSpanKind.SYNTAX_DELIMITER)),
                arrayOf("Inline_strike", "Texto ~~tachado~~ aquí", MarkdownBlockType.PARAGRAPH, 0, "Texto tachado aquí", setOf(MarkdownSpanKind.STRIKETHROUGH, MarkdownSpanKind.SYNTAX_DELIMITER)),
                arrayOf("Inline_code", "Ejecuta `git status` ahora", MarkdownBlockType.PARAGRAPH, 0, "Ejecuta git status ahora", setOf(MarkdownSpanKind.INLINE_CODE, MarkdownSpanKind.SYNTAX_DELIMITER)),
                arrayOf("Code_priority_over_all", "`**no bold** *no italic* ~~no strike~~`", MarkdownBlockType.PARAGRAPH, 0, "**no bold** *no italic* ~~no strike~~", setOf(MarkdownSpanKind.INLINE_CODE)),
                arrayOf("Math_expression_literal", "2 * 3 * 4 = 24", MarkdownBlockType.PARAGRAPH, 0, "2 * 3 * 4 = 24", emptySet<MarkdownSpanKind>()),
                arrayOf("Unpaired_bold_literal", "**incompleto", MarkdownBlockType.PARAGRAPH, 0, "**incompleto", emptySet<MarkdownSpanKind>()),
                arrayOf("Unpaired_partial_bold_literal", "**incompleto*", MarkdownBlockType.PARAGRAPH, 0, "**incompleto*", emptySet<MarkdownSpanKind>()),
                arrayOf("Unpaired_italic_literal", "*incompleto", MarkdownBlockType.PARAGRAPH, 0, "*incompleto", emptySet<MarkdownSpanKind>()),
                arrayOf("Unpaired_strike_literal", "~~incompleto", MarkdownBlockType.PARAGRAPH, 0, "~~incompleto", emptySet<MarkdownSpanKind>()),
                arrayOf("Unpaired_code_literal", "`incompleto", MarkdownBlockType.PARAGRAPH, 0, "`incompleto", emptySet<MarkdownSpanKind>()),
                arrayOf("Escaped_star_literal", "Precio \\*literal\\* neto", MarkdownBlockType.PARAGRAPH, 0, "Precio \\*literal\\* neto", emptySet<MarkdownSpanKind>()),
                arrayOf("Escaped_tilde_literal", "Rango \\~\\~literal\\~\\~ ok", MarkdownBlockType.PARAGRAPH, 0, "Rango \\~\\~literal\\~\\~ ok", emptySet<MarkdownSpanKind>()),
                arrayOf("Escaped_backtick_literal", "Código \\`literal\\` ok", MarkdownBlockType.PARAGRAPH, 0, "Código \\`literal\\` ok", emptySet<MarkdownSpanKind>()),
                arrayOf("Emoji_and_diacritics_bold", "Tomar **café ☕** mañana", MarkdownBlockType.PARAGRAPH, 0, "Tomar café ☕ mañana", setOf(MarkdownSpanKind.BOLD)),
            )
        }
    }

    class EngineBehaviorTests {
        private val engine = DefaultMarkdownEngine()

        @Test
        fun inlineCodeBlocksInnerBoldItalicAndStrikethrough() {
            val layout = engine.analyze("`**bold** *italic* ~~strike~~`")
            assertEquals(1, layout.spans.count { it.kind == MarkdownSpanKind.INLINE_CODE })
            assertTrue(layout.spans.none { it.kind == MarkdownSpanKind.BOLD })
            assertTrue(layout.spans.none { it.kind == MarkdownSpanKind.ITALIC })
            assertTrue(layout.spans.none { it.kind == MarkdownSpanKind.STRIKETHROUGH })
        }

        @Test
        fun boldAndItalicCombined_parsesBothSpansCleanly() {
            val input = "***importante***"
            val layout = engine.analyze(input)
            assertTrue(layout.spans.any { it.kind == MarkdownSpanKind.BOLD })
            assertTrue(layout.spans.any { it.kind == MarkdownSpanKind.ITALIC })
            assertEquals("importante", engine.extractPreview(input).visibleText)

            // Toggling italic on full ***importante*** selection leaves **importante**
            val withoutItalic = engine.toggleInlineStyle(
                markdown = input,
                selection = TextSelectionRange(0, input.length),
                style = MarkdownInlineStyle.ITALIC,
            )
            assertEquals("**importante**", withoutItalic.text)
        }

        @Test
        fun universidadReferenceExample_previewAndTaskSummaryAndCheckboxToggle() {
            val markdown = """
                ## Antes de salir
                - [ ] Revisar el **informe**
                - [ ] Subir el PDF
                > Llevar el adaptador
            """.trimIndent()

            val preview = engine.extractPreview(markdown)
            assertEquals(
                listOf(
                    "Antes de salir",
                    "Revisar el informe",
                    "Subir el PDF",
                    "Llevar el adaptador",
                ),
                preview.visibleText.lines(),
            )
            assertEquals(TaskSummary(completed = 0, total = 2), preview.taskSummary)

            // Toggle first checkbox (lineIndex = 1)
            val toggled = engine.toggleTaskCheckbox(markdown, lineIndex = 1)
            val expectedAfterToggle = """
                ## Antes de salir
                - [x] Revisar el **informe**
                - [ ] Subir el PDF
                > Llevar el adaptador
            """.trimIndent()
            assertEquals(expectedAfterToggle, toggled.text)

            val previewAfterToggle = engine.extractPreview(toggled.text)
            assertEquals(TaskSummary(completed = 1, total = 2), previewAfterToggle.taskSummary)
            assertEquals(preview.visibleText, previewAfterToggle.visibleText)

            // Toggle back -> unchecked
            val toggledBack = engine.toggleTaskCheckbox(toggled.text, lineIndex = 1)
            assertEquals(markdown, toggledBack.text)
        }

        @Test
        fun toggleTaskCheckbox_handlesUppercaseXAndUntouchedNonChecklistLine() {
            val md = "- [X] Hecho\nPárrafo normal"
            val unchecked = engine.toggleTaskCheckbox(md, lineIndex = 0)
            assertEquals("- [ ] Hecho\nPárrafo normal", unchecked.text)

            val untouched = engine.toggleTaskCheckbox(md, lineIndex = 1)
            assertEquals(md, untouched.text)
        }

        @Test
        fun toggleInlineStyle_wrapsUnwrapsAndHandlesReversedSelectionWithEmoji() {
            val initial = "Tomar café ☕ hoy"
            // Reversed selection covering "café ☕" (indices 6..12 -> passed as 12..6)
            val wrapped = engine.toggleInlineStyle(
                markdown = initial,
                selection = TextSelectionRange(start = 12, end = 6),
                style = MarkdownInlineStyle.BOLD,
            )
            assertEquals("Tomar **café ☕** hoy", wrapped.text)
            assertEquals(TextSelectionRange(8, 14), wrapped.selection)

            // Toggling again unwraps outside delimiters without duplicating
            val unwrapped = engine.toggleInlineStyle(
                markdown = wrapped.text,
                selection = wrapped.selection,
                style = MarkdownInlineStyle.BOLD,
            )
            assertEquals(initial, unwrapped.text)
            assertEquals(TextSelectionRange(6, 12), unwrapped.selection)

            // Selecting INCLUDING delimiters unwraps inside delimiters
            val unwrappedInside = engine.toggleInlineStyle(
                markdown = wrapped.text,
                selection = TextSelectionRange(6, 16),
                style = MarkdownInlineStyle.BOLD,
            )
            assertEquals(initial, unwrappedInside.text)
            assertEquals(TextSelectionRange(6, 12), unwrappedInside.selection)
        }

        @Test
        fun toggleInlineStyle_collapsedCursorInsertsAndRemovesEmptyPairAndCleansOnExit() {
            val inserted = engine.toggleInlineStyle(
                markdown = "Hola ",
                selection = TextSelectionRange(5, 5),
                style = MarkdownInlineStyle.BOLD,
            )
            assertEquals("Hola ****", inserted.text)
            assertEquals(TextSelectionRange(7, 7), inserted.selection)
            assertEquals(5..8, inserted.insertedEmptyTokenRange)
            assertTrue(engine.activeFormattingAt(inserted.text, inserted.selection).isBold)

            // Second tap removes empty pair
            val removed = engine.toggleInlineStyle(
                markdown = inserted.text,
                selection = inserted.selection,
                style = MarkdownInlineStyle.BOLD,
            )
            assertEquals("Hola ", removed.text)
            assertEquals(TextSelectionRange(5, 5), removed.selection)
            assertNull(removed.insertedEmptyTokenRange)

            // removeUnusedEmptyTokens strips unused pair cleanly
            val cleaned = engine.removeUnusedEmptyTokens(
                markdown = inserted.text,
                emptyTokenRanges = listOfNotNull(inserted.insertedEmptyTokenRange),
            )
            assertEquals("Hola ", cleaned)

            // removeUnusedEmptyTokens does NOT delete if user typed inside
            val typed = "Hola **texto**"
            assertEquals(typed, engine.removeUnusedEmptyTokens(typed, listOf(5..8)))
        }

        @Test
        fun setBlockType_replacesExistingPrefixAndTogglesOffToParagraph() {
            val step1 = engine.setBlockType("Idea", TextSelectionRange(4, 4), MarkdownBlockType.HEADING_1)
            assertEquals("# Idea", step1.text)
            assertEquals(TextSelectionRange(6, 6), step1.selection)

            val step2 = engine.setBlockType(step1.text, step1.selection, MarkdownBlockType.CHECKLIST_UNCHECKED)
            assertEquals("- [ ] Idea", step2.text)
            assertEquals(TextSelectionRange(10, 10), step2.selection)

            val step3 = engine.setBlockType(step2.text, step2.selection, MarkdownBlockType.CHECKLIST_UNCHECKED)
            assertEquals("Idea", step3.text)
            assertEquals(TextSelectionRange(4, 4), step3.selection)
        }

        @Test
        fun handleEnter_continuesListsAndUncheckedChecklistAndExitsEmptyItems() {
            // Dash bullet continuation
            val dashBullet = engine.handleEnter("- Uno", TextSelectionRange(5, 5))
            assertNotNull(dashBullet)
            assertEquals("- Uno\n- ", dashBullet!!.text)
            assertEquals(TextSelectionRange(8, 8), dashBullet.selection)

            // Star bullet preserves '*'
            val starBullet = engine.handleEnter("* Uno", TextSelectionRange(5, 5))
            assertEquals("* Uno\n* ", starBullet!!.text)

            // Ordered increments N -> N+1
            val ordered = engine.handleEnter("2. Segundo", TextSelectionRange(10, 10))
            assertEquals("2. Segundo\n3. ", ordered!!.text)
            assertEquals(TextSelectionRange(14, 14), ordered.selection)

            // Checked checklist ALWAYS continues with unchecked "- [ ] "
            val checkedChecklist = engine.handleEnter("- [x] Completada", TextSelectionRange(16, 16))
            assertEquals("- [x] Completada\n- [ ] ", checkedChecklist!!.text)
            assertEquals(TextSelectionRange(23, 23), checkedChecklist.selection)

            // Empty bullet / ordered / checklist / quote exits list without phantom newline
            assertEquals("", engine.handleEnter("- ", TextSelectionRange(2, 2))!!.text)
            assertEquals("", engine.handleEnter("1. ", TextSelectionRange(3, 3))!!.text)
            assertEquals("", engine.handleEnter("- [ ] ", TextSelectionRange(6, 6))!!.text)
            assertEquals("", engine.handleEnter("> ", TextSelectionRange(2, 2))!!.text)

            // Non-empty paragraph or heading returns null
            assertNull(engine.handleEnter("Normal", TextSelectionRange(6, 6)))
            assertNull(engine.handleEnter("# Título", TextSelectionRange(8, 8)))
            assertEquals("> Cita\n> ", engine.handleEnter("> Cita", TextSelectionRange(6, 6))!!.text)
        }

        @Test
        fun handleBackspace_afterPrefixRemovesPrefixInOneStepAndPreservesTrailingText() {
            val fromChecklist = engine.handleBackspace("- [ ] Revisar", TextSelectionRange(6, 6))
            assertNotNull(fromChecklist)
            assertEquals("Revisar", fromChecklist!!.text)
            assertEquals(TextSelectionRange(0, 0), fromChecklist.selection)

            val fromHeading = engine.handleBackspace("## Antes", TextSelectionRange(3, 3))
            assertEquals("Antes", fromHeading!!.text)
            assertEquals(TextSelectionRange(0, 0), fromHeading.selection)

            // Not right after prefix -> null
            assertNull(engine.handleBackspace("- [ ] Revisar", TextSelectionRange(7, 7)))
            assertNull(engine.handleBackspace("Normal", TextSelectionRange(0, 0)))
        }

        @Test
        fun multilinePaste_isPreservedLiterallyByAnalyzeAndExtractPreview() {
            val pasted = "- [ ] Línea 1\n- [ ] Línea 2\n  espacios   preservados\n\nfin"
            val layout = engine.analyze(pasted)
            assertEquals(5, layout.lines.size)
            assertEquals(TaskSummary(0, 2), layout.taskSummary)
            assertEquals("Línea 1\nLínea 2\n  espacios   preservados\n\nfin", engine.extractPreview(pasted).visibleText)
        }

        @Test
        fun transformPlan_mapsOffsetsAccuratelyForInactiveAndActiveLines() {
            val md = "## Antes de salir\n- [ ] Revisar el **informe**"
            val layout = engine.analyze(md)

            // Inactive (no active line): "## " stripped, "- [ ] " -> 6 NBSP gutter, "**" stripped
            val inactivePlan = MarkdownTransformPlan.build(md, layout, activeLineIndex = null, cursorOffset = null)
            // Line 1 starts at index 18 in raw markdown; after stripping "## " (len 3), it starts at 15
            assertEquals(15, inactivePlan.mapOriginalToTransformed(18))

            // Active on line 1, cursor at end -> inline "**" stays visible on active line
            val activePlan = MarkdownTransformPlan.build(md, layout, activeLineIndex = 1, cursorOffset = md.length)
            assertFalse(activePlan.replacements.any { it.origStart >= 18 + 6 })
        }
    }
}

package dev.folio.notes.feature.editor.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowedRenderingTest {
    @Test
    fun renderWindowTouchesOnlyItsSpansAndPreservesOutsideOffsets() {
        val source = ("- [x] **café** 👩🏽‍💻\n> árbol\n").repeat(10_000)
        val layout = DefaultMarkdownEngine().analyze(source)
        for (first in listOf(0, 10_000, layout.lines.lastIndex - 1)) {
            val last = minOf(first + 7, layout.lines.lastIndex)
            val plan = MarkdownTransformPlan.build(source, layout, null, null, first..last)
            val start = layout.lines[first].start
            val end = layout.lines[last].end
            assertEquals(first..last, plan.lineIndices)
            assertTrue(plan.spanIndices.count() <= 40)
            assertTrue(plan.replacements.all { it.origStart >= start && it.origEnd <= end })
            assertEquals(start, plan.mapOriginalToTransformed(start))
            assertEquals(source.length, plan.mapTransformedToOriginal(plan.transformedLength))
            for (offset in listOf(0, (start - 1).coerceAtLeast(0), (end + 1).coerceAtMost(source.length))) {
                assertEquals(offset, plan.mapTransformedToOriginal(plan.mapOriginalToTransformed(offset)))
            }
            assertEquals(first, MarkdownTransformPlan.sourceLineAt(layout, start))
        }
    }

    @Test
    fun inverseAtHiddenOrExpandedSyntaxMapsToValidSourceBoundary() {
        val source = "before\n# heading\n> café\nafter"
        val layout = DefaultMarkdownEngine().analyze(source)
        val plan = MarkdownTransformPlan.build(source, layout, null, null, 1..2)
        assertEquals(source.indexOf("heading"), plan.mapTransformedToOriginal(source.indexOf('#')))
        for (offset in 0..plan.transformedLength) {
            val original = plan.mapTransformedToOriginal(offset)
            assertTrue(original in source.indices || original == source.length)
            if (offset > 0) assertTrue(plan.mapTransformedToOriginal(offset - 1) <= original)
        }
    }
}

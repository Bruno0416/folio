package dev.folio.notes.feature.editor

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.folio.notes.feature.editor.domain.MarkdownTransformPlan
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ViewportTextDrawingTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun visibleGlyphsMatchFullLayoutAtStartMiddleAndEnd() {
        val text = buildAnnotatedString {
            repeat(650) { index ->
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Nota $index ") }
                append("Árbol 🙂 مرحبا\n")
                if (index % 5 == 0) append("A longer paragraph that wraps across lines, with café and 日本語.\n")
            }
        }
        val plan = MarkdownTransformPlan(text.length, text.length, null, emptyList(), 0..0, IntRange.EMPTY)
        var useWindow by mutableStateOf(false)
        lateinit var scroll: ScrollState
        rule.setContent {
            val field = remember { TextFieldValue(text.text) }
            var measured by remember { mutableStateOf<TextLayoutResult?>(null) }
            scroll = rememberScrollState()
            Box(Modifier.size(260.dp, 180.dp).background(Color.White).testTag("viewport")) {
                Column(Modifier.verticalScroll(scroll)) {
                    val drawing = if (useWindow) {
                        Modifier.viewportTextDrawing(
                            field, text.text, { measured }, plan, { scroll.value..scroll.value + scroll.viewportSize },
                            focused = false, readOnly = false, cursorColor = Color.Black,
                        )
                    } else {
                        Modifier
                    }
                    BasicText(
                        text,
                        modifier = Modifier.fillMaxWidth().then(drawing),
                        style = TextStyle(fontSize = 17.sp, lineHeight = 25.sp, color = Color.Black),
                        onTextLayout = { measured = it },
                    )
                }
            }
        }
        val viewport = rule.onNodeWithTag("viewport")
        for (fraction in listOf(0f, 0.5f, 1f)) {
            rule.runOnIdle { useWindow = false }
            runBlocking { scroll.scrollTo((scroll.maxValue * fraction).toInt()) }
            rule.waitForIdle()
            val reference = viewport.captureToImage().asAndroidBitmap()
            rule.runOnIdle { useWindow = true }
            rule.waitForIdle()
            val actual = viewport.captureToImage().asAndroidBitmap()
            assertTrue("Glyph pixels differ at scroll fraction $fraction", reference.sameAs(actual))
        }
    }
}

package dev.folio.qa.visual

import Native
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.folio.notes.feature.editor.domain.DefaultMarkdownEngine

class ProbeActivity : ComponentActivity() {
    private val engine = DefaultMarkdownEngine()
    private var handle = 0L
    private lateinit var verify: () -> Unit

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mode = intent.getStringExtra("mode")!!
        require(mode in setOf("kotlin", "mirror"))
        val size = intent.getIntExtra("size", 20000)
        val fixture = "- [x] Café 🌻\n## Heading\nPlain e\u0301 العربية\n"
        val original = fixture.repeat(size / fixture.length).padEnd(size)
        val at = 7
        val id = intent.getStringExtra("run")
        var layout = if (mode == "kotlin") engine.analyze(original) else null
        if (mode == "mirror") handle = Native.open(original.toCharArray()).also { check(it > 0) }
        var current = TextFieldValue(original, TextRange(at))
        var edits = 0
        verify = {
            val inserted = buildString { repeat(edits) { append("abcdef"[it % 6]) } }
            val expected = original.replaceRange(at, at, inserted)
            check(current.text == expected && current.selection == TextRange(at + edits))
            if (handle != 0L) {
                check(Native.text(handle, -1, -1).concatToString() == expected)
            } else {
                check(layout == engine.analyze(expected))
            }
            Log.i("FolioVisualReceipt", "verified run=$id size=$size mode=$mode edits=$edits")
        }
        setContent {
            var shown by remember { mutableStateOf(current) }
            val focus = remember { FocusRequester() }
            val transformation = remember {
                VisualTransformation { source ->
                    val styled = buildAnnotatedString {
                        append(source)
                        addStyle(SpanStyle(fontWeight = FontWeight.Bold), 0, 6)
                    }
                    TransformedText(styled, OffsetMapping.Identity)
                }
            }
            Column(Modifier.fillMaxSize().background(Color.White)) {
                Spacer(Modifier.height(112.dp))
                BasicTextField(
                    value = shown,
                    onValueChange = { next ->
                        if (next.text != current.text) {
                            val pos = at + edits
                            check(next.text.length == current.text.length + 1 && next.selection == TextRange(pos + 1))
                            check(next.text[pos] == "abcdef"[edits % 6])
                            if (handle == 0L) {
                                layout = engine.analyzeEdit(current.text, requireNotNull(layout), next.text)
                                check(requireNotNull(layout).lines.first().prefixLength == 6)
                            } else {
                                check(Native.edit(handle, 1, pos, pos, charArrayOf(next.text[pos])) == pos + 1)
                                val changed = Native.info(handle, 1, 0, 0)
                                check(changed.contentEquals(intArrayOf(10, 0, 6)))
                            }
                            edits++
                        }
                        current = next
                        shown = next
                    },
                    visualTransformation = transformation,
                    textStyle = TextStyle(color = Color.Black, fontSize = 18.sp),
                    cursorBrush = SolidColor(Color.Red),
                    modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp).focusRequester(focus),
                )
            }
            LaunchedEffect(Unit) { focus.requestFocus() }
        }
    }

    override fun onPause() {
        super.onPause()
        verify()
    }

    override fun onDestroy() {
        if (handle != 0L) Native.close(handle)
        super.onDestroy()
    }
}

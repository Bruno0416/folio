@file:Suppress("DEPRECATION")
package dev.folio.notes.feature.locked

import android.content.ClipData
import android.os.PersistableBundle
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.text.AnnotatedString
import dev.folio.notes.app.MainActivity

internal fun ClipEntry.markPrivate(): ClipEntry = apply {
    clipData.description.extras = (clipData.description.extras ?: PersistableBundle()).apply {
        putBoolean("android.content.extra.IS_SENSITIVE", true)
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun PrivateSurface(activity: MainActivity, onLeave: () -> Unit, content: @Composable () -> Unit) {
    val view = LocalView.current
    val manager = LocalClipboardManager.current
    val clipboard = LocalClipboard.current
    val privateClipboard = remember(clipboard) {
        object : Clipboard by clipboard {
            override suspend fun setClipEntry(clipEntry: ClipEntry?) = clipboard.setClipEntry(clipEntry?.markPrivate())
        }
    }
    val privateManager = remember(manager) {
        object : ClipboardManager by manager {
            override fun setText(annotatedString: AnnotatedString) {
                manager.setClip(ClipData.newPlainText("", annotatedString.text).toClipEntry().markPrivate())
            }
            override fun setClip(clipEntry: ClipEntry?) = manager.setClip(clipEntry?.markPrivate())
        }
    }
    DisposableEffect(activity, view) {
        val previousAutofill = view.importantForAutofill
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        view.importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        onDispose {
            if (!activity.isChangingConfigurations) {
                onLeave()
                view.importantForAutofill = previousAutofill
                activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
        }
    }
    CompositionLocalProvider(
        LocalSaveableStateRegistry provides null,
        LocalClipboard provides privateClipboard,
        LocalClipboardManager provides privateManager,
    ) {
        InterceptPlatformTextInput(
            interceptor = { request, next ->
                next.startInputMethod { info ->
                    request.createInputConnection(info).also {
                        info.imeOptions = info.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or EditorInfo.IME_FLAG_NO_EXTRACT_UI
                    }
                }
            },
            content = content,
        )
    }
}

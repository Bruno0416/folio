package dev.folio.notes.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import io.github.bruno0416.fluent.icons.FluentIcons

internal object AppIcons {
    val Lock get() = FluentIcons.Filled.LockClosed
    val LockRegular get() = FluentIcons.Regular.LockClosed
    val NoteRegular get() = FluentIcons.Regular.DocumentText
    val ArchiveRegular get() = FluentIcons.Regular.Box
    val TrashRegular get() = FluentIcons.Regular.Delete
    val Theme get() = FluentIcons.Filled.DarkTheme
    val Palette get() = FluentIcons.Filled.Color
    val Amoled get() = FluentIcons.Filled.WeatherMoon
    val OpenChoice get() = FluentIcons.Filled.ChevronRight
    val PinInactive get() = FluentIcons.Regular.Pin
    val ReminderInactive get() = FluentIcons.Regular.Alert
    val AccessTime get() = FluentIcons.Filled.Clock
    val Archive get() = FluentIcons.Filled.Box
    val ArrowBack get() = FluentIcons.Filled.ArrowLeft
    val CalendarToday get() = FluentIcons.Filled.CalendarDay
    val Check get() = FluentIcons.Filled.Checkmark
    val CheckBox get() = FluentIcons.Filled.CheckboxChecked
    val Close get() = FluentIcons.Filled.Dismiss
    val Code get() = FluentIcons.Filled.Code
    val CreateNewFolder get() = FluentIcons.Filled.FolderAdd
    val Delete get() = FluentIcons.Filled.Delete
    val DeleteForever get() = FluentIcons.Filled.Delete
    val DeleteOutline get() = FluentIcons.Filled.Delete
    val Description get() = FluentIcons.Filled.DocumentText
    val DriveFileMove get() = FluentIcons.Filled.OpenFolder
    val Edit get() = FluentIcons.Filled.Edit
    val Folder get() = FluentIcons.Filled.Folder
    val FolderOff get() = FluentIcons.Regular.Folder
    val FormatBold get() = FluentIcons.Filled.TextBold
    val FormatItalic get() = FluentIcons.Filled.TextItalic
    val FormatListBulleted get() = FluentIcons.Filled.TextBulletList
    val FormatListNumbered get() = FluentIcons.Filled.TextNumberListLtr
    val FormatQuote get() = FluentIcons.Filled.Comment
    val FormatStrikethrough get() = FluentIcons.Filled.TextEditStyle
    val GridView get() = FluentIcons.Filled.Grid
    val Menu get() = FluentIcons.Filled.Navigation
    val MoreHoriz get() = FluentIcons.Filled.MoreHorizontal
    val MoreVert get() = FluentIcons.Filled.MoreVertical
    val NotificationsActive get() = FluentIcons.Filled.Alert
    val NotificationsOff get() = FluentIcons.Filled.AlertOff
    val PushPin get() = FluentIcons.Filled.Pin
    val Redo get() = FluentIcons.Filled.ArrowRedo
    val RestartAlt get() = FluentIcons.Filled.ArrowCounterclockwise
    val RestoreFromTrash get() = FluentIcons.Filled.ArrowUndo
    val Schedule get() = FluentIcons.Filled.ClockAlarm
    val Search get() = FluentIcons.Filled.Search
    val Settings get() = FluentIcons.Filled.Settings
    val Star get() = FluentIcons.Filled.Star
    val StarOutline get() = FluentIcons.Regular.Star
    val Title get() = FluentIcons.Filled.TextT
    val Unarchive get() = FluentIcons.Filled.ArrowExport
    val Undo get() = FluentIcons.Filled.ArrowUndo
    val ViewList get() = FluentIcons.Filled.List
    val Warning get() = FluentIcons.Filled.Warning
    val Language get() = FluentIcons.Filled.LocalLanguage
    val Accessibility get() = FluentIcons.Filled.Accessibility
    val ReduceMotion get() = FluentIcons.Filled.Sparkle
    val Key get() = FluentIcons.Filled.Key
    val Biometrics get() = FluentIcons.Filled.ShieldKeyhole
    val Info get() = FluentIcons.Filled.Info
    val OpenExternal get() = FluentIcons.Filled.ArrowUpRight
    val PrivacyPolicy get() = FluentIcons.Filled.ShieldCheckmark
    val Storage get() = FluentIcons.Filled.Storage
    val PrivateSecurity get() = FluentIcons.Filled.LockShield
    val Permissions get() = FluentIcons.Filled.Apps
    val Licenses get() = FluentIcons.Filled.Certificate
    val Credits get() = FluentIcons.Filled.Heart
    val License get() = FluentIcons.Filled.Document
    val SourceCode get() = FluentIcons.Filled.Code
    val ReportIssue get() = FluentIcons.Filled.Bug
    val ReleaseNotes get() = FluentIcons.Filled.News
    val Person get() = FluentIcons.Filled.Person
    val Library get() = FluentIcons.Filled.Library
    val Backspace get() = FluentSupplementIcons.BackspaceFilled
    val Fingerprint get() = FluentSupplementIcons.FingerprintFilled

    /**
     * Phone with vibration marks. The Fluent catalog in use has no vibration glyph, so this filled
     * 24 dp vector follows Fluent's geometry: 1.5 dp strokes rendered as rounded filled shapes.
     */
    val Haptics: ImageVector by lazy {
        ImageVector.Builder("Haptics", 24.dp, 24.dp, 24f, 24f).apply {
            path(fill = SolidColor(Color.Black)) {
                // Phone body: 8 x 16 rounded rectangle centred at x = 12.
                moveTo(10f, 4f); horizontalLineTo(14f)
                curveTo(15.1f, 4f, 16f, 4.9f, 16f, 6f); verticalLineTo(18f)
                curveTo(16f, 19.1f, 15.1f, 20f, 14f, 20f); horizontalLineTo(10f)
                curveTo(8.9f, 20f, 8f, 19.1f, 8f, 18f); verticalLineTo(6f)
                curveTo(8f, 4.9f, 8.9f, 4f, 10f, 4f); close()
            }
            listOf(5.25f, 18.75f).forEach { x ->
                path(fill = SolidColor(Color.Black)) {
                    moveTo(x - 0.75f, 8.75f); curveTo(x - 0.75f, 8.34f, x - 0.41f, 8f, x, 8f)
                    curveTo(x + 0.41f, 8f, x + 0.75f, 8.34f, x + 0.75f, 8.75f); verticalLineTo(15.25f)
                    curveTo(x + 0.75f, 15.66f, x + 0.41f, 16f, x, 16f); curveTo(x - 0.41f, 16f, x - 0.75f, 15.66f, x - 0.75f, 15.25f)
                    close()
                }
            }
            listOf(2.25f, 21.75f).forEach { x ->
                path(fill = SolidColor(Color.Black)) {
                    moveTo(x - 0.75f, 10.75f); curveTo(x - 0.75f, 10.34f, x - 0.41f, 10f, x, 10f)
                    curveTo(x + 0.41f, 10f, x + 0.75f, 10.34f, x + 0.75f, 10.75f); verticalLineTo(13.25f)
                    curveTo(x + 0.75f, 13.66f, x + 0.41f, 14f, x, 14f); curveTo(x - 0.41f, 14f, x - 0.75f, 13.66f, x - 0.75f, 13.25f)
                    close()
                }
            }
        }.build()
    }
}

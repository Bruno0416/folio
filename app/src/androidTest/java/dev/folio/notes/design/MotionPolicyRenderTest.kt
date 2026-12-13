package dev.folio.notes.design

import android.graphics.Bitmap
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import dev.folio.notes.app.rememberNavMotion
import androidx.compose.runtime.getValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.SheetState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.NavHostController
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.folio.notes.core.model.AppearanceSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/**
 * Rendered A/B evidence for the motion policy. Each scenario is played with the Compose test clock
 * paused and the window captured at 16, 50, 100, 150 and 250 ms and at rest. The share of pixels that
 * still differ from the resting frame shows whether a surface travelled through intermediate states.
 *
 * Expressive must still be moving at 50 ms. Reduced must already match its resting frame at 50 ms.
 * When Android's animator scale is 0 (Disabled), both runs must be instant. Frames and a CSV are
 * written to the additional test output under `motion-ab` and logged with the `MotionAB` tag.
 */
@OptIn(ExperimentalMaterial3Api::class)
@RunWith(AndroidJUnit4::class)
class MotionPolicyRenderTest {
    @get:Rule val compose = createComposeRule()

    private val reduce = mutableStateOf(false)
    private val show = mutableStateOf(false)
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val systemDisabled =
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    // AGP pulls this directory into build/outputs/connected_android_test_additional_output.
    private val outDir = File(
        InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
            ?: context.getExternalFilesDir(null)!!.path,
        "motion-ab",
    ).apply { mkdirs() }
    private val sampleTimes = listOf(16L, 50L, 100L, 150L, 250L)

    private fun stage(content: @Composable () -> Unit) {
        compose.setContent {
            FolioTheme(settings = AppearanceSettings(reduceMotion = reduce.value)) {
                Box(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("stage"),
                    contentAlignment = Alignment.Center,
                ) { content() }
            }
        }
        compose.waitForIdle()
    }

    private fun lastRoot(): SemanticsNodeInteraction = compose.onAllNodes(isRoot()).onLast()
    private fun dialogWindow(): SemanticsNodeInteraction = compose.onNode(isDialog())
    private fun popupWindow(): SemanticsNodeInteraction = compose.onNode(isPopup())

    /** Plays [trigger] with a paused clock and returns the differing share at each sample time. */
    private fun play(name: String, capture: () -> SemanticsNodeInteraction, trigger: () -> Unit): List<Double> {
        compose.mainClock.autoAdvance = false
        compose.runOnUiThread(trigger)
        val frames = mutableListOf<ImageBitmap>()
        var elapsed = 0L
        for (t in sampleTimes) {
            compose.mainClock.advanceTimeBy(t - elapsed)
            elapsed = t
            compose.waitForIdle()
            frames += capture().captureToImage()
        }
        compose.mainClock.advanceTimeBy(3_000)
        compose.waitForIdle()
        val rest = capture().captureToImage()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        val diffs = frames.map { difference(it, rest) }
        val mode = when {
            systemDisabled -> "disabled"
            reduce.value -> "reduced"
            else -> "expressive"
        }
        frames.forEachIndexed { i, frame -> save(frame, "${name}_${mode}_${sampleTimes[i]}ms") }
        save(rest, "${name}_${mode}_rest")
        val row = "$name,$mode," + diffs.joinToString(",") { "%.4f".format(java.util.Locale.ROOT, it) }
        File(outDir, "motion-ab.csv").appendText(row + "\n")
        android.util.Log.i("MotionAB", row)
        return diffs
    }

    private fun save(image: ImageBitmap, file: String) {
        File(outDir, "$file.png").outputStream().use {
            image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    /** Share of pixels whose colour differs by more than a small tolerance; 1 when sizes differ. */
    private fun difference(a: ImageBitmap, b: ImageBitmap): Double {
        if (a.width != b.width || a.height != b.height) return 1.0
        val pa = IntArray(a.width * a.height).also { a.asAndroidBitmap().getPixels(it, 0, a.width, 0, 0, a.width, a.height) }
        val pb = IntArray(b.width * b.height).also { b.asAndroidBitmap().getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        var differing = 0
        for (i in pa.indices) {
            val x = pa[i]
            val y = pb[i]
            if (x == y) continue
            val d = maxOf(
                abs((x shr 16 and 0xFF) - (y shr 16 and 0xFF)),
                abs((x shr 8 and 0xFF) - (y shr 8 and 0xFF)),
                abs((x and 0xFF) - (y and 0xFF)),
            )
            if (d > 8) differing++
        }
        return differing.toDouble() / pa.size
    }

    /** Runs [name] in Expressive, then Reduced, then Expressive again without recreating anything. */
    private fun abScenario(
        name: String,
        capture: () -> SemanticsNodeInteraction,
        reset: () -> Unit,
        expressiveMin: Double = 0.01,
        reducedMax: Double = 0.003,
        trigger: () -> Unit,
    ) {
        for ((run, reduced) in listOf(false, true, false).withIndex()) {
            compose.runOnUiThread { reset(); reduce.value = reduced }
            compose.waitForIdle()
            val diffs = play(if (run == 2) "${name}_again" else name, capture, trigger)
            val at50 = diffs[1]
            if (reduced || systemDisabled) {
                assertTrue("$name reduced still moving at 50 ms: $diffs", at50 < reducedMax)
            } else {
                assertTrue("$name expressive already at rest at 50 ms: $diffs", at50 > expressiveMin)
            }
        }
    }

    @Test fun dialogScalesInExpressiveAndAppearsAtOnceWhenReduced() {
        stage {
            if (show.value) {
                FolioAlertDialog(
                    onDismissRequest = { show.value = false },
                    title = "Motion probe",
                    confirmButton = { TextButton(onClick = { dismiss() }) { Text("OK") } },
                    text = { Text("Dialog body used to compare frames.") },
                )
            }
        }
        abScenario("dialog", ::dialogWindow, reset = { show.value = false }) { show.value = true }
    }

    @Test fun bottomSheetSlidesInExpressiveAndAppearsAtOnceWhenReduced() {
        stage {
            if (show.value) {
                ModalBottomSheet(onDismissRequest = { show.value = false }) {
                    Box(Modifier.fillMaxWidth().height(280.dp)) { Text("Sheet") }
                }
            }
        }
        abScenario("sheet", ::dialogWindow, reset = { show.value = false }) { show.value = true }
    }

    @Test fun menuExpandsInExpressiveAndAppearsAtOnceWhenReduced() {
        stage {
            Box {
                Text("Anchor")
                FolioMenu(expanded = show.value, onDismissRequest = { show.value = false }) {
                    FolioMenuItem(text = { Text("First action") }, onClick = {}, first = true)
                    FolioMenuItem(text = { Text("Second action") }, onClick = {}, last = true)
                }
            }
        }
        abScenario("menu", ::popupWindow, reset = { show.value = false }) { show.value = true }
    }

    @Test fun drawerSlidesInExpressiveAndOpensAtOnceWhenReduced() {
        lateinit var drawer: DrawerState
        lateinit var scope: CoroutineScope
        stage {
            drawer = rememberDrawerState(DrawerValue.Closed)
            scope = rememberCoroutineScope()
            ModalNavigationDrawer(drawerState = drawer, drawerContent = { ModalDrawerSheet { Text("Drawer") } }) {
                Box(Modifier.fillMaxSize()) { Text("Library") }
            }
        }
        abScenario(
            "drawer",
            ::lastRoot,
            reset = { scope.launch { drawer.snapTo(DrawerValue.Closed) } },
        ) { scope.launch { drawer.open() } }
    }

    @Test fun contentFadesThroughInExpressiveAndSwapsAtOnceWhenReduced() {
        stage {
            val motion = rememberFolioMotion()
            AnimatedContent(targetState = show.value, transitionSpec = { motion.fadeThrough() }, label = "probe") { b ->
                Box(Modifier.fillMaxSize().background(if (b) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.background)) {
                    Text(if (b) "Grid" else "List")
                }
            }
        }
        abScenario("content", ::lastRoot, reset = { show.value = false }) { show.value = true }
    }

    @Test fun switchThumbMovesInExpressiveAndJumpsWhenReduced() {
        stage {
            SettingsListItem(
                title = "Reduce motion",
                supporting = null,
                icon = AppIcons.Check,
                position = GroupPosition.Single,
                onClick = { show.value = !show.value },
                checked = show.value,
            )
        }
        // The thumb covers a small share of the window, so the thresholds are scaled down.
        abScenario("switch", ::lastRoot, reset = { show.value = false }, expressiveMin = 0.0008, reducedMax = 0.0001) {
            show.value = true
        }
    }

    @Test fun navigationSlidesInExpressiveAndSwitchesAtOnceWhenReduced() {
        lateinit var nav: NavHostController
        stage {
            nav = rememberNavController()
            // Same path as FolioNavHost: the graph is built once and reads the policy through state.
            val motion by rememberNavMotion()
            NavHost(
                navController = nav,
                startDestination = "library",
                enterTransition = { motion.forwardEnter(divisor = 6) },
                exitTransition = { motion.fadeExit() },
                popEnterTransition = { motion.fadeEnter() },
                popExitTransition = { motion.backExit() },
            ) {
                composable("library") { Box(Modifier.fillMaxSize()) { Text("Library") } }
                composable("editor") {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.secondaryContainer)) { Text("Editor") }
                }
            }
        }
        abScenario(
            "navigation",
            ::lastRoot,
            reset = { if (nav.currentDestination?.route == "editor") nav.popBackStack() },
        ) { nav.navigate("editor") }
    }

    @Test fun bottomSheetHidesInExpressiveAndClosesAtOnceWhenReduced() {
        lateinit var sheet: SheetState
        lateinit var scope: CoroutineScope
        stage {
            sheet = rememberModalBottomSheetState()
            scope = rememberCoroutineScope()
            InstantMaterialMotionWhenReduced {
                ModalBottomSheet(sheetState = sheet, onDismissRequest = {}) {
                    ReducedMaterialMotionInside { Box(Modifier.fillMaxWidth().height(280.dp)) { Text("Sheet") } }
                }
            }
        }
        abScenario(
            "sheet_hide",
            ::dialogWindow,
            reset = { scope.launch { sheet.show() } },
        ) { scope.launch { sheet.hide() } }
    }

    @Test fun drawerClosesInExpressiveAndAtOnceWhenReduced() {
        lateinit var drawer: DrawerState
        lateinit var scope: CoroutineScope
        stage {
            drawer = rememberDrawerState(DrawerValue.Open)
            scope = rememberCoroutineScope()
            InstantMaterialMotionWhenReduced {
                ModalNavigationDrawer(
                    drawerState = drawer,
                    drawerContent = { ReducedMaterialMotionInside { ModalDrawerSheet { Text("Drawer") } } },
                ) {
                    ReducedMaterialMotionInside { Box(Modifier.fillMaxSize()) { Text("Library") } }
                }
            }
        }
        abScenario(
            "drawer_close",
            ::lastRoot,
            reset = { scope.launch { drawer.snapTo(DrawerValue.Open) } },
        ) { scope.launch { drawer.close() } }
    }
}

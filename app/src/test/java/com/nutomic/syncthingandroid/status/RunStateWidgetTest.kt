package com.nutomic.syncthingandroid.status

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.nutomic.syncthingandroid.R
import com.nutomic.syncthingandroid.activities.MainActivity
import com.nutomic.syncthingandroid.runstate.LiveRunState
import com.nutomic.syncthingandroid.runstate.RunSnapshot
import com.nutomic.syncthingandroid.runstate.RunState
import com.nutomic.syncthingandroid.runstate.StateAction
import com.nutomic.syncthingandroid.service.RunConditionEvaluator.Decision
import com.nutomic.syncthingandroid.service.RunConditionEvaluator.Reason
import com.nutomic.syncthingandroid.service.SyncthingService
import java.util.Locale
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [37])
class RunStateWidgetTest {

    private lateinit var context: Context
    private val draws = mutableListOf<IntArray>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        // English resources, whatever the test machine's locale is.
        val res = context.resources
        val config = Configuration(res.configuration)
        config.setLocale(Locale.ENGLISH)
        @Suppress("DEPRECATION")
        res.updateConfiguration(config, res.displayMetrics)
        LiveRunState.resetForTest()
        GlanceSurfaces.resetForTest()
    }

    @After
    fun tearDown() {
        GlanceSurfaces.resetForTest()
        LiveRunState.resetForTest()
    }

    private fun snapshot(
        state: RunState,
        completion: Int = 100,
        devices: Int = 3,
        decision: Decision? = null,
    ) = RunSnapshot(true, state, decision, completion, devices)

    private fun model(s: RunSnapshot) = WidgetModels.of(context.resources, s)

    private fun inflate(model: WidgetModel, wide: Boolean): View =
        RunStateWidget.views(context, model, wide).apply(context, FrameLayout(context))

    private fun pausedByRules() =
        model(snapshot(RunState.PAUSED_BY_RULES, decision = Decision(false, listOf(Reason.NOT_ON_WIFI), false, 0)))

    // SPEC:ui-design:R26
    @Test
    fun wide_pausedByRules_wordLineButton() {
        val view = inflate(pausedByRules(), wide = true)

        assertThat(view.findViewById<TextView>(R.id.fork_widget_word).text.toString()).isEqualTo("Paused")
        assertThat(view.findViewById<TextView>(R.id.fork_widget_line).text.toString()).isEqualTo("No Wi-Fi")
        val button = view.findViewById<TextView>(R.id.fork_widget_button)
        assertThat(button.visibility).isEqualTo(View.VISIBLE)
        assertThat(button.text.toString()).isEqualTo("Run anyway")
        assertThat(view.findViewById<View>(R.id.fork_widget_button_icon)).isNull()
    }

    // SPEC:ui-design:R26
    @Test
    fun narrow_iconButton_labelInContentDescription() {
        val view = inflate(pausedByRules(), wide = false)

        val button = view.findViewById<ImageButton>(R.id.fork_widget_button_icon)
        assertThat(button.visibility).isEqualTo(View.VISIBLE)
        assertThat(button.contentDescription.toString()).isEqualTo("Run anyway")
        assertThat(button.drawable).isNotNull()
        assertThat(view.findViewById<View>(R.id.fork_widget_button)).isNull()
        assertThat(view.findViewById<TextView>(R.id.fork_widget_word).text.toString()).isEqualTo("Paused")
        assertThat(view.findViewById<TextView>(R.id.fork_widget_line).text.toString()).isEqualTo("No Wi-Fi")
    }

    // SPEC:ui-design:R26
    @Test
    fun narrow_eachAction_hasIcon() {
        val expected = mapOf(
            StateAction.PAUSE to R.drawable.fork_ic_shortcut_pause,
            StateAction.RUN_ANYWAY to R.drawable.fork_ic_shortcut_run_anyway,
            StateAction.FOLLOW_RULES to R.drawable.fork_ic_shortcut_follow_rules,
            StateAction.OPEN_STATUS to R.drawable.fork_ic_widget_open,
        )
        assertThat(expected.keys).containsExactlyElementsIn(StateAction.entries)
        for ((action, icon) in expected) {
            assertWithMessage("$action").that(RunStateWidget.actionIcon(action)).isEqualTo(icon)
            val m = WidgetModel("Running", null, R.drawable.fork_ic_state_running, WidgetTint.PRIMARY, action, false)
            val button = inflate(m, wide = false).findViewById<ImageButton>(R.id.fork_widget_button_icon)
            assertWithMessage("$action").that(button.drawable).isNotNull()
            assertWithMessage("$action").that(button.contentDescription.toString())
                .isEqualTo(context.getString(action.label))
        }
    }

    // SPEC:ui-design:R26
    @Test
    fun starting_buttonHidden() {
        val m = model(snapshot(RunState.STARTING, completion = -1))

        val wide = inflate(m, wide = true)
        assertThat(wide.findViewById<View>(R.id.fork_widget_button).visibility).isEqualTo(View.GONE)
        assertThat(wide.findViewById<View>(R.id.fork_widget_line).visibility).isEqualTo(View.GONE)
        val narrow = inflate(m, wide = false)
        assertThat(narrow.findViewById<View>(R.id.fork_widget_button_icon).visibility).isEqualTo(View.GONE)
    }

    // SPEC:ui-design:R06
    @Test
    fun talkBack_readsTheWordOnce() {
        for (state in RunState.entries) {
            val m = model(snapshot(state, completion = 42))
            for (wide in listOf(true, false)) {
                val view = inflate(m, wide)
                val icon = view.findViewById<ImageView>(R.id.fork_widget_icon)
                val word = view.findViewById<TextView>(R.id.fork_widget_word)
                assertWithMessage("$state wide=$wide").that(word.text.toString()).isEqualTo(m.word)
                assertWithMessage("$state wide=$wide").that(icon.contentDescription).isNull()
                assertWithMessage("$state wide=$wide").that(icon.importantForAccessibility)
                    .isEqualTo(View.IMPORTANT_FOR_ACCESSIBILITY_NO)
                assertWithMessage("$state wide=$wide").that(icon.drawable).isNotNull()
            }
        }
    }

    /** Forgets what was started or sent so far, then clicks [id] in [view]. */
    private fun click(view: View, id: Int) {
        shadowOf(context as Application).clearNextStartedActivities()
        shadowOf(context as Application).clearBroadcastIntents()
        assertThat(view.findViewById<View>(id).performClick()).isTrue()
        idle()
    }

    // SPEC:ui-design:R26
    @Test
    fun running_textOpensStatus() {
        val view = inflate(model(snapshot(RunState.RUNNING)), wide = true)

        click(view, R.id.fork_widget_text)

        val started = shadowOf(context as Application).nextStartedActivity
        assertThat(started.component).isEqualTo(ComponentName(context, MainActivity::class.java))
        assertThat(started.getBooleanExtra(MainActivity.EXTRA_OPEN_STATUS, false)).isTrue()
    }

    // SPEC:ui-design:R26
    @Test
    fun notRunning_textOpensApp_buttonHidden() {
        val m = model(RunSnapshot(false, RunState.STOPPED, null, -1, 0))
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent(context, MainActivity::class.java)
        for (wide in listOf(true, false)) {
            val view = inflate(m, wide)
            val button = if (wide) R.id.fork_widget_button else R.id.fork_widget_button_icon
            assertWithMessage("wide=$wide").that(view.findViewById<View>(button).visibility).isEqualTo(View.GONE)
            assertWithMessage("wide=$wide").that(view.findViewById<TextView>(R.id.fork_widget_word).text.toString())
                .isEqualTo("Syncthing")

            click(view, R.id.fork_widget_text)

            val started = shadowOf(context as Application).nextStartedActivity
            assertWithMessage("wide=$wide").that(started.component).isEqualTo(launch.component)
            assertWithMessage("wide=$wide").that(started.hasExtra(MainActivity.EXTRA_OPEN_STATUS)).isFalse()
        }
    }

    // SPEC:ui-design:R25
    @Test
    fun button_sendsStateAction() {
        for (wide in listOf(true, false)) {
            val view = inflate(pausedByRules(), wide)

            click(view, if (wide) R.id.fork_widget_button else R.id.fork_widget_button_icon)

            val sent = shadowOf(context as Application).broadcastIntents
            assertWithMessage("wide=$wide").that(sent).hasSize(1)
            val expected = StateActionReceiver.intent(context, StateAction.RUN_ANYWAY)
            assertWithMessage("wide=$wide").that(sent[0].filterEquals(expected)).isTrue()
            assertWithMessage("wide=$wide").that(sent[0].getStringExtra("action")).isEqualTo(StateAction.RUN_ANYWAY.name)
        }
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun installWithOneWidget() {
        val manager = AppWidgetManager.getInstance(context)
        shadowOf(manager).bindAppWidgetId(1, ComponentName(context, RunStateWidget::class.java))
        GlanceSurfaces.drawsForTest = { draws.add(it) }
        GlanceSurfaces.install(context)
        idle()
        draws.clear()
    }

    // SPEC:ui-design:R26
    @Test
    fun install_redrawsOnce() {
        val manager = AppWidgetManager.getInstance(context)
        shadowOf(manager).bindAppWidgetId(1, ComponentName(context, RunStateWidget::class.java))
        GlanceSurfaces.drawsForTest = { draws.add(it) }

        GlanceSurfaces.install(context)
        assertThat(draws).isEmpty()
        idle()
        GlanceSurfaces.install(context)
        idle()

        assertThat(draws).hasSize(1)
        assertThat(draws[0].toList()).containsExactly(1)
    }

    // SPEC:ui-design:R26
    @Test
    fun sameModel_drawsOnce() {
        installWithOneWidget()

        LiveRunState.onServiceState(SyncthingService.State.ACTIVE)
        LiveRunState.onCompletion(100, 3)
        LiveRunState.onDecision(Decision(true, emptyList(), false, 0))
        idle()
        val drawn = draws.size
        // A new decision changes the snapshot but not what a running widget shows.
        LiveRunState.onDecision(Decision(true, emptyList(), false, 5))
        idle()

        assertThat(LiveRunState.current().decision!!.minutesSinceLastRun).isEqualTo(5)
        assertThat(drawn).isAtLeast(1)
        assertThat(draws).hasSize(drawn)
        assertThat(draws.last().toList()).containsExactly(1)
    }

    // SPEC:ui-design:R26
    @Test
    fun newModel_redraws() {
        installWithOneWidget()

        LiveRunState.onServiceState(SyncthingService.State.ACTIVE)
        LiveRunState.onCompletion(42, 3)
        idle()
        val drawn = draws.size
        LiveRunState.onCompletion(43, 3)
        // The listener runs at once, the redraw only once the main thread is free.
        assertThat(draws).hasSize(drawn)
        idle()

        assertThat(draws).hasSize(drawn + 1)
        assertThat(draws.last().toList()).containsExactly(1)
    }

    // SPEC:ui-design:R04
    @Test
    fun darkModeChange_redraws() {
        installWithOneWidget()
        val app = context as Application
        val start = Configuration(context.resources.configuration)
        val night = Configuration(start)
        val flipped = if ((start.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES) {
            Configuration.UI_MODE_NIGHT_NO
        } else {
            Configuration.UI_MODE_NIGHT_YES
        }
        night.uiMode = (start.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or flipped

        app.onConfigurationChanged(night)
        idle()
        assertThat(draws).hasSize(1)
        // Another change that keeps the night bits, the locales and the text size does not redraw.
        val sameNight = Configuration(night)
        sameNight.orientation = if (night.orientation == Configuration.ORIENTATION_LANDSCAPE) {
            Configuration.ORIENTATION_PORTRAIT
        } else {
            Configuration.ORIENTATION_LANDSCAPE
        }
        app.onConfigurationChanged(sameNight)
        idle()
        assertThat(draws).hasSize(1)
        app.onConfigurationChanged(start)
        idle()
        assertThat(draws).hasSize(2)
    }

    // SPEC:ui-design:R26
    @Test
    fun localeChange_redraws() {
        installWithOneWidget()
        val app = context as Application
        val italian = Configuration(context.resources.configuration)
        italian.setLocale(Locale.ITALIAN)

        app.onConfigurationChanged(italian)
        idle()
        assertThat(draws).hasSize(1)
        app.onConfigurationChanged(Configuration(italian))
        idle()
        assertThat(draws).hasSize(1)
    }

    // SPEC:ui-design:R04 — a new wallpaper reaches the app as a configuration change that keeps
    // the night bits, locales and text size; the widget redraws only if its colours changed.
    @Test
    fun wallpaperColourChange_redrawsOnConfigurationChange() {
        var colours = 0x112233 to 0.5
        GlanceSurfaces.coloursForTest = { colours }
        installWithOneWidget()
        val app = context as Application
        val same = Configuration(context.resources.configuration)

        app.onConfigurationChanged(same)
        idle()
        assertThat(draws).isEmpty()
        colours = 0x445566 to 0.5
        app.onConfigurationChanged(Configuration(same))
        idle()
        assertThat(draws).hasSize(1)
        app.onConfigurationChanged(Configuration(same))
        idle()
        assertThat(draws).hasSize(1)
    }

    // SPEC:ui-design:R04 — high contrast (level 1.0) is picked up from the contrast callback.
    @Test
    fun contrastChange_redrawsOnce() {
        var colours = 0x112233 to 0.5
        GlanceSurfaces.coloursForTest = { colours }
        installWithOneWidget()

        assertThat(GlanceSurfaces.coloursChanged(context)).isFalse()
        colours = 0x112233 to 1.0
        assertThat(GlanceSurfaces.coloursChanged(context)).isTrue()
        // The wallpaper callback may report the same change again: no second drawing.
        assertThat(GlanceSurfaces.coloursChanged(context)).isFalse()
        idle()
        assertThat(draws).hasSize(1)
    }

    // SPEC:ui-design:R26 — the text size moves the 4 x 1 switch, so a text size change redraws.
    @Test
    fun fontScaleChange_redraws() {
        installWithOneWidget()
        val app = context as Application
        val large = Configuration(context.resources.configuration)
        large.fontScale = 2f

        app.onConfigurationChanged(large)
        idle()
        assertThat(draws).hasSize(1)
        app.onConfigurationChanged(Configuration(large))
        idle()
        assertThat(draws).hasSize(1)
    }

    /**
     * The colour the vector [res] is filled with, read through the colour resource its path
     * names, so the configuration's night bit decides it. (Robolectric does not draw vectors.)
     */
    private fun fillOf(res: Int): Int {
        val xml = context.resources.getXml(res)
        while (xml.next() != android.content.res.XmlResourceParser.END_DOCUMENT) {
            if (xml.eventType == android.content.res.XmlResourceParser.START_TAG && xml.name == "path") {
                val ref = xml.getAttributeResourceValue("http://schemas.android.com/apk/res/android", "fillColor", 0)
                assertWithMessage("fillColor of the path in $res is a colour resource").that(ref).isNotEqualTo(0)
                return context.getColor(ref)
            }
        }
        error("no path in $res")
    }

    // SPEC:ui-design:R04
    @Test
    @Config(sdk = [30])
    fun below12_iconUsesNightAwareDrawable() {
        val models = listOf(
            Triple(
                model(RunSnapshot(false, RunState.STOPPED, null, -1, 0)),
                R.drawable.fork_widget_ic_paused_muted, R.color.fork_widget_on_surface_variant,
            ),
            Triple(
                model(snapshot(RunState.RUNNING)),
                R.drawable.fork_widget_ic_running_primary, R.color.fork_widget_primary,
            ),
            Triple(
                model(snapshot(RunState.STOPPED, completion = -1)),
                R.drawable.fork_widget_ic_fault_error, R.color.fork_widget_error,
            ),
        )
        for ((m, drawable, role) in models) {
            for (wide in listOf(true, false)) {
                val icon = inflate(m, wide).findViewById<ImageView>(R.id.fork_widget_icon)

                assertWithMessage("${m.word} wide=$wide").that(icon.colorFilter).isNull()
                // RemoteViews keeps the resource id to itself, so the id comes from the helper
                // that draw() uses, and the view shows a drawable with no filter on it.
                assertWithMessage("${m.word} wide=$wide").that(RunStateWidget.coloured(m)).isEqualTo(drawable)
                assertWithMessage("${m.word} wide=$wide").that(icon.drawable).isNotNull()
                assertWithMessage("${m.word} wide=$wide").that(fillOf(drawable)).isEqualTo(context.getColor(role))
            }
        }
    }

    /** The outline of a vector drawable. */
    private fun pathOf(res: Int): String {
        val xml = context.resources.getXml(res)
        while (xml.next() != android.content.res.XmlResourceParser.END_DOCUMENT) {
            if (xml.eventType == android.content.res.XmlResourceParser.START_TAG && xml.name == "path") {
                return xml.getAttributeValue("http://schemas.android.com/apk/res/android", "pathData")
            }
        }
        error("no path in $res")
    }

    /** Each state's copy for Android 11 and below: the same outline as its icon, in its role colour. */
    // SPEC:ui-design:R04, SPEC:ui-design:R06
    @Test
    @Config(sdk = [30])
    fun below12_everyStateHasACopyOfItsIcon() {
        for (state in RunState.entries) {
            val m = model(snapshot(state))
            val copy = RunStateWidget.coloured(m)
            val role = when (m.tint) {
                WidgetTint.PRIMARY -> R.color.fork_widget_primary
                WidgetTint.MUTED -> R.color.fork_widget_on_surface_variant
                WidgetTint.ERROR -> R.color.fork_widget_error
            }

            assertWithMessage("$state has a copy").that(copy).isNotEqualTo(m.icon)
            assertWithMessage("$state outline").that(pathOf(copy)).isEqualTo(pathOf(m.icon))
            assertWithMessage("$state colour").that(fillOf(copy)).isEqualTo(context.getColor(role))
        }
    }

    // SPEC:ui-design:R04
    @Test
    @Config(sdk = [30], qualifiers = "night")
    fun below12_iconFollowsNightResources() {
        val m = model(snapshot(RunState.RUNNING))

        val icon = inflate(m, wide = true).findViewById<ImageView>(R.id.fork_widget_icon)

        assertThat(RunStateWidget.coloured(m)).isEqualTo(R.drawable.fork_widget_ic_running_primary)
        assertThat(icon.drawable).isNotNull()
        assertThat(fillOf(R.drawable.fork_widget_ic_running_primary)).isEqualTo(0xFF68CCFF.toInt())
    }

    // SPEC:ui-design:R04 — a tint left on the view by the layout would paint over the
    // role-coloured copy (seen on Android 11: Running's icon drawn in the muted colour).
    @Test
    @Config(sdk = [30])
    fun below12_iconHasNoTint() {
        for (wide in listOf(true, false)) {
            val icon = inflate(model(snapshot(RunState.RUNNING)), wide).findViewById<ImageView>(R.id.fork_widget_icon)

            assertWithMessage("wide=$wide").that(icon.imageTintList).isNull()
        }
    }

    // SPEC:ui-design:R26 — only the 2 x 1 layout cuts the reason; on 4 x 1 a long word or
    // reason ("In esecuzione comunque", "Hai scelto Metti in pausa" beside "Segui le regole")
    // wraps to a second line.
    @Test
    fun textLines_wideTwo_narrowOne() {
        val wide = inflate(pausedByRules(), wide = true)
        val narrow = inflate(pausedByRules(), wide = false)

        assertThat(wide.findViewById<TextView>(R.id.fork_widget_word).maxLines).isEqualTo(2)
        assertThat(wide.findViewById<TextView>(R.id.fork_widget_line).maxLines).isEqualTo(2)
        assertThat(narrow.findViewById<TextView>(R.id.fork_widget_line).maxLines).isEqualTo(1)
    }

    // SPEC:ui-design:R07 — the word is titleSmall (14 sp), the reason bodySmall (12 sp), on both
    // sizes; the launcher's theme must not decide them.
    @Test
    fun textSizes_followTypeScale() {
        val metrics = context.resources.displayMetrics
        val sp14 = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 14f, metrics)
        val sp12 = android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 12f, metrics)
        for (wide in listOf(true, false)) {
            val view = inflate(pausedByRules(), wide)

            assertWithMessage("word wide=$wide").that(view.findViewById<TextView>(R.id.fork_widget_word).textSize).isEqualTo(sp14)
            assertWithMessage("line wide=$wide").that(view.findViewById<TextView>(R.id.fork_widget_line).textSize).isEqualTo(sp12)
        }
        // labelLarge, 14 sp, without capitals.
        val button = inflate(pausedByRules(), wide = true).findViewById<TextView>(R.id.fork_widget_button)
        assertThat(button.textSize).isEqualTo(sp14)
        assertThat(button.text.toString()).isEqualTo("Run anyway")
        assertThat(button.isAllCaps).isFalse()
    }

    // SPEC:ui-design:R26
    @Test
    @Config(sdk = [30])
    fun below12_noSizeOptions_isWide() {
        val manager = AppWidgetManager.getInstance(context)
        shadowOf(manager).bindAppWidgetId(1, ComponentName(context, RunStateWidget::class.java))
        assertThat(manager.getAppWidgetOptions(1).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)).isEqualTo(0)

        RunStateWidget.draw(context, manager, intArrayOf(1))

        val view = shadowOf(manager).getViewFor(1)
        assertThat(view.findViewById<View>(R.id.fork_widget_button)).isNotNull()
        assertThat(view.findViewById<View>(R.id.fork_widget_button_icon)).isNull()
    }

    // SPEC:ui-design:R26
    @Test
    @Config(sdk = [30])
    fun below12_narrowSizeOptions_isNarrow() {
        val manager = AppWidgetManager.getInstance(context)
        shadowOf(manager).bindAppWidgetId(1, ComponentName(context, RunStateWidget::class.java))
        manager.updateAppWidgetOptions(1, Bundle().apply { putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 110) })

        RunStateWidget.draw(context, manager, intArrayOf(1))

        val view = shadowOf(manager).getViewFor(1)
        assertThat(view.findViewById<View>(R.id.fork_widget_button)).isNull()
    }

    // SPEC:ui-design:R26 — at 200% text a 300 dp widget gets the icon-only button, at 100% the label.
    @Test
    @Config(sdk = [30])
    fun below12_largeText_isNarrow() {
        val manager = AppWidgetManager.getInstance(context)
        shadowOf(manager).bindAppWidgetId(1, ComponentName(context, RunStateWidget::class.java))
        manager.updateAppWidgetOptions(1, Bundle().apply { putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300) })

        RunStateWidget.draw(context, manager, intArrayOf(1))
        assertThat(shadowOf(manager).getViewFor(1).findViewById<View>(R.id.fork_widget_button)).isNotNull()

        RuntimeEnvironment.setFontScale(2f)
        val large = ApplicationProvider.getApplicationContext<Context>()
        RunStateWidget.draw(large, manager, intArrayOf(1))
        val view = shadowOf(manager).getViewFor(1)
        assertThat(view.findViewById<View>(R.id.fork_widget_button)).isNull()
        assertThat(view.findViewById<View>(R.id.fork_widget_button_icon)).isNotNull()
    }
}

// Ported from Techmino (https://github.com/26F-Studio/Techmino), (c) 26F Studio, LGPL-3.0. See NOTICE.
package io.github.tetrapad.ui

import android.annotation.SuppressLint
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import io.github.tetrapad.BuildConfig
import io.github.tetrapad.vk.ControlsConfig
import io.github.tetrapad.vk.VkPresets
import io.github.tetrapad.vk.VkRenderer
import io.github.tetrapad.vk.VkSpace
import kotlin.math.roundToInt

/**
 * scenes/setting_touchSwitch.lua and the app's own options. Built for a short, wide screen: the preview stays put on the
 * left while the options scroll on the right.
 */
@SuppressLint("ViewConstructor")
internal class SettingsPage(
    private val look: SettingsLook, private val config: ControlsConfig, private val renderer: VkRenderer, private val host: Host,
) : LinearLayout(look.context) {
    interface Host {
        fun close()
        fun editLayout()
        /** The config changed. [settled] = the user let go of the control. */
        fun changed(settled: Boolean)
        /** Let the user feel or hear one key press at this strength; the other one is 0. */
        fun sample(vib: Int, sfx: Float)
    }

    val preview = SettingsPreview(look, config, renderer)
    var keyScheme = "guideline"
        set(value) {
            field = value
            scheme.text = "Each button presses the key set in TETR.IO's own config, now ${SCHEMES[value] ?: value}."
        }

    /** Each brings one control in line with the config. */
    private val syncs = mutableListOf<() -> Unit>()
    private val scheme = look.hint()
    private val scroll = ScrollView(look.context)
    private lateinit var buttons: View
    /** Spreading takes spare room beside Techmino's 16:9 box; without it these do nothing and stay away. */
    private lateinit var spread: List<View>

    init {
        setBackgroundColor(SettingsLook.PAGE)
        addView(overview(), LayoutParams(0, MATCH_PARENT, 42f))
        scroll.addView(options())
        addView(scroll, LayoutParams(0, MATCH_PARENT, 58f))
        keyScheme = keyScheme
        refresh()
    }

    fun refresh() {
        syncs.forEach { it() }
        preview.invalidate()
    }

    fun scrollToTop() = scroll.scrollTo(0, 0)
    fun scrollToButtons() = scroll.scrollTo(0, buttons.top)

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val width = MeasureSpec.getSize(widthSpec)
        val height = MeasureSpec.getSize(heightSpec)
        preview.aspect = width / height.coerceAtLeast(1).toFloat()
        preview.maxHeight = (height - paddingTop - paddingBottom - look.dp(180)).coerceAtLeast(look.dp(80))
        val hasRoom = preview.aspect > VkSpace.W / VkSpace.H * 1.02f
        for (view in spread) view.visibility = if (hasRoom) VISIBLE else GONE
        super.onMeasure(widthSpec, heightSpec)
    }

    private fun changed(settled: Boolean = true) {
        if (settled) refresh() else preview.invalidate()
        host.changed(settled)
    }

    private fun overview(): View {
        val back = look.button("Back", host::close)
        val title = look.label("Touch controls", 18f, SettingsLook.DIM).apply { gravity = Gravity.CENTER_VERTICAL }
        look.shrinkToFit(title, lines = 1)
        val header = LinearLayout(context).apply {
            layoutParams = LayoutParams(MATCH_PARENT, look.dp(SettingsLook.TOUCH))
            addView(back, LayoutParams(look.dp(76), MATCH_PARENT))
            addView(title, LayoutParams(0, MATCH_PARENT, 1f).apply { leftMargin = look.dp(12) })
        }
        preview.setOnClickListener { host.editLayout() }
        val edit = look.button("Edit layout", host::editLayout).apply { layoutParams = LayoutParams(MATCH_PARENT, look.dp(SettingsLook.TOUCH)) }
        return look.column(header, preview, edit, scheme, gap = 8).apply { pad(12, 8, 6, 8) }
    }

    private fun options(): View {
        val presets = choices(VkPresets.COUNT, { presetOf(config.org) }, { VkPresets.apply(it, config.org) }) { n, pick ->
            look.button("$n", pick).apply { contentDescription = "Preset $n" }
        }
        val shapes = choices(5, { config.skin }, { config.skin = it }) { n, pick ->
            val icon = SettingsKeyIcon(look, renderer, 1, 36, dims = false, ControlsConfig(skin = n, icon = false))
            ImageButton(context, null, 0).apply {
                setImageDrawable(icon)
                scaleType = ImageView.ScaleType.CENTER
                background = SettingsSlab(look)
                contentDescription = "Shape $n"
                setOnClickListener { pick() }
            }
        }
        spread = listOf(
            slider("Spread", 20, ::percent, { (config.spread * 20).roundToInt() }) { v, _ -> config.spread = v / 20f },
            look.hint("Moves both sides out toward the edges of the screen."),
        )
        val icons = ControlsConfig()
        syncs += { icons.skin = config.skin }
        buttons = section(
            "Buttons", moves(icons), missingMoves(), function(9, icons), function(10, icons),
            look.hint("Two extra buttons for anything else you want within reach. Off hides them."),
        )
        return look.column(
            section("Preset layout", presets, *spread.toTypedArray()),
            section(
                "Look", shapes,
                slider("Opacity", 20, ::percent, { (config.alpha * 20).roundToInt() }) { v, _ -> config.alpha = v / 20f },
                switch("Icons on buttons", get = { config.icon }) { config.icon = it },
            ),
            buttons,
            section("Feel", vibration(), pressSound(), look.hint("TETR.IO has its own sounds, so press sound starts out off.")),
            tracking(),
            section(
                "Menus",
                slider("Menu size", 12, { "${80 + it * 5}%" }, { (config.uiScale * 20).roundToInt() - 16 }) { v, _ -> config.uiScale = (v + 16) / 20f },
                look.hint("The size of TETR.IO's own menus on this screen."),
            ),
            section("Start over", resetButton(), look.hint("Resets everything on this page. Saved layouts 1 and 2 are kept.")),
            section("About", look.hint(ABOUT)),
            gap = 8,
        ).apply { pad(6, 8, 12, 8) }
    }

    private fun moves(icons: ControlsConfig): View {
        val switches = MOVE_NAMES.mapIndexed { i, name ->
            val key = config.org[i]
            switch(name, keyIcon(i + 1, 36, dims = true, icons), { key.ava }) { key.ava = it }
        }
        return look.column(*switches.chunked(2) { look.row(*it.toTypedArray()) }.toTypedArray())
    }

    /** Techmino's trySettingWarn, but it says what actually happens. */
    private fun missingMoves() = look.hint().also { note ->
        syncs += {
            val missing = config.missingMoves()
            note.setTextColor(if (missing.isEmpty()) SettingsLook.DIM else SettingsLook.WARN)
            note.text = if (missing.isEmpty()) "A move you turn off has no button in the game, so you can't do it by touch."
            else "No button in the game for: ${missing.joinToString()}. You can't do ${if (missing.size == 1) "this move" else "these moves"} by touch."
        }
    }

    private fun function(id: Int, icons: ControlsConfig): View {
        val name = "Function ${id - 8}"
        val stepper = SettingsStepper(look, name, ControlsCodec.FUNCTIONS, ::functionName) { action ->
            config.assign(id, action)
            changed()
        }
        syncs += { stepper.choice = config.actionFor(id) }
        return labelled(name, stepper, icon = keyIcon(id, 32, dims = false, icons))
    }

    /** Its view knows nothing of the shape chosen elsewhere on the page, so it has to be told to paint again. */
    private fun keyIcon(id: Int, sizeDp: Int, dims: Boolean, icons: ControlsConfig) =
        SettingsKeyIcon(look, renderer, id, sizeDp, dims, icons).also { syncs += it::invalidateSelf }

    private fun vibration(): View {
        val sampler = Sampler { if (it > 0) host.sample(it, 0f) }
        return slider("Vibration", 6, { if (it == 0) "Off" else "$it" }, { config.vib }) { v, settled ->
            config.vib = v
            sampler.slide(v, settled)
        }
    }

    private fun pressSound(): View {
        val sampler = Sampler { if (it > 0) host.sample(0, it / 20f) }
        return slider("Press sound", 20, { if (it == 0) "Off" else percent(it) }, { (config.sfx * 20).roundToInt() }) { v, settled ->
            config.sfx = v / 20f
            sampler.slide(v, settled)
        }
    }

    private fun tracking(): View {
        val tuning = config.tuning
        // The three shares of a touched key's new place add up to 1; the last one is whatever the two sliders leave.
        val follow = slider("Follow thumb", 20, ::percent, { (tuning.touchWeight * 20).roundToInt() }) { v, _ ->
            tuning.slideTouch(v / 20f)
            refresh()
        }
        val stay = slider("Stay in place", 20, ::percent, { 20 - (tuning.currentWeight * 20).roundToInt() }) { v, _ ->
            tuning.slideCurrent((20 - v) / 20f)
            refresh()
        }
        val rest = look.hint()
        syncs += {
            val share = percent(((tuning.currentWeight - tuning.touchWeight) * 20).roundToInt())
            rest.text = "The remaining $share pulls a button back to its own spot."
        }
        val dodge = switch("Auto-dodge: buttons make room", get = { tuning.dodge }) { tuning.dodge = it }
        for (view in listOf(follow, stay, rest, dodge)) syncs += { view.visibility = if (tuning.track) VISIBLE else GONE }
        return section(
            "Auto-track",
            switch("Buttons move to your thumbs", get = { tuning.track }) { tuning.track = it },
            follow, stay, rest, dodge,
        )
    }

    /** Asks in place: the first tap arms the button for a moment, the second one resets. */
    private fun resetButton(): Button {
        val slab = SettingsSlab(look)
        var armed = false
        lateinit var button: Button
        fun arm(on: Boolean) {
            armed = on
            button.text = if (on) "Tap again to reset everything" else "Reset to defaults"
            slab.tone = if (on) SettingsSlab.Tone.DANGER else SettingsSlab.Tone.CONTROL
        }
        val disarm = Runnable { arm(false) }
        button = look.button("") {
            button.removeCallbacks(disarm)
            if (armed) {
                config.reset()
                changed()
            } else {
                button.postDelayed(disarm, 3000)
            }
            arm(!armed)
        }
        button.background = slab
        button.layoutParams = LayoutParams(MATCH_PARENT, look.dp(SettingsLook.TOUCH))
        arm(false)
        return button
    }

    private fun section(title: String, vararg content: View) = look.column(look.label(title, 16f, SettingsLook.DIM), *content, gap = 8).apply {
        background = SettingsSlab(look, SettingsSlab.Tone.SECTION)
        pad(12, 12, 12, 12)
    }

    private fun labelled(name: String, control: View, value: View? = null, icon: Drawable? = null) = LinearLayout(context).apply {
        layoutParams = LayoutParams(MATCH_PARENT, look.dp(SettingsLook.TOUCH))
        gravity = Gravity.CENTER_VERTICAL
        val label = look.label(name).apply {
            gravity = Gravity.CENTER_VERTICAL
            compoundDrawablePadding = look.dp(8)
            setCompoundDrawables(icon, null, null, null)
        }
        addView(label, LayoutParams(look.dp(if (icon == null) 92 else 122), WRAP_CONTENT))
        addView(control, LayoutParams(0, MATCH_PARENT, 1f))
        value?.let { addView(it, LayoutParams(look.dp(44), WRAP_CONTENT)) }
    }

    private fun slider(name: String, steps: Int, show: (Int) -> String, get: () -> Int, set: (Int, Boolean) -> Unit): View {
        val value = look.label("", 15f, SettingsLook.BRIGHT).apply { gravity = Gravity.END }
        val seek = SettingsSeek(look, steps) { v, settled ->
            value.text = show(v)
            set(v, settled)
            changed(settled)
        }
        seek.contentDescription = name
        syncs += {
            seek.progress = get()
            value.text = show(get())
        }
        return labelled(name, seek, value)
    }

    private fun switch(name: String, icon: Drawable? = null, get: () -> Boolean, set: (Boolean) -> Unit): View {
        val switch = SettingsSwitch(look, name, icon) {
            set(it)
            changed()
        }
        switch.layoutParams = LayoutParams(MATCH_PARENT, look.dp(SettingsLook.TOUCH))
        syncs += { switch.isChecked = get() }
        return switch
    }

    /** A row of [count] cells of which one at most is selected; [cell] makes the n-th, given what to do on a tap. */
    private fun choices(count: Int, get: () -> Int, set: (Int) -> Unit, cell: (Int, () -> Unit) -> View): View {
        val cells = List(count) { i ->
            cell(i + 1) {
                set(i + 1)
                changed()
            }
        }
        syncs += { cells.forEachIndexed { i, view -> view.isSelected = get() == i + 1 } }
        return look.row(*cells.toTypedArray())
    }

    private fun View.pad(left: Int, top: Int, right: Int, bottom: Int) = setPadding(look.dp(left), look.dp(top), look.dp(right), look.dp(bottom))
    private fun percent(twentieths: Int) = "${twentieths * 5}%"

    /** Plays each new value while a slider moves, spaced so that they stay distinct, and always the one it stops at. */
    private class Sampler(private val play: (Int) -> Unit) {
        private var last = -1
        private var at = 0L

        fun slide(value: Int, settled: Boolean) {
            val now = SystemClock.uptimeMillis()
            if (value != last && (settled || now - at >= 90)) {
                play(value)
                last = value
                at = now
            }
            if (settled) last = -1
        }
    }

    private companion object {
        val SCHEMES = mapOf("guideline" to "the Guideline set", "wasd" to "the WASD set", "custom" to "your custom keys")
        val ABOUT = """
            TetraPad ${BuildConfig.VERSION_NAME}. Unofficial, not affiliated with TETR.IO.

            Touch controls ported from Techmino by 26F Studio, with its button icons by C29H25N3O5. LGPL-3.0.
            github.com/26F-Studio/Techmino
        """.trimIndent()
    }
}

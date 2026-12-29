package io.github.tetrapad.ui

import android.content.Context
import androidx.core.content.edit
import io.github.tetrapad.vk.ControlsConfig

/** Persists the controls to SharedPreferences "controls". */
class ControlsStore(context: Context) {
    private val prefs = context.getSharedPreferences("controls", Context.MODE_PRIVATE)

    fun load(): ControlsConfig = ControlsCodec.decode(read(CONFIG))
    fun save(config: ControlsConfig) = write(CONFIG, ControlsCodec.encode(config))

    /** Techmino's vkSave1 / vkSave2: layout only. */
    fun saveSlot(n: Int, config: ControlsConfig) = write(slot(n), ControlsCodec.encodeLayout(config.org))
    /** Returns false if the slot is empty. */
    fun loadSlot(n: Int, config: ControlsConfig): Boolean = ControlsCodec.decodeLayout(read(slot(n)), config.org)

    /** Not `getString`, which throws if the entry turns out to be of another type. */
    private fun read(key: String): String? = prefs.all[key] as? String
    private fun write(key: String, json: String) = prefs.edit { putString(key, json) }
    private fun slot(n: Int) = "layout$n"

    private companion object { const val CONFIG = "config" }
}

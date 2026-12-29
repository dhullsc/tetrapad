package io.github.tetrapad.web

/** Snapshot of what the TETR.IO page says it is doing, reported by assets/page.js. */
data class PageState(
    /** The user is actually playing (page has `ingame_phys`), as opposed to spectating or in a menu. */
    val playing: Boolean = false,
    /** The in-game chat box has focus, so keys must go to the text field. */
    val chat: Boolean = false,
    /** Zen's settings drawer is open. It lies where the right-hand buttons are, so it needs the touches. */
    val drawer: Boolean = false,
    val spectating: Boolean = false,
    val multi: Boolean = false,
    /** `#menus[data-menu-type]`: "home", "config", "zen"... or "none". */
    val menu: String = "none",
    /** Height in CSS pixels of the ad banner that page.css moved to the top edge, 0 without one. */
    val banner: Int = 0,
) {
    /** Touch controls exist only while this is true. */
    val wantsControls: Boolean get() = playing && !chat && !drawer
}

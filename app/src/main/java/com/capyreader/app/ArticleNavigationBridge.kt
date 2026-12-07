package com.capyreader.app

import android.view.KeyEvent

/**
 * Bridges hardware key events received by [MainActivity] (volume keys and
 * bluetooth-keyboard J/K presses) to whichever article surface is showing.
 *
 * Each surface (reader, article list) registers its navigation callbacks
 * under a unique owner token for the lifetime of its composition and removes
 * exactly its own entry on disposal, so overlapping compositions can't clear
 * each other's registrations. When nothing is registered, all callbacks are
 * null and the keys fall through to the system's default behavior.
 *
 * Volume keys only route to registrations with [Callbacks.handlesVolumeKeys]
 * set, so the article list can offer J/K navigation without hijacking the
 * system volume. J/K route to the latest registration regardless.
 *
 * Key events and composition both run on the main thread, so no additional
 * synchronization is needed.
 */
class ArticleNavigationBridge internal constructor() {
    private val registrations = linkedMapOf<Any, Callbacks>()

    fun register(owner: Any, callbacks: Callbacks) {
        registrations[owner] = callbacks
    }

    fun unregister(owner: Any) {
        registrations.remove(owner)
    }

    private val latestVolumeRegistration: Callbacks?
        get() = registrations.values.lastOrNull { it.handlesVolumeKeys }

    val onSelectPreviousArticle: (() -> Unit)?
        get() = findLatestCallback { it.onSelectPreviousArticle }

    val onSelectNextArticle: (() -> Unit)?
        get() = findLatestCallback { it.onSelectNextArticle }

    val onToggleRead: (() -> Unit)?
        get() = findLatestCallback { it.onToggleRead }

    val onToggleStar: (() -> Unit)?
        get() = findLatestCallback { it.onToggleStar }

    val onToggleFullContent: (() -> Unit)?
        get() = findLatestCallback { it.onToggleFullContent }

    val onOpenInBrowser: (() -> Unit)?
        get() = findLatestCallback { it.onOpenInBrowser }

    val onOpenArticle: (() -> Unit)?
        get() = findLatestCallback { it.onOpenArticle }

    val onBack: (() -> Unit)?
        get() = findLatestCallback { it.onBack }

    val onPageDown: (() -> Unit)?
        get() = findLatestCallback { it.onPageDown }

    val onPageUp: (() -> Unit)?
        get() = findLatestCallback { it.onPageUp }

    val onRefresh: (() -> Unit)?
        get() = findLatestCallback { it.onRefresh }

    val onFocusSearch: (() -> Unit)?
        get() = findLatestCallback { it.onFocusSearch }

    val onShowUnread: (() -> Unit)?
        get() = findLatestCallback { it.onShowUnread }

    val onShowAll: (() -> Unit)?
        get() = findLatestCallback { it.onShowAll }

    val onShowStarred: (() -> Unit)?
        get() = findLatestCallback { it.onShowStarred }

    val onShowHelp: (() -> Unit)?
        get() = findLatestCallback { it.onShowHelp }

    val onVolumeUp: (() -> Unit)?
        get() = latestVolumeRegistration?.onSelectPreviousArticle

    val onVolumeDown: (() -> Unit)?
        get() = latestVolumeRegistration?.onSelectNextArticle

    internal fun volumeKeyCallback(keyCode: Int): (() -> Unit)? {
        return when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_UP -> onVolumeUp
            KeyEvent.KEYCODE_VOLUME_DOWN -> onVolumeDown
            else -> null
        }
    }

    internal fun shiftShortcutCallback(keyCode: Int): (() -> Unit)? {
        return when (keyCode) {
            KeyEvent.KEYCODE_SPACE -> onPageUp
            KeyEvent.KEYCODE_1 -> onShowUnread
            KeyEvent.KEYCODE_2 -> onShowAll
            KeyEvent.KEYCODE_3 -> onShowStarred
            else -> null
        }
    }

    internal fun keyboardShortcutCallback(keyCode: Int, event: KeyEvent?): (() -> Unit)? {
        if (keyCode == KeyEvent.KEYCODE_H || event?.unicodeChar == '?'.code) {
            return onShowHelp
        }

        return when (keyCode) {
            KeyEvent.KEYCODE_J -> onSelectNextArticle
            KeyEvent.KEYCODE_K -> onSelectPreviousArticle
            KeyEvent.KEYCODE_M -> onToggleRead
            KeyEvent.KEYCODE_F -> onToggleStar
            KeyEvent.KEYCODE_W -> onToggleFullContent
            KeyEvent.KEYCODE_V -> onOpenInBrowser
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_O -> onOpenArticle
            KeyEvent.KEYCODE_ESCAPE -> onBack
            // Shift+Space runs on key-down. Ignore shifted key-up so it does not run page-down.
            KeyEvent.KEYCODE_SPACE -> onPageDown.takeUnless { event?.isShiftPressed == true }
            KeyEvent.KEYCODE_R -> onRefresh
            KeyEvent.KEYCODE_SLASH -> onFocusSearch
            else -> null
        }
    }

    /**
     * Returns true when a registered shortcut handles [event].
     *
     * Also returns true on key-up for registered Shift shortcuts so key-up
     * still clears pending Shift state if the user releases Shift first.
     */
    fun handlesKeyEvent(event: KeyEvent): Boolean {
        val keyCode = event.keyCode
        if (volumeKeyCallback(keyCode) != null) {
            return true
        }

        if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) {
            return false
        }

        if ((event.isShiftPressed || event.action == KeyEvent.ACTION_UP) && shiftShortcutCallback(keyCode) != null) {
            return true
        }

        return keyboardShortcutCallback(keyCode, event) != null
    }

    private fun findLatestCallback(selector: (Callbacks) -> (() -> Unit)?): (() -> Unit)? {
        for (callbacks in registrations.values.reversed()) {
            val callback = selector(callbacks)
            if (callback != null) {
                return callback
            }
        }
        return null
    }

    data class Callbacks(
        val onSelectPreviousArticle: (() -> Unit)? = null,
        val onSelectNextArticle: (() -> Unit)? = null,
        val onToggleRead: (() -> Unit)? = null,
        val onToggleStar: (() -> Unit)? = null,
        val onToggleFullContent: (() -> Unit)? = null,
        val onOpenInBrowser: (() -> Unit)? = null,
        val onOpenArticle: (() -> Unit)? = null,
        val onBack: (() -> Unit)? = null,
        val onPageDown: (() -> Unit)? = null,
        val onPageUp: (() -> Unit)? = null,
        val onRefresh: (() -> Unit)? = null,
        val onFocusSearch: (() -> Unit)? = null,
        val onShowUnread: (() -> Unit)? = null,
        val onShowAll: (() -> Unit)? = null,
        val onShowStarred: (() -> Unit)? = null,
        val onShowHelp: (() -> Unit)? = null,
        val handlesVolumeKeys: Boolean = true,
    )
}

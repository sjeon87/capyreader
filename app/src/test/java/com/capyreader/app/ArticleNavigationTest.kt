package com.capyreader.app

import android.content.Context
import android.view.KeyEvent
import android.webkit.WebView
import com.capyreader.app.preferences.AppPreferences
import com.capyreader.app.ui.articles.initialArticleIndex
import com.capyreader.app.ui.articles.neighborArticleIndex
import com.capyreader.app.ui.components.ArticleWebView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.stopKoin
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowWebView

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class)
class ArticleNavigationTest {
    private lateinit var context: Context
    private lateinit var appPreferences: AppPreferences

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        appPreferences = AppPreferences(context).also { it.clearAll() }
    }

    @After
    fun tearDown() {
        stopKoin()
    }

    @Test
    fun `bridge starts with no callbacks`() {
        val bridge = ArticleNavigationBridge()

        assertNull(bridge.onSelectPreviousArticle)
        assertNull(bridge.onSelectNextArticle)
    }

    @Test
    fun `bridge routes to latest registration and forgets on unregister`() {
        val bridge = ArticleNavigationBridge()
        val first = Any()
        val second = Any()
        var calls = mutableListOf<String>()
        bridge.register(
            first,
            ArticleNavigationBridge.Callbacks(
                onSelectPreviousArticle = { calls.add("first-prev") },
                onSelectNextArticle = { calls.add("first-next") },
            ),
        )
        bridge.register(
            second,
            ArticleNavigationBridge.Callbacks(
                onSelectPreviousArticle = { calls.add("second-prev") },
                onSelectNextArticle = { calls.add("second-next") },
            ),
        )

        bridge.onSelectNextArticle?.invoke()
        bridge.onSelectPreviousArticle?.invoke()
        assertEquals(listOf("second-next", "second-prev"), calls)

        bridge.unregister(second)
        bridge.onSelectNextArticle?.invoke()
        assertEquals(listOf("second-next", "second-prev", "first-next"), calls)

        bridge.unregister(first)
        assertNull(bridge.onSelectPreviousArticle)
        assertNull(bridge.onSelectNextArticle)
    }

    @Test
    fun `unregistering stale owner keeps latest registration`() {
        val bridge = ArticleNavigationBridge()
        val stale = Any()
        val current = Any()
        bridge.register(
            stale,
            ArticleNavigationBridge.Callbacks(
                onSelectPreviousArticle = {},
                onSelectNextArticle = {},
            ),
        )
        val next = { }
        val prev = { }
        bridge.register(
            current,
            ArticleNavigationBridge.Callbacks(
                onSelectPreviousArticle = prev,
                onSelectNextArticle = next,
            ),
        )

        bridge.unregister(stale)

        assertEquals(next, bridge.onSelectNextArticle)
        assertEquals(prev, bridge.onSelectPreviousArticle)
    }

    @Test
    fun `volume key navigation defaults to disabled`() {
        assertFalse(appPreferences.readerOptions.enableVolumeKeyNavigation.get())
    }

    @Test
    fun `volume routing skips registrations that opt out`() {
        val bridge = ArticleNavigationBridge()
        var volumeCalls = 0
        bridge.register(
            Any(),
            ArticleNavigationBridge.Callbacks(
                onSelectPreviousArticle = { volumeCalls++ },
                onSelectNextArticle = { volumeCalls++ },
                handlesVolumeKeys = false,
            ),
        )

        assertNull(bridge.onVolumeUp)
        assertNull(bridge.onVolumeDown)
    }

    @Test
    fun `volume routing prefers latest volume-capable registration`() {
        val bridge = ArticleNavigationBridge()
        var calls = mutableListOf<String>()
        bridge.register(
            Any(),
            ArticleNavigationBridge.Callbacks(
                onSelectPreviousArticle = { calls.add("reader-prev") },
                onSelectNextArticle = { calls.add("reader-next") },
            ),
        )
        bridge.register(
            Any(),
            ArticleNavigationBridge.Callbacks(
                onSelectPreviousArticle = { calls.add("list-prev") },
                onSelectNextArticle = { calls.add("list-next") },
                handlesVolumeKeys = false,
            ),
        )

        bridge.onVolumeUp?.invoke()
        bridge.onVolumeDown?.invoke()

        assertEquals(listOf("reader-prev", "reader-next"), calls)
    }

    @Test
    fun `keyboard navigation walks ids and skips placeholders`() {
        val ids = listOf("a", null, "b", "c")

        assertEquals(2, neighborArticleIndex(ids, 0, 1))
        assertEquals(0, neighborArticleIndex(ids, 2, -1))
        assertEquals(-1, neighborArticleIndex(ids, 3, 1))
        assertEquals(-1, neighborArticleIndex(ids, 0, -1))
    }

    @Test
    fun `keyboard navigation lands on first visible loaded article`() {
        val ids = listOf(null, "a", "b")

        assertEquals(1, initialArticleIndex(ids, 0))
        assertEquals(2, initialArticleIndex(ids, 2))
        assertEquals(-1, initialArticleIndex(listOf(null, null), 0))
        assertEquals(-1, initialArticleIndex(emptyList(), 0))
    }

    @Test
    fun `bridge routes shortcut actions to registrations`() {
        val bridge = ArticleNavigationBridge()
        var readToggled = false
        var starToggled = false
        var fullContentToggled = false
        var browserOpened = false
        var articleOpened = false
        var backCalled = false
        var pageDownCalled = false
        var pageUpCalled = false
        var refreshed = false
        var searchFocused = false
        var helpShown = false

        bridge.register(
            Any(),
            ArticleNavigationBridge.Callbacks(
                onToggleRead = { readToggled = true },
                onToggleStar = { starToggled = true },
                onToggleFullContent = { fullContentToggled = true },
                onOpenInBrowser = { browserOpened = true },
                onOpenArticle = { articleOpened = true },
                onBack = { backCalled = true },
                onPageDown = { pageDownCalled = true },
                onPageUp = { pageUpCalled = true },
                onRefresh = { refreshed = true },
                onFocusSearch = { searchFocused = true },
                onShowHelp = { helpShown = true },
            )
        )

        bridge.onToggleRead?.invoke()
        bridge.onToggleStar?.invoke()
        bridge.onToggleFullContent?.invoke()
        bridge.onOpenInBrowser?.invoke()
        bridge.onOpenArticle?.invoke()
        bridge.onBack?.invoke()
        bridge.onPageDown?.invoke()
        bridge.onPageUp?.invoke()
        bridge.onRefresh?.invoke()
        bridge.onFocusSearch?.invoke()
        bridge.onShowHelp?.invoke()

        assertEquals(true, readToggled)
        assertEquals(true, starToggled)
        assertEquals(true, fullContentToggled)
        assertEquals(true, browserOpened)
        assertEquals(true, articleOpened)
        assertEquals(true, backCalled)
        assertEquals(true, pageDownCalled)
        assertEquals(true, pageUpCalled)
        assertEquals(true, refreshed)
        assertEquals(true, searchFocused)
        assertEquals(true, helpShown)
    }

    @Test
    fun `bridge falls back to enclosing registration when latest does not handle callback`() {
        val bridge = ArticleNavigationBridge()
        val screenOwner = Any()
        val readerOwner = Any()
        var screenHelpCalled = false
        var readerReadCalled = false

        bridge.register(
            screenOwner,
            ArticleNavigationBridge.Callbacks(
                onShowHelp = { screenHelpCalled = true }
            )
        )

        bridge.register(
            readerOwner,
            ArticleNavigationBridge.Callbacks(
                onToggleRead = { readerReadCalled = true }
            )
        )

        bridge.onToggleRead?.invoke()
        bridge.onShowHelp?.invoke()

        assertEquals(true, readerReadCalled)
        assertEquals(true, screenHelpCalled)
    }

    @Test
    fun `handlesKeyEvent returns true for registered shortcuts on down and up`() {
        val bridge = ArticleNavigationBridge()
        bridge.register(
            Any(),
            ArticleNavigationBridge.Callbacks(
                onSelectNextArticle = {},
                onBack = {},
                onPageDown = {},
                onPageUp = {},
                onShowUnread = {},
                onShowHelp = {},
                onSelectPreviousArticle = {},
                handlesVolumeKeys = true,
            )
        )

        val keys = listOf(
            KeyEvent.KEYCODE_J to 0,
            KeyEvent.KEYCODE_SPACE to 0,
            KeyEvent.KEYCODE_ESCAPE to 0,
            KeyEvent.KEYCODE_H to 0,
            KeyEvent.KEYCODE_SPACE to KeyEvent.META_SHIFT_ON,
            KeyEvent.KEYCODE_1 to KeyEvent.META_SHIFT_ON,
            KeyEvent.KEYCODE_VOLUME_UP to 0,
            KeyEvent.KEYCODE_VOLUME_DOWN to 0,
        )

        for ((keyCode, metaState) in keys) {
            assertTrue(
                "Expected ACTION_DOWN for keyCode=$keyCode meta=$metaState",
                bridge.handlesKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_DOWN, keyCode, 0, metaState))
            )
            assertTrue(
                "Expected ACTION_UP for keyCode=$keyCode meta=$metaState",
                bridge.handlesKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_UP, keyCode, 0, metaState))
            )
        }

        val questionDown = KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SLASH, 0, KeyEvent.META_SHIFT_ON)
        val questionUp = KeyEvent(0, 0, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_SLASH, 0, KeyEvent.META_SHIFT_ON)
        assertEquals('?'.code, questionUp.unicodeChar)
        assertTrue(bridge.handlesKeyEvent(questionDown))
        assertTrue(bridge.handlesKeyEvent(questionUp))
    }

    @Test
    fun `handlesKeyEvent returns true on key-up for shift shortcuts after shift release`() {
        val bridge = ArticleNavigationBridge()
        bridge.register(
            Any(),
            ArticleNavigationBridge.Callbacks(
                onPageUp = {},
                onShowUnread = {},
            )
        )

        assertTrue(bridge.handlesKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_1)))
        assertTrue(bridge.handlesKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_SPACE)))
    }

    @Test
    fun `handlesKeyEvent returns false when ctrl alt or meta is pressed`() {
        val bridge = ArticleNavigationBridge()
        bridge.register(
            Any(),
            ArticleNavigationBridge.Callbacks(
                onSelectNextArticle = {},
                onShowUnread = {},
                onPageDown = {},
            )
        )

        val modifiers = listOf(
            KeyEvent.META_CTRL_ON,
            KeyEvent.META_ALT_ON,
            KeyEvent.META_META_ON,
        )

        for (modifier in modifiers) {
            assertFalse(bridge.handlesKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_C, 0, modifier)))
            assertFalse(bridge.handlesKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_C, 0, modifier)))
            assertFalse(bridge.handlesKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_J, 0, modifier)))
            assertFalse(bridge.handlesKeyEvent(KeyEvent(0, 0, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_J, 0, modifier)))
        }
    }

    @Test
    fun `handlesKeyEvent returns false for unregistered shortcuts`() {
        val bridge = ArticleNavigationBridge()
        bridge.register(
            Any(),
            ArticleNavigationBridge.Callbacks(
                onSelectNextArticle = {},
                onSelectPreviousArticle = {},
                handlesVolumeKeys = false,
            )
        )

        assertFalse(bridge.handlesKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER)))
        assertFalse(bridge.handlesKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER)))
        assertFalse(bridge.handlesKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_DOWN)))
        assertFalse(bridge.handlesKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP)))
        assertFalse(bridge.handlesKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN)))
    }

    @Test
    @Config(shadows = [KeyConsumingShadowWebView::class])
    fun `ArticleWebView yields registered shortcut events and delegates others`() {
        val bridge = ArticleNavigationBridge()
        bridge.register(
            Any(),
            ArticleNavigationBridge.Callbacks(
                onSelectNextArticle = {},
            )
        )
        val webView = ArticleWebView(context, bridge::handlesKeyEvent)
        val shadow = Shadow.extract<KeyConsumingShadowWebView>(webView)

        val jDown = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_J)
        assertFalse(webView.dispatchKeyEvent(jDown))
        assertTrue(shadow.dispatchedEvents.isEmpty())

        val ctrlC = KeyEvent(0, 0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_C, 0, KeyEvent.META_CTRL_ON)
        assertTrue(webView.dispatchKeyEvent(ctrlC))
        assertEquals(listOf(ctrlC), shadow.dispatchedEvents)
    }
}

@Implements(WebView::class)
class KeyConsumingShadowWebView : ShadowWebView() {
    val dispatchedEvents = mutableListOf<KeyEvent>()

    @Implementation
    fun dispatchKeyEvent(event: KeyEvent): Boolean {
        dispatchedEvents.add(event)
        return true
    }
}

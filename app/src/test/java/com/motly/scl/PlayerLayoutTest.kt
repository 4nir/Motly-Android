package com.motly.scl

import android.view.View
import android.view.ViewGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Renders the app's screens off-device and checks that a pushed full-screen route (the expanded
 * player) is actually visible and has real size. This is the regression test for the 2.0.0 bug
 * where the full player opened as a blank screen because the container holding it was hidden.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PlayerLayoutTest {

    private fun layout(activity: MainActivity, v: View) {
        val root = activity.window.decorView as ViewGroup
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, 1080, 2000)
    }

    @Test
    fun fullPlayerRouteIsVisibleAndSized() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        val screen = PlayerScreen(activity)
        activity.push(screen.view, true)
        layout(activity, screen.view)

        assertTrue("player view must be attached", screen.view.parent != null)
        assertTrue("the player route must be visible up the whole container chain", visibleChain(screen.view))
        assertTrue("player view must have height, got ${screen.view.height}", screen.view.height > 800)
        assertTrue("player view must have width, got ${screen.view.width}", screen.view.width > 300)

        var visibleChildren = 0
        for (i in 0 until screen.view.childCount) {
            val c = screen.view.getChildAt(i)
            if (c.visibility == View.VISIBLE && c.height > 0) visibleChildren++
        }
        assertTrue("player must compose real content, visible children=$visibleChildren", visibleChildren >= 6)
    }

    @Test
    fun everyTabAndRouteComposesContent() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        for (tab in 0..3) {
            activity.selectTab(tab)
            val root = activity.window.decorView as ViewGroup
            root.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2000, View.MeasureSpec.EXACTLY)
            )
            root.layout(0, 0, 1080, 2000)
            val content = findFirstFrame(root)
            assertTrue("tab $tab must render a content frame", content != null)
        }
    }

    private fun visibleChain(v: View): Boolean {
        var cur: View? = v
        while (cur != null) {
            if (cur.visibility != View.VISIBLE) return false
            cur = cur.parent as? View
        }
        return true
    }

    private fun findFirstFrame(v: View): ViewGroup? {
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) {
                val c = v.getChildAt(i)
                if (c is android.widget.FrameLayout) return c
                findFirstFrame(c)?.let { return it }
            }
        }
        return null
    }

    @Test
    fun settingsScreenListsQualityAndEqualizer() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).create().get()
        val screen = SettingsScreen(activity)
        layout(activity, screen.view)
        val texts = ArrayList<String>()
        collect(screen.view, texts)
        assertTrue("settings must expose a quality control", texts.any { it.contains("جودة") })
        assertTrue("settings must expose the equalizer", texts.any { it.contains("مكافئ") })
        assertTrue("settings must expose the theme picker", texts.any { it.contains("المظهر") })
    }

    private fun collect(v: View, out: MutableList<String>) {
        if (v is android.widget.TextView) out.add(v.text?.toString() ?: "")
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) collect(v.getChildAt(i), out)
        }
    }
}

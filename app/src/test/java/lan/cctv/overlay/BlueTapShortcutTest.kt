package lan.cctv.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BlueTapShortcutTest {
    @Test
    fun singleTapWaitsForTheNextTapAndTogglesOverlay() {
        val fixture = Fixture()
        fixture.tap(100)
        assertEquals(emptyList<BlueShortcutAction>(), fixture.actions)
        fixture.expirePending()
        assertEquals(listOf(BlueShortcutAction.TOGGLE), fixture.actions)
    }

    @Test
    fun secondPressPausesTheTimeoutUntilItsRelease() {
        val fixture = Fixture()
        fixture.tap(100)
        fixture.shortcut.down(350, 0, false)
        assertNull(fixture.pending)
        fixture.shortcut.up(350, 480, false)
        fixture.expirePending()
        assertEquals(listOf(BlueShortcutAction.FULLSCREEN), fixture.actions)
    }

    @Test
    fun threeTapsOpenSettingsImmediatelyWithoutEarlierActions() {
        val fixture = Fixture()
        fixture.tap(100)
        fixture.tap(300)
        fixture.tap(500)
        assertEquals(listOf(BlueShortcutAction.SETTINGS), fixture.actions)
        assertNull(fixture.pending)
    }

    @Test
    fun lateTapStartsAnotherSequence() {
        val fixture = Fixture()
        fixture.tap(100)
        fixture.tap(550)
        fixture.expirePending()
        assertEquals(listOf(BlueShortcutAction.TOGGLE, BlueShortcutAction.TOGGLE), fixture.actions)
    }

    @Test
    fun holdsCanceledTapsAndResetsDoNotTriggerAnything() {
        val fixture = Fixture()
        fixture.tap(100)
        fixture.shortcut.down(300, 0, false)
        assertTrue(fixture.shortcut.down(300, 1, false))
        fixture.shortcut.up(300, 1_000, false)
        fixture.shortcut.down(1_100, 0, false)
        fixture.shortcut.up(1_100, 1_150, true)
        fixture.tap(1_300)
        fixture.shortcut.reset()
        fixture.expirePending()
        assertTrue(fixture.actions.isEmpty())
    }

    @Test
    fun oneTapInSettingsStillReturnsToThePreviousScreen() {
        val fixture = Fixture()
        fixture.tap(100, inSettings = true)
        fixture.expirePending()
        assertEquals(listOf(BlueShortcutAction.EXIT_SETTINGS), fixture.actions)
    }

    private class Fixture {
        var pending: Runnable? = null
        val actions = mutableListOf<BlueShortcutAction>()
        val shortcut =
            BlueTapShortcut(
                postAtTime = { task, _ -> pending = task },
                removeCallbacks = { task -> if (pending === task) pending = null },
                onAction = actions::add,
            )

        fun tap(
            time: Long,
            inSettings: Boolean = false,
        ) {
            shortcut.down(time, 0, inSettings)
            shortcut.up(time, time + 50, false)
        }

        fun expirePending() {
            pending?.run()
        }
    }
}

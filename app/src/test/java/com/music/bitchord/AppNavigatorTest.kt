package com.music.bitchord

import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.ui.navigation.AppDestination
import com.music.bitchord.ui.navigation.AppNavigator
import com.music.bitchord.ui.navigation.AppRoute
import com.music.bitchord.ui.navigation.RouteEntry
import com.music.bitchord.ui.navigation.backDestinationAfterPop
import com.music.bitchord.ui.navigation.isForwardPageTransition
import com.music.bitchord.ui.navigation.isSettingsPage
import com.music.bitchord.ui.navigation.isSettingsPageTransition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * The app's one back stack, with a list standing in for the view model's
 * release pages.
 *
 * The cases are the ones the old per-page flags got wrong: a page opened from
 * a route has to come back to that route, and a route opened over a page has
 * to come back to that page, however deep the two are interleaved.
 */
class AppNavigatorTest {
    private val releases = mutableListOf<String>()
    private lateinit var navigator: AppNavigator

    @Before
    fun setUp() {
        navigator = AppNavigator(
            detailDepth = { releases.size },
            popDetail = {
                if (releases.isEmpty()) {
                    false
                } else {
                    releases.removeAt(releases.lastIndex)
                    navigator.onDetailStackShrunk(releases.size)
                    true
                }
            },
            clearDetails = {
                releases.clear()
                navigator.onDetailStackShrunk(0)
            },
        )
    }

    @Test
    fun backUnwindsAPlaylistOpenedFromSpotifyUnderSettings() {
        navigator.push(AppRoute.Settings)
        navigator.push(AppRoute.AccountScrobbling)
        navigator.push(AppRoute.Spotify)
        releases += "spotify:playlist"
        releases += "artist"
        assertNull(navigator.visibleEntry())

        assertTrue(navigator.pop())
        assertEquals(listOf("spotify:playlist"), releases)
        assertNull(navigator.visibleRoute())
        assertTrue(navigator.pop())
        assertEquals(AppRoute.Spotify, navigator.visibleRoute())
        assertTrue(navigator.pop())
        assertEquals(AppRoute.AccountScrobbling, navigator.visibleRoute())
        assertTrue(navigator.pop())
        assertEquals(AppRoute.Settings, navigator.visibleRoute())
        assertTrue(navigator.pop())
        assertNull(navigator.visibleRoute())
        assertFalse(navigator.pop())
    }

    @Test
    fun settingsOverAReleaseComesBackToIt() {
        releases += "album"
        navigator.push(AppRoute.Settings)
        assertEquals(AppRoute.Settings, navigator.visibleRoute())
        // Already on screen: a second tap on the account button stays put.
        navigator.push(AppRoute.Settings)
        assertEquals(1, navigator.entries.size)

        assertTrue(navigator.pop())
        assertNull(navigator.visibleRoute())
        assertEquals(listOf("album"), releases)
        assertTrue(navigator.pop())
        assertTrue(releases.isEmpty())
    }

    @Test
    fun aReleaseRemovedUnderARouteDoesNotHideTheNextOne() {
        releases += "playlist"
        navigator.push(AppRoute.History)
        // Deleted from under the route, not popped.
        releases.clear()
        navigator.onDetailStackShrunk(0)

        releases += "album"
        assertNull(navigator.visibleRoute())
        assertTrue(navigator.pop())
        assertEquals(AppRoute.History, navigator.visibleRoute())
    }

    @Test
    fun pushAllStartsFromWhicheverRouteIsShowing() {
        navigator.push(AppRoute.Settings)
        navigator.pushAll(AppRoute.Settings, AppRoute.ListenTogether)
        assertEquals(listOf(AppRoute.Settings, AppRoute.ListenTogether), navigator.entries.map { it.route })
        navigator.pushAll(AppRoute.Settings, AppRoute.ListenTogether)
        assertEquals(2, navigator.entries.size)
    }

    @Test
    fun clearAndResetLeaveNothingBehind() {
        navigator.push(AppRoute.Spotify)
        releases += "spotify:playlist"
        navigator.clear()
        assertTrue(navigator.entries.isEmpty())
        assertTrue(releases.isEmpty())
        assertFalse(navigator.pop())

        releases += "album"
        navigator.reset(AppRoute.Settings, AppRoute.ListenTogether)
        assertTrue(releases.isEmpty())
        assertEquals(AppRoute.ListenTogether, navigator.visibleRoute())
    }

    @Test
    fun settingsPagesSlideForwardOnPushAndReverseOnPop() {
        navigator.push(AppRoute.Settings)
        val settings = AppDestination.Route(navigator.visibleEntry()!!)
        navigator.push(AppRoute.AccountScrobbling)
        val account = AppDestination.Route(navigator.visibleEntry()!!)

        assertTrue(settings.isSettingsPage(settingsOnStack = true))
        assertTrue(account.isSettingsPage(settingsOnStack = true))
        assertTrue(isForwardPageTransition(AppDestination.Tab(0), settings, emptyList()))
        assertTrue(isForwardPageTransition(settings, account, emptyList()))
        assertFalse(isForwardPageTransition(account, settings, emptyList()))
        assertFalse(isForwardPageTransition(settings, AppDestination.Tab(0), emptyList()))

        val spotify = AppDestination.Route(navigator.entries.last().copy(route = AppRoute.Spotify))
        assertFalse(spotify.isSettingsPage(settingsOnStack = false))
        assertTrue(spotify.isSettingsPage(settingsOnStack = true))
        assertTrue(AppDestination.Release("album").isSettingsPage(settingsOnStack = true))
        assertFalse(AppDestination.Release("album").isSettingsPage(settingsOnStack = false))
    }

    @Test
    fun forwardDirectionCoversReleaseTransitions() {
        val settingsRoot = RouteEntry(1, AppRoute.Settings, detailDepth = 0)
        val settingsOverAlbum = RouteEntry(2, AppRoute.Settings, detailDepth = 1)
        val settingsRoute = AppDestination.Route(settingsRoot)
        val settingsOverAlbumRoute = AppDestination.Route(settingsOverAlbum)
        val album = AppDestination.Release("album")
        val artist = AppDestination.Release("artist")

        assertTrue(isForwardPageTransition(AppDestination.Tab(0), album, emptyList()))
        assertFalse(isForwardPageTransition(album, AppDestination.Tab(0), listOf("album")))
        assertTrue(isForwardPageTransition(album, settingsOverAlbumRoute, listOf("album")))
        assertFalse(isForwardPageTransition(album, settingsRoute, listOf("album")))
        assertTrue(isForwardPageTransition(settingsRoute, album, listOf("album")))
        assertFalse(isForwardPageTransition(settingsOverAlbumRoute, album, listOf("album")))
        assertTrue(isForwardPageTransition(artist, album, listOf("artist", "album")))
        assertFalse(isForwardPageTransition(album, artist, listOf("artist", "album")))
    }

    @Test
    fun showAllIsARouteLikeAnyOther() {
        navigator.push(AppRoute.LibraryShowAll(HomeShelf("Playlists", emptyList())))
        assertTrue(navigator.visibleRoute() is AppRoute.LibraryShowAll)
        releases += "playlist"
        assertTrue(navigator.pop())
        assertTrue(navigator.visibleRoute() is AppRoute.LibraryShowAll)
    }

    @Test
    fun settingsSlideOnlyWhenEitherPageIsSettings() {
        val tab = AppDestination.Tab(0)
        navigator.push(AppRoute.Settings)
        val settings = AppDestination.Route(navigator.visibleEntry()!!)
        navigator.push(AppRoute.AccountScrobbling)
        val account = AppDestination.Route(navigator.visibleEntry()!!)
        val spotify = AppDestination.Route(navigator.visibleEntry()!!.copy(route = AppRoute.Spotify))
        val release = AppDestination.Release("album")

        assertTrue(isSettingsPageTransition(tab, settings, settingsOnStack = false))
        assertTrue(isSettingsPageTransition(settings, account, settingsOnStack = true))
        assertTrue(isSettingsPageTransition(account, settings, settingsOnStack = true))
        assertTrue(isSettingsPageTransition(settings, tab, settingsOnStack = true))
        assertTrue(isSettingsPageTransition(release, settings, settingsOnStack = true))
        assertTrue(isSettingsPageTransition(settings, release, settingsOnStack = true))
        assertTrue(isSettingsPageTransition(release, AppDestination.Release("playlist"), settingsOnStack = true))
        assertFalse(isSettingsPageTransition(release, AppDestination.Release("playlist"), settingsOnStack = false))
        assertFalse(isSettingsPageTransition(tab, spotify, settingsOnStack = false))
    }

    @Test
    fun backDestinationFollowsDetailAndRouteStacks() {
        val settingsRoot = RouteEntry(1, AppRoute.Settings, detailDepth = 0)
        val settingsOverAlbum = RouteEntry(2, AppRoute.Settings, detailDepth = 1)
        assertEquals(
            AppDestination.Route(settingsRoot),
            backDestinationAfterPop(listOf(settingsRoot), listOf("album"), selectedTab = 0),
        )
        assertEquals(
            AppDestination.Release("album"),
            backDestinationAfterPop(listOf(settingsOverAlbum), listOf("album"), selectedTab = 0),
        )
        assertEquals(
            AppDestination.Release("artist"),
            backDestinationAfterPop(listOf(settingsRoot), listOf("artist", "album"), selectedTab = 0),
        )
        assertEquals(
            AppDestination.Release("artist"),
            backDestinationAfterPop(
                listOf(RouteEntry(3, AppRoute.ArtistShelf("artist", HomeShelf("x", emptyList())), detailDepth = 1)),
                listOf("artist", "album"),
                selectedTab = 0,
            ),
        )
        assertEquals(
            AppDestination.Tab(2),
            backDestinationAfterPop(emptyList(), listOf("album"), selectedTab = 2),
        )
        assertEquals(
            AppDestination.Tab(1),
            backDestinationAfterPop(listOf(settingsRoot), emptyList(), selectedTab = 1),
        )
    }

    @Test
    fun peekEntryAfterPopFindsPreviousVisibleRoute() {
        navigator.push(AppRoute.Settings)
        val settings = navigator.visibleEntry()!!
        navigator.push(AppRoute.SettingsSection(com.music.bitchord.ui.screens.SettingsCategory.APPEARANCE))
        assertEquals(settings, navigator.peekEntryAfterPop())
        assertTrue(navigator.pop())
        assertNull(navigator.peekEntryAfterPop())
    }

    @Test
    fun peekEntryAfterPopReturnsNullWhenRouteIsHiddenByDetail() {
        navigator.push(AppRoute.History)
        releases += "album"
        navigator.push(AppRoute.Settings)
        assertNull(navigator.peekEntryAfterPop())
    }
}

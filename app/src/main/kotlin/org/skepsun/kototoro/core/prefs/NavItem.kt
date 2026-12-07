package org.skepsun.kototoro.core.prefs

import androidx.annotation.DrawableRes
import androidx.annotation.IdRes
import androidx.annotation.Keep
import androidx.annotation.StringRes
import org.skepsun.kototoro.R

/** Mirrors the shared [MainNavigationRules.MAX_ITEMS]; the rail and the bottom bar must agree on the cap. */
const val MAX_MAIN_NAV_ITEM_COUNT = MainNavigationRules.MAX_ITEMS

/**
 * Stable entry points shared by the manga, book and video sections.
 */
val defaultMainNavItems = listOf(
    NavItem.HOME,
    NavItem.SEARCH,
    NavItem.FAVORITES,
    NavItem.LOCAL,
)

/**
 * The three-destination set 2.0.1 forced onto everyone who still had the
 * legacy five-destination default ("HOME,HISTORY,FAVORITES,EXPLORE,FEED"). It
 * is re-expanded to [defaultMainNavItems].
 */
internal val migratedLegacyThreeNavItems = listOf(
    NavItem.HOME,
    NavItem.FAVORITES,
    NavItem.EXPLORE,
)

internal fun Iterable<NavItem>.limitMainNavigationItems(): List<NavItem> = MainNavigationRules.limit(this)

internal fun List<NavItem>.withLocalContent(hasContent: Boolean): List<NavItem> =
    if (!hasContent && this == defaultMainNavItems) this - NavItem.LOCAL else this

@Keep
enum class NavItem(
    @IdRes val id: Int,
    @StringRes val title: Int,
    @DrawableRes val icon: Int,
) {

    HOME(R.id.nav_home, R.string.home, R.drawable.ic_home_selector),
    SEARCH(R.id.nav_search, R.string.search, R.drawable.ic_search),
    HISTORY(R.id.nav_history, R.string.history, R.drawable.ic_history_selector),
    FAVORITES(R.id.nav_favorites, R.string.media_library, R.drawable.ic_favourites_selector),
    LOCAL(R.id.nav_local, R.string.on_device, R.drawable.ic_storage_selector),
    EXPLORE(R.id.nav_explore, R.string.explore, R.drawable.ic_explore_selector),
    DISCOVER(R.id.nav_discover, R.string.discover, R.drawable.ic_discover_selector),
    SUGGESTIONS(R.id.nav_suggestions, R.string.suggestions, R.drawable.ic_suggestion_selector),
    FEED(R.id.nav_feed, R.string.feed, R.drawable.ic_feed_selector),
    UPDATED(R.id.nav_updated, R.string.updated, R.drawable.ic_updated_selector),
    BOOKMARKS(R.id.nav_bookmarks, R.string.notes, R.drawable.ic_bookmark_selector),
    ;

    fun isAvailable(settings: AppSettings): Boolean = when (this) {
        SUGGESTIONS -> settings.isSuggestionsEnabled
        UPDATED, FEED -> settings.isTrackerEnabled
        else -> true
    }
}

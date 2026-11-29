package dev.sweetlogostudio.app.ui.nav

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import dev.sweetlogostudio.app.data.model.MainTab

sealed interface Route {
    data object LogoLibrary : Route
    data object AnimLibrary : Route
    data class LogoPreview(val id: String) : Route
    data class AnimPreview(val id: String) : Route
    data class Compare(val id: String) : Route
    data object Studio : Route
    data object BackupRestore : Route
    data object Credits : Route
}

data class NavState(
    val tab: MainTab = MainTab.Home,
    val stack: List<Route> = emptyList()
) {
    val top: Route? get() = stack.lastOrNull()
    val canPop: Boolean get() = stack.isNotEmpty()
}

fun NavState.selectTab(tab: MainTab): NavState = NavState(tab = tab, stack = emptyList())

fun NavState.push(route: Route): NavState =
    if (route == top) this else copy(stack = stack + route)

fun NavState.pop(): NavState =
    if (stack.isEmpty()) this else copy(stack = stack.dropLast(1))

fun plusTargetFor(tab: MainTab): Route? = when (tab) {
    MainTab.Logo -> Route.LogoLibrary
    MainTab.Animation -> Route.AnimLibrary
    else -> null
}

private fun Route.encode(): String = when (this) {
    Route.LogoLibrary -> "LogoLibrary:"
    Route.AnimLibrary -> "AnimLibrary:"
    is Route.LogoPreview -> "LogoPreview:$id"
    is Route.AnimPreview -> "AnimPreview:$id"
    is Route.Compare -> "Compare:$id"
    Route.Studio -> "Studio:"
    Route.BackupRestore -> "BackupRestore:"
    Route.Credits -> "Credits:"
}

private fun decodeRoute(s: String): Route? {
    val kind = s.substringBefore(':')
    val id = s.substringAfter(':', "")
    return when (kind) {
        "LogoLibrary" -> Route.LogoLibrary
        "AnimLibrary" -> Route.AnimLibrary
        "LogoPreview" -> Route.LogoPreview(id)
        "AnimPreview" -> Route.AnimPreview(id)
        "Compare" -> Route.Compare(id)
        "Studio" -> Route.Studio
        "BackupRestore" -> Route.BackupRestore
        "Credits" -> Route.Credits
        else -> null
    }
}

/** Saves tab name followed by each route encoded as "kind:id". */
val NavStateSaver: Saver<NavState, Any> = listSaver<NavState, String>(
    save = { state -> listOf(state.tab.name) + state.stack.map { it.encode() } },
    restore = { list ->
        val tab = MainTab.entries.firstOrNull { it.name == list.firstOrNull() } ?: MainTab.Home
        NavState(tab, list.drop(1).mapNotNull(::decodeRoute))
    }
) as Saver<NavState, Any>

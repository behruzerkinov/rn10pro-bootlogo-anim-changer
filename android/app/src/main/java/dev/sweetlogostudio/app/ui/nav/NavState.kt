package dev.sweetlogostudio.app.ui.nav

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import dev.sweetlogostudio.app.data.model.MainTab

sealed interface Route {
    data class Compare(val id: String) : Route
    data object Studio : Route
    data object BackupRestore : Route
    data object Credits : Route
    data object Debug : Route
    data class Edit(val id: String) : Route
}

/**
 * An editing page owns every drag on it: no swipe-back, and it fades in over a still page instead
 * of sliding. It handles system back itself.
 */
val Route.isModalEditor: Boolean get() = this is Route.Edit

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

private fun Route.encode(): String = when (this) {
    is Route.Compare -> "Compare:$id"
    Route.Studio -> "Studio:"
    Route.BackupRestore -> "BackupRestore:"
    Route.Credits -> "Credits:"
    Route.Debug -> "Debug:"
    is Route.Edit -> "Edit:$id"
}

private fun decodeRoute(s: String): Route? {
    val kind = s.substringBefore(':')
    val id = s.substringAfter(':', "")
    return when (kind) {
        "Compare" -> Route.Compare(id)
        "Studio" -> Route.Studio
        "BackupRestore" -> Route.BackupRestore
        "Credits" -> Route.Credits
        "Debug" -> Route.Debug
        "Edit" -> Route.Edit(id)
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

package com.galaxybuds.client.ui.navigation

import androidx.compose.runtime.Stable
import androidx.navigation3.runtime.NavKey

/**
 * Handles navigation events (forward and back) by updating the navigation state.
 */
@Stable
class Navigator(val state: NavigationState) {
    fun navigate(route: NavKey) {
        if (route in state.backStacks.keys) {
            // This is a top level route, just switch to it
            state.topLevelRoute = route
        } else {
            state.backStacks[state.topLevelRoute]?.add(route)
        }
    }

    /**
     * Pops the current back stack, or returns to the start route when already at
     * the base of the stack. A no-op when there is nothing to pop.
     */
    fun goBack() {
        val currentStack = state.backStacks[state.topLevelRoute] ?: return
        if (currentStack.isEmpty()) return

        // If we're at the base of the current route, go back to the start route stack.
        if (currentStack.last() == state.topLevelRoute) {
            if (state.topLevelRoute == state.startRoute) return
            state.topLevelRoute = state.startRoute
        } else {
            currentStack.removeLastOrNull()
        }
    }
}
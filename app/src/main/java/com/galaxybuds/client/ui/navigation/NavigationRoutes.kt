package com.galaxybuds.client.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable
sealed interface NavRoute : NavKey {
    @Serializable data object Setup : NavRoute
    @Serializable data object Main : NavRoute
    @Serializable data object MainSettings : NavRoute
    @Serializable data object SoundQuality : NavRoute
    @Serializable data object Equalizer : NavRoute
    @Serializable data object Touch : NavRoute
    @Serializable data object Advanced : NavRoute
    @Serializable data object Labs : NavRoute
    @Serializable data object Notifications : NavRoute
    @Serializable data object FindMyBuds : NavRoute
    @Serializable data object FitTest : NavRoute
    @Serializable data object Connections : NavRoute
    @Serializable data object Accessibility : NavRoute
    @Serializable data object NoiseControlsOneEarbud : NavRoute
    @Serializable data object AmbientCustom : NavRoute
    @Serializable data object TouchDetail : NavRoute
    @Serializable data class CustomAction(val isLeft: Boolean) : NavRoute
    @Serializable data object About : NavRoute
    @Serializable data object AboutApp : NavRoute
    @Serializable data object Logs : NavRoute
    @Serializable data object LegalInfo : NavRoute
    @Serializable data object BatteryInfo : NavRoute
    @Serializable data object Search : NavRoute
    @Serializable data object TipsAndManual : NavRoute
    @Serializable data class ManualChapter(val index: Int) : NavRoute
}

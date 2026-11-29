package com.galaxybuds.client.ui

/**
 * Which piece of hardware a piece of UI refers to.
 *
 * This exists so presentation code never has to branch on a localized display
 * string. Matching `stringResource(R.string.left)` against artwork selection
 * breaks in every locale except the ones the string happens to be translated
 * into, so the side is carried as a type instead.
 */
enum class EarSide {
    LEFT,
    RIGHT,
    CASE,
}
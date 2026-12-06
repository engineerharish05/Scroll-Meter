package com.rishinnovations.scrollmeter.ui

/** [tab] is the bottom bar label, for the four main screens. */
enum class Screen(val tab: String? = null) {
    WELCOME, GUIDE, DISCLOSURE, FIRST_LIMITS,
    HOME("Home"), ANALYTICS("Analytics"), LIMITS("Limits"), REWARDS("Rewards"),
    SETTINGS, PRIVACY, BLOCKED,
}

interface Nav {
    fun go(to: Screen)
    fun back()
}

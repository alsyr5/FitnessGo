package com.example.fitnessgo.ui.common

/** "1 exercise" / "2 exercises" without repeating plural rules at every call site. */
fun countLabel(count: Int, singular: String, plural: String = "${singular}s"): String =
    "$count ${if (count == 1) singular else plural}"

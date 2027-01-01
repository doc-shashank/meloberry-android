package com.meloberry.android.domain.model

enum class ReaderScale(val label: String, val factor: Float) {
    Compact("90%", 0.90f),
    Standard("100%", 1.00f),
    Large("115%", 1.15f),
    ExtraLarge("130%", 1.30f)
}

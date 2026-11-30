package com.example.focitipp.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

private val LocalAppDark = compositionLocalOf { true }

@Composable
fun appBackground(isDark: Boolean): Color =
    if (isDark) BgDark else BgLight

@Composable
fun appCard(isDark: Boolean): Color =
    if (isDark) CardDark else CardLight

@Composable
fun appHeader(isDark: Boolean): Color =
    if (isDark) LeagueHeaderBg else HeaderLight

@Composable
fun appText(isDark: Boolean): Color =
    if (isDark) TextPrimary else TextLight

@Composable
fun appMuted(isDark: Boolean): Color =
    if (isDark) TextMuted else MutedLight

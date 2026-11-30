package com.example.focitipp.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import com.example.focitipp.ui.theme.AccentGreen
import com.example.focitipp.ui.theme.LocalAppDark
import com.example.focitipp.ui.theme.appCard
import com.example.focitipp.ui.theme.appText

@Composable
fun AnimatedFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String
) {
    val isDark = LocalAppDark.current
    val backgroundColor by animateColorAsState(
        targetValue = if (selected) AccentGreen else appCard(isDark),
        animationSpec = tween(durationMillis = 300)
    )

    FilterChip(
        selected = selected,
        onClick = onClick,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = backgroundColor,
            labelColor = if (selected) Color.White else appText(isDark)
        ),
        label = { Text(label) }
    )
}

package com.example.focitipp.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.focitipp.*
import com.example.focitipp.ui.theme.AccentCyan
import com.example.focitipp.ui.theme.LocalAppDark
import com.example.focitipp.ui.theme.appCard
import com.example.focitipp.ui.theme.appText
import com.example.focitipp.ui.theme.appMuted

@Composable
fun TipHelperMatchCard(
    match: SoccerMatch,
    league: LeagueGroup,
    api: StatPalApi,
    apiKey: String,
    isSelected: String?,
    onSelect: (String, Double) -> Unit,
    onOpenStats: () -> Unit
) {
    val isDark = LocalAppDark.current
    val accent = if (isDark) AccentCyan else Color(0xFF1976D2)
    val headerBg = if (isDark) Color(0xFF1E3A5F) else Color(0xFF1565C0)

    var homeOdd by remember { mutableStateOf<Double?>(null) }
    var drawOdd by remember { mutableStateOf<Double?>(null) }
    var awayOdd by remember { mutableStateOf<Double?>(null) }
    var allMarkets by remember { mutableStateOf<List<OddsMarket>>(emptyList()) }
    var expanded by remember { mutableStateOf(false) }

    LaunchedEffect(match.mainId, league.id, apiKey) {
        if (apiKey.isBlank() || league.id.isBlank()) return@LaunchedEffect
        try {
            val resp = api.getPrematchOdds(league.id, apiKey)
            val oddsMatch = resp.prematchOdds?.league?.match
                ?.find { it.mainId == match.mainId }
            allMarkets = oddsMatch?.odds ?: emptyList()

            val market = allMarkets.find { 
                it.name.contains("1X2", ignoreCase = true) || 
                it.name.contains("Match Winner", ignoreCase = true) ||
                it.name.contains("Full Time", ignoreCase = true)
            }
            val bookmaker = market?.bookmaker?.firstOrNull()
            bookmaker?.odd?.forEach { item ->
                val v = item.value.toDoubleOrNull()
                when (item.name.trim().uppercase()) {
                    "1", "HOME", "H" -> homeOdd = v
                    "X", "DRAW", "D" -> drawOdd = v
                    "2", "AWAY", "A" -> awayOdd = v
                }
            }
        } catch (_: Exception) {}
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clickable { onOpenStats() },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = appCard(isDark)),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f))
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBg)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        "${match.home.name} - ${match.away.name}",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        CountryLeagueLocalization.leagueHungarian(league.name, league.country),
                        color = Color.White.copy(alpha = 0.8f),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Text(
                    formatMatchTime(match.date, match.time),
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium
                )
            }

            Column(Modifier.padding(12.dp)) {
                Text(
                    "A mérkőzés győztese",
                    color = appMuted(isDark),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    "Labdarúgás",
                    fontWeight = FontWeight.Bold,
                    color = appText(isDark)
                )
                Text(
                    CountryLeagueLocalization.leagueHungarian(league.name, league.country),
                    color = appMuted(isDark),
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(Modifier.height(8.dp))

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf(
                        "H" to ("1" to homeOdd),
                        "D" to ("X" to drawOdd),
                        "V" to ("2" to awayOdd)
                    ).forEach { (label, pair) ->
                        val (pick, odd) = pair
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(label, color = appMuted(isDark), style = MaterialTheme.typography.labelSmall)
                            Checkbox(
                                checked = isSelected == pick,
                                onCheckedChange = {
                                    if (odd != null) onSelect(pick, odd)
                                },
                                colors = CheckboxDefaults.colors(checkedColor = accent)
                            )
                            Text(
                                odd?.let { "%.2f".format(it) } ?: "-",
                                color = appText(isDark),
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                // További piacok
                if (allMarkets.size > 1) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(
                        onClick = { expanded = !expanded },
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text(
                            if (expanded) "További piacok elrejtése" else "További piacok (${allMarkets.size - 1})",
                            color = accent
                        )
                    }

                    AnimatedVisibility(visible = expanded) {
                        Column(Modifier.padding(top = 8.dp)) {
                            allMarkets.filter { market ->
                                !market.name.contains("1X2", ignoreCase = true) &&
                                !market.name.contains("Match Winner", ignoreCase = true) &&
                                !market.name.contains("Full Time", ignoreCase = true)
                            }.forEach { market ->
                                Text(
                                    market.name,
                                    fontWeight = FontWeight.Bold,
                                    color = appText(isDark),
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                                market.bookmaker?.firstOrNull()?.odd?.forEach { item ->
                                    val oddVal = item.value.toDoubleOrNull()
                                    if (oddVal != null) {
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 2.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(item.name, color = appText(isDark))
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text("%.2f".format(oddVal), color = accent, fontWeight = FontWeight.Bold)
                                                Spacer(Modifier.width(8.dp))
                                                Checkbox(
                                                    checked = false,
                                                    onCheckedChange = {
                                                        onSelect("${market.name}: ${item.name}", oddVal)
                                                    },
                                                    colors = CheckboxDefaults.colors(checkedColor = accent)
                                                )
                                            }
                                        }
                                    }
                                }
                                Divider(Modifier.padding(vertical = 4.dp), color = appMuted(isDark).copy(alpha = 0.2f))
                            }
                        }
                    }
                }
            }
        }
    }
}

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

// Egyszerű magyarítás a leggyakoribb piacokra
private fun translateMarket(name: String): String {
    val n = name.lowercase()
    return when {
        n.contains("1x2") || n.contains("match winner") || n.contains("full time") -> "Mérkőzés győztese (1X2)"
        n.contains("over/under") && n.contains("2.5") -> "Gólok Over/Under 2.5"
        n.contains("both teams to score") || n.contains("btts") -> "Mindkét csapat gólt szerez"
        n.contains("double chance") -> "Dupla esély"
        n.contains("handicap") -> "Hendikep"
        n.contains("first half") || n.contains("1st half") -> "Első félidő"
        n.contains("second half") || n.contains("2nd half") -> "Második félidő"
        n.contains("corners") -> "Szögletek"
        n.contains("cards") -> "Lapok"
        n.contains("anytime goal scorer") || n.contains("goal scorer") -> "Gólszerző"
        n.contains("exact goals") -> "Pontos gólszám"
        n.contains("odd/even") -> "Páratlan/Páros"
        else -> name // ha nincs fordítás, marad az eredeti
    }
}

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
    var expandedMarkets by remember { mutableStateOf(setOf<String>()) }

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
                // Fő 1X2 mindig látható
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

                // További piacok piaconként nyithatók
                Spacer(Modifier.height(12.dp))
                allMarkets.filter { market ->
                    !market.name.contains("1X2", ignoreCase = true) &&
                    !market.name.contains("Match Winner", ignoreCase = true) &&
                    !market.name.contains("Full Time", ignoreCase = true)
                }.forEach { market ->
                    val marketKey = market.name
                    val isOpen = expandedMarkets.contains(marketKey)
                    val displayName = translateMarket(market.name)

                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                expandedMarkets = if (isOpen) expandedMarkets - marketKey
                                else expandedMarkets + marketKey
                            }
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            displayName,
                            fontWeight = FontWeight.Bold,
                            color = appText(isDark)
                        )
                        Text(
                            if (isOpen) "▲" else "▼",
                            color = accent
                        )
                    }

                    AnimatedVisibility(visible = isOpen) {
                        Column(Modifier.padding(start = 8.dp, bottom = 8.dp)) {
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
                                        Text(item.name, color = appText(isDark), modifier = Modifier.weight(1f))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text("%.2f".format(oddVal), color = accent, fontWeight = FontWeight.Bold)
                                            Spacer(Modifier.width(8.dp))
                                            Checkbox(
                                                checked = false,
                                                onCheckedChange = {
                                                    onSelect("${displayName}: ${item.name}", oddVal)
                                                },
                                                colors = CheckboxDefaults.colors(checkedColor = accent)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Divider(color = appMuted(isDark).copy(alpha = 0.2f))
                }
            }
        }
    }
}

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
        n.contains("anytime goal scorer") || n.contains("goal scorer") || n.contains("first goal scorer") -> "Gólszerző"
        n.contains("exact goals") || n.contains("correct score") -> "Pontos gólszám / Eredmény"
        n.contains("odd/even") -> "Páratlan/Páros"
        n.contains("home win both halves") || n.contains("away win both halves") || n.contains("win both halves") -> "Mindkét félidőt megnyeri"
        n.contains("to win either half") -> "Legalább az egyik félidőt megnyeri"
        n.contains("home team score a goal") || n.contains("away team score a goal") -> "Csapat gólt szerez"
        n.contains("result/total goals") -> "Eredmény + Gólok száma"
        n.contains("highest scoring half") -> "Legtöbb gólos félidő"
        n.contains("team to score first") -> "Első gólt szerző csapat"
        n.contains("team to score last") -> "Utolsó gólt szerző csapat"
        n.contains("clean sheet") -> "Kapott gól nélkül"
        n.contains("win to nil") -> "Győzelem kapott gól nélkül"
        n.contains("scoring draw") -> "Gólos döntetlen"
        n.contains("winning margin") -> "Győzelmi különbség"
        n.contains("goal line") -> "Gólvonal"
        n.contains("to score in both halves") -> "Mindkét félidőben gólt szerez"
        n.contains("home/away") -> "Hazai / Vendég"
        n.contains("total - home") || n.contains("total - away") -> "Összes gól (csapat)"
        else -> name
    }
}

private fun categorizeMarket(name: String): String {
    val n = name.lowercase()
    return when {
        n.contains("1x2") || n.contains("match winner") || n.contains("double chance") || n.contains("home/away") -> "Népszerű"
        n.contains("over/under") || n.contains("both teams") || n.contains("btts") || n.contains("exact goals") || n.contains("correct score") || n.contains("total") || n.contains("goal") -> "Gólok"
        n.contains("handicap") -> "Hendikep"
        n.contains("first half") || n.contains("1st half") || n.contains("second half") || n.contains("2nd half") || n.contains("half") -> "Félidő"
        n.contains("corners") || n.contains("cards") -> "Szögletek és Lapok"
        n.contains("goal scorer") || n.contains("scorer") -> "Gólszerzők"
        else -> "Egyéb"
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
    var expandedCategories by remember { mutableStateOf(setOf("Népszerű")) }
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

    val otherMarkets = allMarkets.filter { market ->
        !market.name.contains("1X2", ignoreCase = true) &&
        !market.name.contains("Match Winner", ignoreCase = true) &&
        !market.name.contains("Full Time", ignoreCase = true)
    }

    val grouped = otherMarkets.groupBy { categorizeMarket(it.name) }
    val categoryOrder = listOf("Népszerű", "Gólok", "Hendikep", "Félidő", "Szögletek és Lapok", "Gólszerzők", "Egyéb")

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

                Spacer(Modifier.height(16.dp))

                // Kategóriák szerint rendezett piacok
                categoryOrder.forEach { cat ->
                    val marketsInCat = grouped[cat] ?: return@forEach
                    if (marketsInCat.isEmpty()) return@forEach

                    val catOpen = expandedCategories.contains(cat)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                expandedCategories = if (catOpen) expandedCategories - cat
                                else expandedCategories + cat
                            }
                            .background(if (catOpen) accent.copy(alpha = 0.1f) else Color.Transparent)
                            .padding(vertical = 8.dp, horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "$cat (${marketsInCat.size})",
                            fontWeight = FontWeight.Bold,
                            color = accent
                        )
                        Text(if (catOpen) "▲" else "▼", color = accent)
                    }

                    AnimatedVisibility(visible = catOpen) {
                        Column(Modifier.padding(start = 8.dp)) {
                            marketsInCat.forEach { market ->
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
                                        .padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(displayName, fontWeight = FontWeight.Medium, color = appText(isDark))
                                    Text(if (isOpen) "▲" else "▼", color = appMuted(isDark))
                                }

                                AnimatedVisibility(visible = isOpen) {
                                    Column(Modifier.padding(start = 12.dp, bottom = 4.dp)) {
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
                            }
                        }
                    }
                    Divider(color = appMuted(isDark).copy(alpha = 0.15f))
                }
            }
        }
    }
}

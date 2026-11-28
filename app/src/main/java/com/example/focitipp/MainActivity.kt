package com.example.focitipp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

// Eredmények.com ihletésű színes paletta
private val BgDark = Color(0xFF0D151C)
private val CardDark = Color(0xFF16222D)
private val LeagueHeaderBg = Color(0xFF1E3040)
private val AccentGreen = Color(0xFF00E676)
private val AccentGold = Color(0xFFFFC107)
private val AccentCyan = Color(0xFF29B6F6)
private val TextPrimary = Color(0xFFF4F7FA)
private val TextMuted = Color(0xFF90A4AE)

data class UserBet(
    val matchName: String,
    val pick: String,
    val odd: Double,
    val stake: Int
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val api = StatPalService.create()

        setContent {
            val colorScheme = darkColorScheme(
                primary = AccentGreen,
                secondary = AccentGold,
                tertiary = AccentCyan,
                background = BgDark,
                surface = CardDark,
                onPrimary = Color(0xFF062112),
                onBackground = TextPrimary,
                onSurface = TextPrimary
            )

            MaterialTheme(colorScheme = colorScheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = BgDark
                ) {
                    SoccertipsApp(api)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoccertipsApp(api: StatPalApi) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var apiKey by remember { mutableStateOf(ApiKeyStorage.getApiKey(context)) }
    var showKeyEditor by remember { mutableStateOf(apiKey.isBlank()) }

    var leagues by remember { mutableStateOf(emptyList<LeagueGroup>()) }
    var oddsMap by remember { mutableStateOf(emptyMap<String, List<OddItem>>()) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var onlyLive by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var balance by remember { mutableIntStateOf(10000) }
    var myBets by remember { mutableStateOf(emptyList<UserBet>()) }

    fun loadMatches(keyToUse: String) {
        if (keyToUse.isBlank()) {
            showKeyEditor = true
            return
        }
        scope.launch {
            try {
                isLoading = true
                errorMessage = null
                val response = api.getLiveMatches(keyToUse)
                val fetchedLeagues = response.liveMatches?.league ?: emptyList()
                leagues = fetchedLeagues

                val map = mutableMapOf<String, List<OddItem>>()
                fetchedLeagues.take(3).forEach { lg ->
                    if (lg.id.isNotBlank()) {
                        try {
                            val oddsResp = api.getPrematchOdds(lg.id, keyToUse)
                            oddsResp.prematchOdds?.league?.match?.forEach { m ->
                                val market1x2 = m.odds?.find { it.name.equals("1x2", ignoreCase = true) }
                                val firstBookieOdds = market1x2?.bookmaker?.firstOrNull()?.odd
                                if (!firstBookieOdds.isNullOrEmpty() && m.mainId.isNotBlank()) {
                                    map[m.mainId] = firstBookieOdds
                                }
                            }
                        } catch (_: Exception) {
                            // Ha egy ligához nincs szorzó, ne álljon le a többi
                        }
                    }
                }
                oddsMap = map
            } catch (e: Exception) {
                errorMessage = "Nem sikerült betölteni a meccseket: ${e.localizedMessage ?: "Ismeretlen hiba"}"
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(apiKey) {
        if (apiKey.isNotBlank()) {
            loadMatches(apiKey)
        }
    }

    Scaffold(
        containerColor = BgDark,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = LeagueHeaderBg,
                    titleContentColor = TextPrimary
                ),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "SOCCERTIPS",
                            fontWeight = FontWeight.ExtraBold,
                            color = AccentGreen
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Surface(
                            color = AccentCyan.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "$balance pt",
                                color = AccentCyan,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                },
                actions = {
                    TextButton(onClick = { showKeyEditor = !showKeyEditor }) {
                        Text(
                            text = if (showKeyEditor) "Bezár" else "API Kulcs",
                            color = AccentGold,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = LeagueHeaderBg) {
                NavigationBarItem(
                    selected = selectedTab == 0 && !showKeyEditor,
                    onClick = {
                        showKeyEditor = false
                        selectedTab = 0
                    },
                    label = { Text("Eredmények") },
                    icon = {}
                )
                NavigationBarItem(
                    selected = selectedTab == 1 && !showKeyEditor,
                    onClick = {
                        showKeyEditor = false
                        selectedTab = 1
                    },
                    label = { Text("Szelvény (${myBets.size})") },
                    icon = {}
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            if (showKeyEditor) {
                ApiKeySettingsScreen(
                    api = api,
                    currentKey = apiKey,
                    onSaveKey = { newKey ->
                        val trimmed = newKey.trim()
                        ApiKeyStorage.saveApiKey(context, trimmed)
                        apiKey = trimmed
                        showKeyEditor = false
                        loadMatches(apiKey)
                    }
                )
            } else {
                when {
                    isLoading -> CircularProgressIndicator(
                        color = AccentGreen,
                        modifier = Modifier.align(Alignment.Center)
                    )
                    errorMessage != null -> Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = errorMessage!!,
                            color = Color(0xFFFF5252),
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = { loadMatches(apiKey) },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentGreen)
                        ) {
                            Text("Újrapróbálás", color = Color(0xFF062112), fontWeight = FontWeight.Bold)
                        }
                    }
                    selectedTab == 0 -> FlashscoreStyleMatchesScreen(
                        leagues = leagues,
                        oddsMap = oddsMap,
                        onlyLive = onlyLive,
                        onToggleLive = { onlyLive = it },
                        onRefresh = { loadMatches(apiKey) },
                        onPlaceBet = { matchName, pick, odd ->
                            val stake = 500
                            if (balance >= stake) {
                                balance -= stake
                                myBets = myBets + UserBet(matchName, pick, odd, stake)
                            }
                        }
                    )
                    else -> BetsHistoryScreen(myBets)
                }
            }
        }
    }
}

@Composable
fun ApiKeySettingsScreen(
    api: StatPalApi,
    currentKey: String,
    onSaveKey: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var inputKey by remember(currentKey) { mutableStateOf(currentKey) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var isChecking by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "StatPal API Kulcs beállítása",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = AccentGreen
        )
        Text(
            text = "Írd be a saját StatPal API kulcsodat. A telefonodon kerül mentésre, így nem kell a GitHub repóba tenni.",
            color = TextMuted,
            style = MaterialTheme.typography.bodyMedium
        )

        OutlinedTextField(
            value = inputKey,
            onValueChange = { inputKey = it },
            label = { Text("access_key") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = {
                    scope.launch {
                        if (inputKey.isBlank()) {
                            statusText = "Előbb írj be egy API kulcsot!"
                            return@launch
                        }
                        try {
                            isChecking = true
                            val countResp = api.getRequestCount(inputKey.trim())
                            statusText = "Kulcs érvényes! Mai kérések: ${countResp.requestCount ?: 0} (${countResp.currentDate ?: ""})"
                        } catch (e: Exception) {
                            statusText = "Ellenőrzési hiba: ${e.localizedMessage}"
                        } finally {
                            isChecking = false
                        }
                    }
                },
                modifier = Modifier.weight(1f),
                border = BorderStroke(1.dp, AccentCyan)
            ) {
                Text(if (isChecking) "Teszt..." else "Kulcs teszt", color = AccentCyan)
            }

            Button(
                onClick = { onSaveKey(inputKey) },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = AccentGreen)
            ) {
                Text("Mentés", color = Color(0xFF062112), fontWeight = FontWeight.Bold)
            }
        }

        statusText?.let {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardDark),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = it,
                    color = AccentGold,
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@Composable
fun FlashscoreStyleMatchesScreen(
    leagues: List<LeagueGroup>,
    oddsMap: Map<String, List<OddItem>>,
    onlyLive: Boolean,
    onToggleLive: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onPlaceBet: (String, String, Double) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CardDark)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !onlyLive,
                    onClick = { onToggleLive(false) },
                    label = { Text("MIND") }
                )
                FilterChip(
                    selected = onlyLive,
                    onClick = { onToggleLive(true) },
                    label = { Text("● ÉLŐ", color = AccentGreen, fontWeight = FontWeight.Bold) }
                )
            }
            TextButton(onClick = onRefresh) {
                Text("Frissít", color = AccentCyan, fontWeight = FontWeight.Bold)
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            leagues.forEachIndexed { leagueIdx, league ->
                val matches = (league.match ?: emptyList()).filter { match ->
                    if (!onlyLive) true
                    else match.status != "FT" && match.status != "NS" && match.status != "PST" && match.status != "CANC"
                }

                if (matches.isNotEmpty()) {
                    item(key = "league_${leagueIdx}_${league.id}") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(LeagueHeaderBg)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${league.country.uppercase()} • ${league.name}",
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }

                    itemsIndexed(
                        items = matches,
                        key = { idx, match -> "match_${leagueIdx}_${idx}_${match.mainId}" }
                    ) { _, match ->
                        FlashscoreMatchRow(
                            match = match,
                            odds = oddsMap[match.mainId],
                            onPlaceBet = onPlaceBet
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FlashscoreMatchRow(
    match: SoccerMatch,
    odds: List<OddItem>?,
    onPlaceBet: (String, String, Double) -> Unit
) {
    val isFinished = match.status == "FT"
    val isNotStarted = match.status == "NS" || match.status.isBlank()
    val isLive = !isFinished && !isNotStarted

    val statusColor = when {
        isLive -> AccentGreen
        isFinished -> TextMuted
        else -> AccentCyan
    }

    val homeOdd = odds?.find { it.name.equals("Home", ignoreCase = true) }?.value?.toDoubleOrNull() ?: 1.95
    val drawOdd = odds?.find { it.name.equals("Draw", ignoreCase = true) }?.value?.toDoubleOrNull() ?: 3.30
    val awayOdd = odds?.find { it.name.equals("Away", ignoreCase = true) }?.value?.toDoubleOrNull() ?: 3.60
    val title = "${match.home.name} - ${match.away.name}"

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        border = BorderStroke(
            width = if (isLive) 1.dp else 0.5.dp,
            color = if (isLive) AccentGreen.copy(alpha = 0.6f) else Color(0xFF263848)
        ),
        shape = RoundedCornerShape(8.dp)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.width(56.dp),
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        text = if (isNotStarted) match.time else match.status,
                        color = statusColor,
                        fontWeight = FontWeight.ExtraBold,
                        style = MaterialTheme.typography.labelLarge
                    )
                    if (!isNotStarted) {
                        Text(
                            text = match.time,
                            color = TextMuted,
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = match.home.name,
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (isNotStarted) "-" else match.home.goals,
                            color = if (isLive) AccentGreen else AccentGold,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = match.away.name,
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (isNotStarted) "-" else match.away.goals,
                            color = if (isLive) AccentGreen else AccentGold,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TipChipButton("1", homeOdd, Modifier.weight(1f)) {
                    onPlaceBet(title, "1 (Hazai)", homeOdd)
                }
                TipChipButton("X", drawOdd, Modifier.weight(1f)) {
                    onPlaceBet(title, "X (Döntetlen)", drawOdd)
                }
                TipChipButton("2", awayOdd, Modifier.weight(1f)) {
                    onPlaceBet(title, "2 (Vendég)", awayOdd)
                }
            }
        }
    }
}

@Composable
fun TipChipButton(
    label: String,
    odd: Double,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = LeagueHeaderBg,
        border = BorderStroke(1.dp, AccentGold.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = AccentCyan,
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelLarge
            )
            Text(
                text = String.format("%.2f", odd),
                color = AccentGold,
                fontWeight = FontWeight.ExtraBold,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.End
            )
        }
    }
}

@Composable
fun BetsHistoryScreen(bets: List<UserBet>) {
    if (bets.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Még nincs megtett tipp a szelvényeden.", color = TextMuted)
        }
    } else {
        LazyColumn(
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(bets, key = { idx, _ -> "bet_$idx" }) { _, bet ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardDark),
                    border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(bet.matchName, fontWeight = FontWeight.Bold, color = TextPrimary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("Tipp: ${bet.pick}  •  Szorzó: ${String.format("%.2f", bet.odd)}", color = AccentGold)
                        Text(
                            text = "Tét: ${bet.stake} pt  →  Várható: ${(bet.stake * bet.odd).toInt()} pt",
                            color = AccentGreen,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

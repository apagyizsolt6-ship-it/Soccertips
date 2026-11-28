package com.example.focitipp

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.URL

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

data class SelectedMatchContext(
    val leagueId: String,
    val leagueName: String,
    val match: SoccerMatch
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

    var dayOffset by remember { mutableIntStateOf(0) }
    var leagues by remember { mutableStateOf(emptyList<LeagueGroup>()) }
    var oddsMap by remember { mutableStateOf(emptyMap<String, List<OddItem>>()) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var onlyLive by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var balance by remember { mutableIntStateOf(10000) }
    var myBets by remember { mutableStateOf(emptyList<UserBet>()) }
    var selectedMatchForStats by remember { mutableStateOf<SelectedMatchContext?>(null) }

    fun loadMatches(keyToUse: String, offsetValue: Int) {
        if (keyToUse.isBlank()) {
            showKeyEditor = true
            return
        }
        scope.launch {
            try {
                isLoading = true
                errorMessage = null
                selectedMatchForStats = null

                val fetchedLeagues: List<LeagueGroup> = if (offsetValue == 0) {
                    api.getLiveMatches(keyToUse).liveMatches?.league ?: emptyList()
                } else {
                    api.getDailyMatches(offsetValue, keyToUse).data?.league ?: emptyList()
                }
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

    LaunchedEffect(apiKey, dayOffset) {
        if (apiKey.isNotBlank()) {
            loadMatches(apiKey, dayOffset)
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
                        selectedMatchForStats = null
                        selectedTab = 0
                    },
                    label = { Text("Eredmények") },
                    icon = {}
                )
                NavigationBarItem(
                    selected = selectedTab == 1 && !showKeyEditor,
                    onClick = {
                        showKeyEditor = false
                        selectedMatchForStats = null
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
                        loadMatches(apiKey, dayOffset)
                    }
                )
            } else if (selectedMatchForStats != null) {
                MatchStatsDetailScreen(
                    api = api,
                    apiKey = apiKey,
                    selected = selectedMatchForStats!!,
                    onBack = { selectedMatchForStats = null }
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
                            onClick = { loadMatches(apiKey, dayOffset) },
                            colors = ButtonDefaults.buttonColors(containerColor = AccentGreen)
                        ) {
                            Text("Újrapróbálás", color = Color(0xFF062112), fontWeight = FontWeight.Bold)
                        }
                    }
                    selectedTab == 0 -> FlashscoreStyleMatchesScreen(
                        apiKey = apiKey,
                        dayOffset = dayOffset,
                        onSelectOffset = { dayOffset = it },
                        leagues = leagues,
                        oddsMap = oddsMap,
                        onlyLive = onlyLive,
                        onToggleLive = { onlyLive = it },
                        onRefresh = { loadMatches(apiKey, dayOffset) },
                        onOpenStats = { league, match ->
                            selectedMatchForStats = SelectedMatchContext(
                                leagueId = league.id,
                                leagueName = league.name,
                                match = match
                            )
                        },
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
fun TeamCrestImage(
    teamId: String,
    apiKey: String,
    modifier: Modifier = Modifier
) {
    var bitmap by remember(teamId, apiKey) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(teamId, apiKey) {
        if (teamId.isBlank() || apiKey.isBlank()) {
            bitmap = null
            return@LaunchedEffect
        }
        bitmap = withContext(Dispatchers.IO) {
            try {
                val urlStr = StatPalService.buildTeamImageUrl(teamId, apiKey)
                URL(urlStr).openStream().use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap!!.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(LeagueHeaderBg)
                .padding(2.dp)
        )
    } else {
        Box(
            modifier = modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(LeagueHeaderBg),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "⚽",
                style = MaterialTheme.typography.labelSmall,
                color = AccentCyan
            )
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
    apiKey: String,
    dayOffset: Int,
    onSelectOffset: (Int) -> Unit,
    leagues: List<LeagueGroup>,
    oddsMap: Map<String, List<OddItem>>,
    onlyLive: Boolean,
    onToggleLive: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onOpenStats: (LeagueGroup, SoccerMatch) -> Unit,
    onPlaceBet: (String, String, Double) -> Unit
) {
    val offsetOptions = listOf(-2, -1, 0, 1, 2, 3)

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(LeagueHeaderBg.copy(alpha = 0.75f))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            offsetOptions.forEach { off ->
                val label = when (off) {
                    0 -> "Ma (0)"
                    -1 -> "Tegnap (-1)"
                    1 -> "Holnap (+1)"
                    else -> if (off > 0) "+$off nap" else "$off nap"
                }
                FilterChip(
                    selected = dayOffset == off,
                    onClick = { onSelectOffset(off) },
                    label = {
                        Text(
                            text = label,
                            fontWeight = if (dayOffset == off) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(CardDark)
                .padding(horizontal = 12.dp, vertical = 6.dp),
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
                            apiKey = apiKey,
                            odds = oddsMap[match.mainId],
                            onOpenStats = { onOpenStats(league, match) },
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
    apiKey: String,
    odds: List<OddItem>?,
    onOpenStats: () -> Unit,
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
            .padding(horizontal = 8.dp)
            .clickable { onOpenStats() },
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
                    modifier = Modifier.width(58.dp),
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
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            TeamCrestImage(teamId = match.home.id, apiKey = apiKey)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = match.home.name,
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = if (isNotStarted) "-" else match.home.goals,
                            color = if (isLive) AccentGreen else AccentGold,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            TeamCrestImage(teamId = match.away.id, apiKey = apiKey)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = match.away.name,
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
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
fun MatchStatsDetailScreen(
    api: StatPalApi,
    apiKey: String,
    selected: SelectedMatchContext,
    onBack: () -> Unit
) {
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var detail by remember { mutableStateOf<MatchStatsDetail?>(null) }

    LaunchedEffect(selected) {
        try {
            isLoading = true
            errorMsg = null
            val dateParam = selected.match.date.takeIf { it.isNotBlank() }
            val resp = api.getLeagueMatchStats(
                leagueId = selected.leagueId,
                date = dateParam,
                key = apiKey
            )
            val list = resp.matchStats?.tournament?.matches ?: emptyList()
            detail = list.find { it.mainId == selected.match.mainId }
                ?: list.find {
                    it.home.name.equals(selected.match.home.name, ignoreCase = true) &&
                        it.away.name.equals(selected.match.away.name, ignoreCase = true)
                }
        } catch (e: Exception) {
            errorMsg = "Statisztika betöltési hiba: ${e.localizedMessage ?: "Ismeretlen hiba"}"
        } finally {
            isLoading = false
        }
    }

    val matchEvents = selected.match.events?.event ?: emptyList()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onBack) {
                    Text("← Vissza", color = AccentCyan, fontWeight = FontWeight.Bold)
                }
                Text(
                    text = selected.leagueName,
                    color = TextMuted,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = CardDark),
                border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                            TeamCrestImage(teamId = selected.match.home.id, apiKey = apiKey)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(selected.match.home.name, color = TextPrimary, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        }
                        Text(
                            text = "${selected.match.home.goals} - ${selected.match.away.goals}",
                            color = AccentGold,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                            TeamCrestImage(teamId = selected.match.away.id, apiKey = apiKey)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(selected.match.away.name, color = TextPrimary, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Státusz: ${selected.match.status.ifBlank { "-" }}  •  ${selected.match.date} ${selected.match.time}",
                        color = AccentGreen,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }

        if (matchEvents.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = CardDark),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Meccsesemények (gólok, lapok, gólpasszok)", color = AccentGold, fontWeight = FontWeight.Bold)
                        matchEvents.forEach { ev ->
                            val teamLabel = if (ev.team.equals("home", ignoreCase = true)) "Hazai" else "Vendég"
                            val minText = ev.minute + (ev.extraMin?.takeIf { it.isNotBlank() }?.let { "+$it" } ?: "")
                            val iconAndColor = when {
                                ev.type.contains("goal", ignoreCase = true) -> "⚽" to AccentGreen
                                ev.type.contains("yellow", ignoreCase = true) -> "🟨" to AccentGold
                                ev.type.contains("red", ignoreCase = true) -> "🟥" to Color(0xFFFF5252)
                                else -> "•" to TextMuted
                            }
                            val assistText = ev.assistPlayer?.takeIf { it.isNotBlank() }?.let { " (gólpassz: $it)" } ?: ""
                            val scoreText = ev.result?.takeIf { it.isNotBlank() }?.let { " $it" } ?: ""
                            Text(
                                text = "${iconAndColor.first} $minText' [$teamLabel] ${ev.player ?: ""}$assistText$scoreText",
                                color = iconAndColor.second
                            )
                        }
                    }
                }
            }
        }

        when {
            isLoading -> item {
                Box(modifier = Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AccentGreen)
                }
            }
            errorMsg != null -> item {
                Text(errorMsg!!, color = Color(0xFFFF5252))
            }
            detail == null -> item {
                if (matchEvents.isEmpty()) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CardDark),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Ehhez a meccshez még nem érhető el részletes statisztika vagy esemény adat.",
                            color = TextMuted,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            }
            else -> {
                val homeStats = detail!!.teamStats?.home
                val awayStats = detail!!.teamStats?.away

                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CardDark),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Csapatstatisztikák", color = AccentGreen, fontWeight = FontWeight.Bold)
                            StatComparisonRow("xG", homeStats?.expectedGoals?.total ?: "-", awayStats?.expectedGoals?.total ?: "-")
                            StatComparisonRow("Összes lövés", homeStats?.shots?.total ?: "-", awayStats?.shots?.total ?: "-")
                            StatComparisonRow("Kapura lövés", homeStats?.shots?.ongoal ?: "-", awayStats?.shots?.ongoal ?: "-")
                            StatComparisonRow("Szögletek", homeStats?.corners?.total ?: "-", awayStats?.corners?.total ?: "-")
                            StatComparisonRow("Sárga lapok", homeStats?.yellowcards?.total ?: "-", awayStats?.yellowcards?.total ?: "-")
                            StatComparisonRow("Piros lapok", homeStats?.redcards?.total ?: "-", awayStats?.redcards?.total ?: "-")
                            StatComparisonRow("Szabálytalanságok", homeStats?.fouls?.total ?: "-", awayStats?.fouls?.total ?: "-")
                        }
                    }
                }

                val homeGoals = detail!!.eventSummary?.home?.goals ?: emptyList()
                val awayGoals = detail!!.eventSummary?.away?.goals ?: emptyList()
                val homeYellows = detail!!.eventSummary?.home?.yellowcards?.event ?: emptyList()
                val awayYellows = detail!!.eventSummary?.away?.yellowcards?.event ?: emptyList()

                if (homeGoals.isNotEmpty() || awayGoals.isNotEmpty() || homeYellows.isNotEmpty() || awayYellows.isNotEmpty()) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = CardDark),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Összegzett gólok és lapok", color = AccentGold, fontWeight = FontWeight.Bold)
                                homeGoals.forEach { g ->
                                    Text(
                                        text = "⚽ Hazai ${g.minute}'${g.extraMin?.takeIf { it.isNotBlank() }?.let { "+$it" } ?: ""} — ${g.playerName}",
                                        color = AccentGreen
                                    )
                                }
                                awayGoals.forEach { g ->
                                    Text(
                                        text = "⚽ Vendég ${g.minute}'${g.extraMin?.takeIf { it.isNotBlank() }?.let { "+$it" } ?: ""} — ${g.playerName}",
                                        color = AccentCyan
                                    )
                                }
                                homeYellows.forEach { c ->
                                    Text(
                                        text = "🟨 Hazai ${c.minute}' — ${c.playerName} (${c.comment ?: "Sárga lap"})",
                                        color = AccentGold
                                    )
                                }
                                awayYellows.forEach { c ->
                                    Text(
                                        text = "🟨 Vendég ${c.minute}' — ${c.playerName} (${c.comment ?: "Sárga lap"})",
                                        color = AccentGold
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

@Composable
private fun StatComparisonRow(label: String, homeVal: String, awayVal: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(homeVal.ifBlank { "-" }, color = TextPrimary, fontWeight = FontWeight.Bold)
        Text(label, color = TextMuted)
        Text(awayVal.ifBlank { "-" }, color = TextPrimary, fontWeight = FontWeight.Bold)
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

package com.example.focitipp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.core.content.FileProvider
import java.io.File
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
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
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import com.example.focitipp.ui.theme.LocalAppDark
import com.example.focitipp.ui.components.TeamCrestImage
import com.example.focitipp.ui.components.TipHelperMatchCard

private val BgDark = Color(0xFF0D151C)
private val CardDark = Color(0xFF16222D)
private val LeagueHeaderBg = Color(0xFF1E3040)
private val AccentGreen = Color(0xFF00E676)
private val AccentGold = Color(0xFFFFC107)
private val AccentCyan = Color(0xFF29B6F6)
private val TextPrimary = Color(0xFFF4F7FA)
private val TextMuted = Color(0xFF90A4AE)

private val BgLight = Color(0xFFF2F5F8)
private val CardLight = Color(0xFFFFFFFF)
private val HeaderLight = Color(0xFFE0EAF1)
private val TextLight = Color(0xFF17232D)
private val MutedLight = Color(0xFF607482)

@Composable
private fun appBackground(): Color =
    if (LocalAppDark.current) BgDark else BgLight

@Composable
private fun appCard(): Color =
    if (LocalAppDark.current) CardDark else CardLight

@Composable
private fun appHeader(): Color =
    if (LocalAppDark.current) LeagueHeaderBg else HeaderLight

@Composable
private fun appText(): Color =
    if (LocalAppDark.current) TextPrimary else TextLight

@Composable
private fun appMuted(): Color =
    if (LocalAppDark.current) TextMuted else MutedLight

/**
 * StatPal időpont átalakítása.
 *
 * A forrás dátumát és időpontját UTC-ként értelmezzük,
 * majd a Europe/Budapest időzónára alakítjuk.
 *
 * A SimpleDateFormat a mérkőzés dátuma alapján
 * automatikusan kezeli a téli és nyári időszámítást.
 */
private fun formatMatchDateTime(
    date: String,
    time: String
): String {
    if (date.isBlank() || time.isBlank()) {
        return listOf(date, time)
            .filter { it.isNotBlank() }
            .joinToString(" ")
    }

    return try {
        val inputFormat = SimpleDateFormat(
            "dd.MM.yyyy HH:mm",
            Locale.ROOT
        ).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone("UTC")
        }

        val outputFormat = SimpleDateFormat(
            "dd.MM.yyyy HH:mm",
            Locale.forLanguageTag("hu-HU")
        ).apply {
            timeZone = TimeZone.getTimeZone("Europe/Budapest")
        }

        val parsedDate = inputFormat.parse("$date $time")
            ?: return "$date $time"

        outputFormat.format(parsedDate)
    } catch (_: Exception) {
        "$date $time"
    }
}

fun formatMatchTime(
    date: String,
    time: String
): String {
    return formatMatchDateTime(date, time)
        .substringAfterLast(" ")
}

/**
 * Egységes mérkőzésstátusz-besorolás.
 *
 * Fontos: az ismeretlen státusz nem számít élőnek.
 */
private enum class MatchStatusType {
    LIVE,
    NOT_STARTED,
    FINISHED,
    POSTPONED,
    CANCELLED,
    SUSPENDED,
    INTERRUPTED,
    ABANDONED,
    UNKNOWN
}

private fun normalizeMatchStatus(status: String?): String {
    return status
        ?.trim()
        ?.uppercase(Locale.ROOT)
        ?.replace('-', '_')
        ?.replace(' ', '_')
        .orEmpty()
}

private fun classifyMatchStatus(status: String?): MatchStatusType {
    val normalized = normalizeMatchStatus(status)

    // StatPal gyakran a kezdési időt adja vissza statusként (pl. "14:00", "00:10")
    if (normalized.matches(Regex("""^\d{1,2}:\d{2}$"""))) {
        return MatchStatusType.NOT_STARTED
    }

    // Élő perc (pl. "23", "45", "90+2", "45+1")
    if (normalized.matches(Regex("""^\d{1,3}(\+\d{1,2})?$"""))) {
        return MatchStatusType.LIVE
    }

    return when (normalized) {
        "LIVE",
        "INPLAY",
        "IN_PLAY",
        "1H",
        "2H",
        "HT",
        "ET",
        "BT",
        "P",
        "FIRST_HALF",
        "SECOND_HALF",
        "EXTRA_TIME",
        "PENALTY_SHOOTOUT" -> MatchStatusType.LIVE

        "FT",
        "AET",
        "PENS",
        "FT_PEN",
        "FINISHED",
        "COMPLETED",
        "AFTER_EXTRA_TIME",
        "AFTER_PENALTIES" -> MatchStatusType.FINISHED

        "",
        "NS",
        "TBD",
        "SCHEDULED",
        "NOT_STARTED",
        "NOTSTARTED",
        "UPCOMING" -> MatchStatusType.NOT_STARTED

        "PST",
        "POSTPONED",
        "DELAYED" -> MatchStatusType.POSTPONED

        "CANC",
        "CANCELLED",
        "CANCELED" -> MatchStatusType.CANCELLED

        "SUSP",
        "SUSPENDED" -> MatchStatusType.SUSPENDED

        "INT",
        "INTERRUPTED" -> MatchStatusType.INTERRUPTED

        "ABD",
        "ABANDONED" -> MatchStatusType.ABANDONED

        "AWD",
        "WO",
        "WALKOVER" -> MatchStatusType.FINISHED

        else -> MatchStatusType.UNKNOWN
    }
}

private fun isLiveMatch(status: String?): Boolean =
    classifyMatchStatus(status) == MatchStatusType.LIVE

private fun matchStatusLabel(status: String?): String {
    return when (classifyMatchStatus(status)) {
        MatchStatusType.LIVE -> {
            val normalized = normalizeMatchStatus(status)
            when (normalized) {
                "HT" -> "FÉLIDŐ"
                "ET" -> "HOSSZABBÍTÁS"
                "BT" -> "SZÜNET"
                "P", "PENALTY_SHOOTOUT" -> "TIZENEGYESEK"
                else -> "ÉLŐ"
            }
        }

        MatchStatusType.NOT_STARTED -> "KEZDÉS"
        MatchStatusType.FINISHED -> "VÉGE"
        MatchStatusType.POSTPONED -> "HALASZTVA"
        MatchStatusType.CANCELLED -> "TÖRÖLVE"
        MatchStatusType.SUSPENDED -> "FELFÜGGESZTVE"
        MatchStatusType.INTERRUPTED -> "MEGSZAKÍTVA"
        MatchStatusType.ABANDONED -> "FÉLBESZAKADT"
        MatchStatusType.UNKNOWN -> "NEM ELÉRHETŐ"
    }
}

object ThemeStorage {
    private const val PREFS = "soccertips_prefs"
    private const val KEY_DARK = "dark_theme"

    fun getDarkMode(context: Context): Boolean {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_DARK, true)
    }

    fun saveDarkMode(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_DARK, enabled)
            .apply()
    }
}

data class UserBet(
    val matchName: String,
    val pick: String,
    val odd: Double,
    val stake: Int
)

data class SelectedMatchContext(
    val leagueId: String,
    val leagueName: String,
    val leagueCountry: String = "",
    val match: SoccerMatch
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val api = StatPalService.create()
        val appContext = this

        setContent {
            var isDark by remember {
                mutableStateOf(ThemeStorage.getDarkMode(appContext))
            }

            val scheme = if (isDark) {
                darkColorScheme(
                    primary = AccentGreen,
                    secondary = AccentGold,
                    tertiary = AccentCyan,
                    background = BgDark,
                    surface = CardDark,
                    onPrimary = Color(0xFF062112),
                    onBackground = TextPrimary,
                    onSurface = TextPrimary
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFF008C55),
                    secondary = Color(0xFFB88600),
                    tertiary = Color(0xFF0277BD),
                    background = BgLight,
                    surface = CardLight,
                    onPrimary = Color.White,
                    onBackground = TextLight,
                    onSurface = TextLight
                )
            }

            CompositionLocalProvider(LocalAppDark provides isDark) {
                MaterialTheme(colorScheme = scheme) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = if (isDark) BgDark else BgLight
                    ) {
                        SoccertipsApp(
                            api = api,
                            isDark = isDark,
                            onToggleTheme = {
                                isDark = !isDark
                                ThemeStorage.saveDarkMode(appContext, isDark)
                            }
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SoccertipsApp(
    api: StatPalApi,
    isDark: Boolean,
    onToggleTheme: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var apiKey by remember { mutableStateOf(ApiKeyStorage.getApiKey(context)) }
    var showKeyEditor by remember { mutableStateOf(apiKey.isBlank()) }

    var dayOffset by remember { mutableIntStateOf(0) }
    var leagues by remember { mutableStateOf(emptyList<LeagueGroup>()) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var onlyLive by remember { mutableStateOf(false) }
    var onlyFavorites by remember { mutableStateOf(false) }
    var favoriteTeams by remember { mutableStateOf(FavoritesStorage.getFavoriteTeams(context)) }
    var favoriteLeagues by remember { mutableStateOf(FavoritesStorage.getFavoriteLeagues(context)) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedTab by remember { mutableIntStateOf(0) }
    var balance by remember { mutableIntStateOf(10000) }
    var myBets by remember { mutableStateOf(SlipStorage.load(context)) }
    var selectedMatchForStats by remember {
        mutableStateOf<SelectedMatchContext?>(null)
    }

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

                val fetchedLeagues = if (offsetValue == 0) {
                    api.getLiveMatches(keyToUse)
                        .liveMatches?.league ?: emptyList()
                } else {
                    api.getDailyMatches(offsetValue, keyToUse)
                        .data?.league ?: emptyList()
                }

                leagues = fetchedLeagues
            } catch (e: Exception) {
                errorMessage =
                    "Nem sikerült betölteni a meccseket: " +
                    (e.localizedMessage ?: "Ismeretlen hiba")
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

    // Élő automatikus frissítés (30 mp-enként, ha csak élő van bekapcsolva)
    LaunchedEffect(onlyLive, apiKey, dayOffset) {
        if (!onlyLive || apiKey.isBlank()) return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(30_000)
            if (onlyLive) {
                loadMatches(apiKey, dayOffset)
            }
        }
    }

    // Egyszerű in-app frissítés ellenőrzés (példa: versionCode > 5 esetén ajánl frissítést)
    var showUpdateDialog by remember { mutableStateOf(false) }
    var updateProgress by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        // Itt lehetne egy remote JSON-t lekérdezni a legfrissebb versionCode-ért.
        // Most egyszerűsített: ha a beépített "legújabb" nagyobb, mint a jelenlegi.
        val currentVersion = 6 // ezt a build.gradle.kts versionCode-jával tartsd szinkronban
        val latestVersion = 5  // ide jöhet a szerverről jövő érték
        if (latestVersion > currentVersion) {
            showUpdateDialog = true
        }
    }

    Scaffold(
        containerColor = appBackground(),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = appHeader(),
                    titleContentColor = appText()
                ),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "SOCCERTIPS",
                            fontWeight = FontWeight.ExtraBold,
                            color = AccentGreen
                        )

                        Spacer(modifier = Modifier.width(6.dp))

                        Text(
                            "v1.5",
                            color = appMuted(),
                            style = MaterialTheme.typography.labelSmall
                        )

                        Spacer(modifier = Modifier.width(10.dp))

                        Surface(
                            color = AccentCyan.copy(alpha = 0.18f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "$balance Ft",
                                color = AccentCyan,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.padding(
                                    horizontal = 8.dp,
                                    vertical = 4.dp
                                )
                            )
                        }
                    }
                },
                actions = {
                    TextButton(onClick = onToggleTheme) {
                        Text(
                            if (isDark) "☀ Világos" else "☾ Sötét",
                            color = AccentGold,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    TextButton(onClick = { showUpdateDialog = true }) {
                        Text(
                            "Frissítés",
                            color = AccentGreen,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    TextButton(onClick = { showKeyEditor = !showKeyEditor }) {
                        Text(
                            if (showKeyEditor) "Bezár" else "API Kulcs",
                            color = AccentCyan,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                color = AccentGreen,
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = {
                        showKeyEditor = false
                        selectedMatchForStats = null
                        selectedTab = 0
                    }) {
                        Text(
                            "Eredmények",
                            color = if (selectedTab == 0) Color(0xFF062112) else Color(0xFF062112).copy(alpha = 0.7f),
                            fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                    TextButton(onClick = {
                        showKeyEditor = false
                        selectedMatchForStats = null
                        selectedTab = 1
                    }) {
                        Text(
                            "SZELVÉNY (${myBets.size})",
                            color = if (selectedTab == 1) Color(0xFF062112) else Color(0xFF062112).copy(alpha = 0.7f),
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .background(appBackground())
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
                    isLoading -> {
                        CircularProgressIndicator(
                            color = AccentGreen,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }

                    errorMessage != null -> {
                        Column(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                errorMessage!!,
                                color = Color(0xFFFF5252),
                                textAlign = TextAlign.Center
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            Button(
                                onClick = { loadMatches(apiKey, dayOffset) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AccentGreen
                                )
                            ) {
                                Text(
                                    "Újrapróbálás",
                                    color = Color(0xFF062112),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    selectedTab == 0 -> {
                        FlashscoreStyleMatchesScreen(
                            api = api,
                            apiKey = apiKey,
                            dayOffset = dayOffset,
                            onSelectOffset = { dayOffset = it },
                            leagues = leagues,
                            onlyLive = onlyLive,
                            onToggleLive = { onlyLive = it },
                            onlyFavorites = onlyFavorites,
                            onToggleFavorites = { onlyFavorites = it },
                            favoriteTeams = favoriteTeams,
                            favoriteLeagues = favoriteLeagues,
                            onToggleTeamFavorite = { id ->
                                FavoritesStorage.toggleTeam(context, id)
                                favoriteTeams = FavoritesStorage.getFavoriteTeams(context)
                            },
                            onToggleLeagueFavorite = { id ->
                                FavoritesStorage.toggleLeague(context, id)
                                favoriteLeagues = FavoritesStorage.getFavoriteLeagues(context)
                            },
                            searchQuery = searchQuery,
                            onSearchChange = { searchQuery = it },
                            onRefresh = { loadMatches(apiKey, dayOffset) },
                            onOpenStats = { league, match ->
                                selectedMatchForStats = SelectedMatchContext(
                                    league.id,
                                    league.name,
                                    league.country,
                                    match
                                )
                            },
                            onAddBet = { matchName, pick, odd, stake ->
                                myBets = myBets + UserBet(matchName, pick, odd, 0)
                                SlipStorage.save(context, myBets)
                            }
                        )
                    }

                    else -> BetsHistoryScreen(
                        bets = myBets,
                        onRemove = { index ->
                            if (index in myBets.indices) {
                                myBets = myBets.filterIndexed { i, _ -> i != index }
                                SlipStorage.save(context, myBets)
                            }
                        },
                        onClear = {
                            myBets = emptyList()
                            SlipStorage.clear(context)
                        }
                    )
                }
            }

            if (showUpdateDialog) {
                AlertDialog(
                    onDismissRequest = { showUpdateDialog = false },
                    title = { Text("Frissítés") },
                    text = {
                        Column {
                            Text("Jelenlegi verzió: 1.5 (code 6)")
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("A frissítés letöltéséhez és telepítéséhez nyomd meg a Telepítés gombot.")
                            updateProgress?.let {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(it, color = AccentCyan)
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            scope.launch {
                                try {
                                    updateProgress = "Letöltés..."
                                    val apkFile = withContext(Dispatchers.IO) {
                                        val url = URL(UpdateChecker.LATEST_APK_URL)
                                        val connection = url.openConnection()
                                        connection.connect()
                                        val file = File(context.cacheDir, "update.apk")
                                        connection.getInputStream().use { input ->
                                            file.outputStream().use { output ->
                                                input.copyTo(output)
                                            }
                                        }
                                        file
                                    }
                                    updateProgress = "Telepítés indítása..."
                                    installApk(context, apkFile)
                                    showUpdateDialog = false
                                } catch (e: Exception) {
                                    updateProgress = "Hiba: ${e.localizedMessage ?: "ismeretlen"}"
                                }
                            }
                        }) {
                            Text("Telepítés")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showUpdateDialog = false }) {
                            Text("Mégse")
                        }
                    }
                )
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
            .background(appBackground())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            "StatPal API Kulcs beállítása",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = AccentGreen
        )

        Text(
            "Írd be a saját StatPal API kulcsodat. A telefonodon kerül mentésre.",
            color = appMuted(),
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
                            val countResp =
                                api.getRequestCount(inputKey.trim())

                            statusText =
                                "Kulcs érvényes! Mai kérések: " +
                                "${countResp.requestCount ?: 0} " +
                                "(${countResp.currentDate ?: ""})"
                        } catch (e: Exception) {
                            statusText =
                                "Ellenőrzési hiba: ${e.localizedMessage}"
                        } finally {
                            isChecking = false
                        }
                    }
                },
                modifier = Modifier.weight(1f),
                border = BorderStroke(1.dp, AccentCyan)
            ) {
                Text(
                    if (isChecking) "Teszt..." else "Kulcs teszt",
                    color = AccentCyan
                )
            }

            Button(
                onClick = { onSaveKey(inputKey) },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AccentGreen
                )
            ) {
                Text(
                    "Mentés",
                    color = Color(0xFF062112),
                    fontWeight = FontWeight.Bold
                )
            }
        }

        statusText?.let {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = appCard()
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    it,
                    color = AccentGold,
                    modifier = Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterialApi::class)
fun FlashscoreStyleMatchesScreen(
    api: StatPalApi,
    apiKey: String,
    dayOffset: Int,
    onSelectOffset: (Int) -> Unit,
    leagues: List<LeagueGroup>,
    onlyLive: Boolean,
    onToggleLive: (Boolean) -> Unit,
    onlyFavorites: Boolean,
    onToggleFavorites: (Boolean) -> Unit,
    favoriteTeams: Set<String>,
    favoriteLeagues: Set<String>,
    onToggleTeamFavorite: (String) -> Unit,
    onToggleLeagueFavorite: (String) -> Unit,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onOpenStats: (LeagueGroup, SoccerMatch) -> Unit,
    onAddBet: (String, String, Double, Int) -> Unit
) {
    val offsetOptions = listOf(-2, -1, 0, 1, 2, 3)

    val sortedLeagues = remember(leagues) {
        CountryLeagueLocalization.sortLeagues(leagues)
    }

    val visibleLeagues = remember(sortedLeagues, onlyLive, onlyFavorites, searchQuery, favoriteTeams, favoriteLeagues) {
        val q = searchQuery.trim().lowercase()
        sortedLeagues.mapNotNull { league ->
            val leagueFav = favoriteLeagues.contains(league.id)
            val matches = (league.match ?: emptyList()).filter { match ->
                val liveOk = !onlyLive || isLiveMatch(match.status)
                val favOk = !onlyFavorites || leagueFav ||
                    favoriteTeams.contains(match.home.id) ||
                    favoriteTeams.contains(match.away.id)
                val searchOk = q.isEmpty() ||
                    match.home.name.lowercase().contains(q) ||
                    match.away.name.lowercase().contains(q) ||
                    league.name.lowercase().contains(q) ||
                    league.country.lowercase().contains(q)
                liveOk && favOk && searchOk
            }

            if (matches.isNotEmpty()) league to matches else null
        }
    }

    val leagueKeys = remember(visibleLeagues) {
        visibleLeagues.mapIndexed { index, (league, _) ->
            val base = league.id.ifBlank {
                "${league.country}_${league.name}"
            }
            "league_${index}_$base"
        }
    }

    var expandedLeagues by remember {
        mutableStateOf<Set<String>>(emptySet())
    }

    LaunchedEffect(leagueKeys) {
        expandedLeagues = leagueKeys.toSet()
    }

        val pullRefreshState = rememberPullRefreshState(
        refreshing = false, // parent manages loading
        onRefresh = onRefresh
    )

val allExpanded = leagueKeys.isNotEmpty() &&
        leagueKeys.all { it in expandedLeagues }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(appBackground())
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(appHeader().copy(alpha = 0.75f))
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            offsetOptions.forEach { off ->
                val label = when (off) {
                    0 -> "Ma"
                    -1 -> "Tegnap"
                    1 -> "Holnap"
                    else -> if (off > 0) "+$off nap" else "$off nap"
                }

                FilterChip(
                    selected = dayOffset == off,
                    onClick = { onSelectOffset(off) },
                    label = {
                        Text(
                            label,
                            fontWeight = if (dayOffset == off) {
                                FontWeight.Bold
                            } else {
                                FontWeight.Normal
                            }
                        )
                    }
                )
            }
        }

        // Keresőmező
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp),
            placeholder = { Text("Keresés csapatra vagy ligára...") },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AccentGreen,
                unfocusedBorderColor = appMuted().copy(alpha = 0.5f),
                focusedTextColor = appText(),
                unfocusedTextColor = appText(),
                cursorColor = AccentGreen
            )
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(appCard())
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = !onlyLive,
                    onClick = { onToggleLive(false) },
                    label = { Text("MIND") }
                )

                FilterChip(
                    selected = onlyLive,
                    onClick = { onToggleLive(true) },
                    label = {
                        Text(
                            "● ÉLŐ",
                            color = AccentGreen,
                            fontWeight = FontWeight.Bold
                        )
                    }
                )

                FilterChip(
                    selected = onlyFavorites,
                    onClick = { onToggleFavorites(!onlyFavorites) },
                    label = {
                        Text(
                            if (onlyFavorites) "★ KEDVENCEK" else "☆ KEDVENCEK",
                            color = if (onlyFavorites) AccentGold else appMuted(),
                            fontWeight = FontWeight.Bold
                        )
                    }
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = {
                        expandedLeagues = if (allExpanded) {
                            emptySet()
                        } else {
                            leagueKeys.toSet()
                        }
                    }
                ) {
                    Text(
                        if (allExpanded) "Összecsuk" else "Összes nyitása",
                        color = AccentCyan,
                        fontWeight = FontWeight.Bold
                    )
                }

                TextButton(onClick = onRefresh) {
                    Text(
                        "Frissít",
                        color = AccentGreen,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (visibleLeagues.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(20.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    when {
                        searchQuery.isNotBlank() -> "Nincs találat a keresésre."
                        onlyLive -> "Jelenleg nincs élő mérkőzés."
                        onlyFavorites -> "Nincs kedvenc csapat vagy liga mérkőzése."
                        else -> "Nincs megjeleníthető mérkőzés erre a napra."
                    },
                    color = appMuted(),
                    textAlign = TextAlign.Center
                )
            }
        } else {
            Box(Modifier.pullRefresh(pullRefreshState)) {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                visibleLeagues.forEachIndexed { index, (league, matches) ->
                    val key = leagueKeys.getOrElse(index) {
                        "league_${index}_${league.id.ifBlank {
                            "${league.country}_${league.name}"
                        }}"
                    }

                    val expanded = key in expandedLeagues

                    item(key = key) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(appHeader())
                                .clickable {
                                    expandedLeagues =
                                        if (expanded) {
                                            expandedLeagues - key
                                        } else {
                                            expandedLeagues + key
                                        }
                                }
                                .padding(
                                    horizontal = 12.dp,
                                    vertical = 11.dp
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                CountryLeagueLocalization.countryFlag(
                                    league.country
                                ),
                                style = MaterialTheme.typography.titleMedium
                            )

                            Spacer(modifier = Modifier.width(8.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    CountryLeagueLocalization.countryHungarian(
                                        league.country
                                    ),
                                    color = appMuted(),
                                    style = MaterialTheme.typography.labelSmall
                                )

                                Text(
                                    CountryLeagueLocalization.leagueHungarian(
                                        league.name,
                                        league.country
                                    ),
                                    color = appText(),
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }

                            Text(
                                if (favoriteLeagues.contains(league.id)) "★" else "☆",
                                color = if (favoriteLeagues.contains(league.id)) AccentGold else appMuted(),
                                modifier = Modifier
                                    .clickable { onToggleLeagueFavorite(league.id) }
                                    .padding(end = 8.dp),
                                fontWeight = FontWeight.Bold
                            )

                            Text(
                                "${matches.size} meccs",
                                color = AccentCyan,
                                style = MaterialTheme.typography.labelSmall
                            )

                            Spacer(modifier = Modifier.width(8.dp))

                            Text(
                                if (expanded) "▼" else "▶",
                                color = AccentGreen,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (expanded) {
                        itemsIndexed(
                            items = matches,
                            key = { matchIndex, match ->
                                "${key}_match_${match.mainId.ifBlank {
                                    matchIndex.toString()
                                }}_$matchIndex"
                            }
                        ) { _, match ->
                            TipHelperMatchCard(
                                match = match,
                                league = league,
                                api = api,
                                apiKey = apiKey,
                                selectedPicks = myBets.filter { it.matchName == "${match.home.name} - ${match.away.name}" }.map { it.pick }.toSet(),
                                onSelect = { pick, odd ->
                                    val matchName = "${match.home.name} - ${match.away.name}"
                                    val existing = myBets.indexOfFirst { it.matchName == matchName && it.pick == pick }
                                    if (existing >= 0) {
                                        myBets = myBets.filterIndexed { i, _ -> i != existing }
                                    } else {
                                        myBets = myBets + UserBet(matchName, pick, odd, 0)
                                    }
                                    SlipStorage.save(context, myBets)
                                },
                                onOpenStats = {
                                    onOpenStats(league, match)
                                }
                            )
                        }
                    }
                }
            }
            PullRefreshIndicator(
                refreshing = false,
                state = pullRefreshState,
                modifier = Modifier.align(Alignment.TopCenter),
                backgroundColor = appCard(),
                contentColor = AccentGreen
            )
            }
        }
    }
}


private fun displayScore(goals: String?, treatAsNotStarted: Boolean): String {
    if (treatAsNotStarted) return "-"
    val g = goals?.trim().orEmpty()
    if (g.isEmpty() || g == "?" || g == "-" || g == "null") return "-"
    return g
}

@Composable
fun FlashscoreMatchRow(
    match: SoccerMatch,
    league: LeagueGroup,
    api: StatPalApi,
    apiKey: String,
    favoriteTeams: Set<String>,
    onToggleTeamFavorite: (String) -> Unit,
    onOpenStats: () -> Unit,
    onAddBet: (String, String, Double, Int) -> Unit
) {
    var showBetDialog by remember { mutableStateOf(false) }
    var oddsLoading by remember { mutableStateOf(false) }
    var homeOdd by remember { mutableStateOf<Double?>(null) }
    var drawOdd by remember { mutableStateOf<Double?>(null) }
    var awayOdd by remember { mutableStateOf<Double?>(null) }

    val statusType = classifyMatchStatus(match.status)
    val isLive = statusType == MatchStatusType.LIVE
    val isNotStarted = statusType == MatchStatusType.NOT_STARTED

    val statusColor = when (statusType) {
        MatchStatusType.LIVE -> AccentGreen
        MatchStatusType.FINISHED -> appMuted()
        MatchStatusType.NOT_STARTED -> AccentCyan
        MatchStatusType.POSTPONED,
        MatchStatusType.CANCELLED,
        MatchStatusType.SUSPENDED,
        MatchStatusType.INTERRUPTED,
        MatchStatusType.ABANDONED,
        MatchStatusType.UNKNOWN -> AccentGold
    }

    val localTime = formatMatchTime(match.date, match.time)

    LaunchedEffect(match.mainId, league.id, apiKey) {
        if (apiKey.isBlank() || league.id.isBlank()) return@LaunchedEffect
        oddsLoading = true
        try {
            val resp = api.getPrematchOdds(league.id, apiKey)
            val oddsMatch = resp.prematchOdds?.league?.match
                ?.find { it.mainId == match.mainId }
            val market = oddsMatch?.odds?.find { 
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
        oddsLoading = false
    }

    val statusText = when (statusType) {
        MatchStatusType.NOT_STARTED -> localTime.ifBlank {
            matchStatusLabel(match.status)
        }

        MatchStatusType.LIVE -> {
            val label = matchStatusLabel(match.status)
            if (label == "ÉLŐ") {
                "● ÉLŐ"
            } else {
                label
            }
        }

        MatchStatusType.UNKNOWN -> {
            // Ha van időpont, inkább azt mutassuk (gyakran nem kezdődött meccs)
            if (localTime.isNotBlank()) localTime else matchStatusLabel(match.status)
        }

        else -> matchStatusLabel(match.status)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .clickable { onOpenStats() },
        colors = CardDefaults.cardColors(
            containerColor = appCard()
        ),
        border = BorderStroke(
            width = if (isLive) 1.dp else 0.5.dp,
            color = if (isLive) {
                AccentGreen.copy(alpha = 0.6f)
            } else {
                appMuted().copy(alpha = 0.25f)
            }
        ),
        shape = RoundedCornerShape(8.dp)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.width(88.dp),
                    horizontalAlignment = Alignment.Start
                ) {
                    Text(
                        text = statusText,
                        color = statusColor,
                        fontWeight = FontWeight.ExtraBold,
                        style = MaterialTheme.typography.labelLarge
                    )

                    if (!isNotStarted && match.time.isNotBlank()) {
                        Text(
                            localTime,
                            color = appMuted(),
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
                            TeamCrestImage(
                                teamId = match.home.id,
                                apiKey = apiKey
                            )

                            Spacer(modifier = Modifier.width(6.dp))

                            Text(
                                match.home.name,
                                color = appText(),
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                if (favoriteTeams.contains(match.home.id)) "★" else "☆",
                                color = if (favoriteTeams.contains(match.home.id)) AccentGold else appMuted(),
                                modifier = Modifier
                                    .clickable { onToggleTeamFavorite(match.home.id) }
                                    .padding(start = 4.dp),
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Text(
                            text = displayScore(match.home.goals, isNotStarted || statusType == MatchStatusType.UNKNOWN),
                            color = if (isLive) AccentGreen else AccentGold,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }

                    Spacer(modifier = Modifier.height(5.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            TeamCrestImage(
                                teamId = match.away.id,
                                apiKey = apiKey
                            )

                            Spacer(modifier = Modifier.width(6.dp))

                            Text(
                                match.away.name,
                                color = appText(),
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                if (favoriteTeams.contains(match.away.id)) "★" else "☆",
                                color = if (favoriteTeams.contains(match.away.id)) AccentGold else appMuted(),
                                modifier = Modifier
                                    .clickable { onToggleTeamFavorite(match.away.id) }
                                    .padding(start = 4.dp),
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Text(
                            text = displayScore(match.away.goals, isNotStarted || statusType == MatchStatusType.UNKNOWN),
                            color = if (isLive) AccentGreen else AccentGold,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }

            // Odds megjelenítés
            if (homeOdd != null || drawOdd != null || awayOdd != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    listOf(
                        "1" to homeOdd,
                        "X" to drawOdd,
                        "2" to awayOdd
                    ).forEach { (label, odd) ->
                        if (odd != null) {
                            Surface(
                                color = AccentCyan.copy(alpha = 0.15f),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    "$label  ${"%.2f".format(odd)}",
                                    color = AccentCyan,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelMedium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Tipp gomb
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = { showBetDialog = true },
                modifier = Modifier.align(Alignment.End),
                colors = ButtonDefaults.buttonColors(containerColor = AccentGreen.copy(alpha = 0.9f)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text("Tipp", color = Color(0xFF062112), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
            }
        }
    }

    if (showBetDialog) {
        BetDialog(
            match = match,
            league = league,
            api = api,
            apiKey = apiKey,
            onDismiss = { showBetDialog = false },
            onConfirm = { pick, odd, stake ->
                onAddBet("${match.home.name} - ${match.away.name}", pick, odd, stake)
                showBetDialog = false
            }
        )
    }
}

@Composable
private fun BetDialog(
    match: SoccerMatch,
    league: LeagueGroup,
    api: StatPalApi,
    apiKey: String,
    onDismiss: () -> Unit,
    onConfirm: (String, Double, Int) -> Unit
) {
    var stake by remember { mutableStateOf("100") }
    var selectedPick by remember { mutableStateOf<String?>(null) }
    var homeOdd by remember { mutableStateOf<Double?>(null) }
    var drawOdd by remember { mutableStateOf<Double?>(null) }
    var awayOdd by remember { mutableStateOf<Double?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(match.mainId) {
        try {
            val resp = api.getPrematchOdds(league.id, apiKey)
            val oddsMatch = resp.prematchOdds?.league?.match
                ?.find { it.mainId == match.mainId }
            if (oddsMatch == null) {
                error = "Nincs odds adat ehhez a meccshez (liga: ${league.id})"
                return@LaunchedEffect
            }
            val market = oddsMatch.odds?.find { 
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
            if (homeOdd == null && drawOdd == null && awayOdd == null) {
                error = "Nem található 1X2 piac"
            }
        } catch (e: Exception) {
            error = "Hiba: ${e.localizedMessage ?: e.javaClass.simpleName}"
        } finally {
            loading = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${match.home.name} - ${match.away.name}") },
        text = {
            Column {
                if (loading) {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
                } else if (error != null) {
                    Text(error!!, color = Color.Red)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Add meg kézzel az oddst:", style = MaterialTheme.typography.labelSmall)
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedTextField(
                            value = homeOdd?.toString() ?: "",
                            onValueChange = { homeOdd = it.toDoubleOrNull() },
                            label = { Text("1") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = drawOdd?.toString() ?: "",
                            onValueChange = { drawOdd = it.toDoubleOrNull() },
                            label = { Text("X") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = awayOdd?.toString() ?: "",
                            onValueChange = { awayOdd = it.toDoubleOrNull() },
                            label = { Text("2") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }
                } else {
                    Text("Válassz tippet:", fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            "1" to homeOdd,
                            "X" to drawOdd,
                            "2" to awayOdd
                        ).forEach { (label, odd) ->
                            if (odd != null) {
                                FilterChip(
                                    selected = selectedPick == label,
                                    onClick = { selectedPick = label },
                                    label = { Text("$label  ${String.format("%.2f", odd)}") }
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = stake,
                        onValueChange = { stake = it.filter { c -> c.isDigit() } },
                        label = { Text("Tét (Ft)") },
                        singleLine = true
                    )
                }
            }
        },
        confirmButton = {
            val stakeInt = stake.toIntOrNull() ?: 0
            val odd = when (selectedPick) {
                "1" -> homeOdd
                "X" -> drawOdd
                "2" -> awayOdd
                else -> null
            }
            TextButton(
                onClick = {
                    if (selectedPick != null && odd != null && stakeInt > 0) {
                        onConfirm(selectedPick!!, odd, stakeInt)
                    }
                },
                enabled = selectedPick != null && odd != null && stakeInt > 0
            ) {
                Text("Hozzáadás")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Mégse") }
        }
    )
}

@Composable
fun MatchStatsDetailScreen(
    api: StatPalApi,
    apiKey: String,
    selected: SelectedMatchContext,
    onBack: () -> Unit
) {
    var isLoading by remember { mutableStateOf(true) }
    var detail by remember {
        mutableStateOf<MatchStatsDetail?>(null)
    }
    var homeOdd by remember { mutableStateOf<Double?>(null) }
    var drawOdd by remember { mutableStateOf<Double?>(null) }
    var awayOdd by remember { mutableStateOf<Double?>(null) }

    LaunchedEffect(selected) {
        try {
            isLoading = true

            // Stats
            val resp = api.getLeagueMatchStats(
                leagueId = selected.leagueId,
                date = selected.match.date.takeIf { it.isNotBlank() },
                key = apiKey
            )

            val list = resp.matchStats?.tournament?.matches
                ?: emptyList()

            detail = list.find {
                it.mainId == selected.match.mainId
            } ?: list.find {
                it.home.name.equals(
                    selected.match.home.name,
                    ignoreCase = true
                ) && it.away.name.equals(
                    selected.match.away.name,
                    ignoreCase = true
                )
            }
        } catch (_: Exception) {
            detail = null
        }

        // Odds
        try {
            val oddsResp = api.getPrematchOdds(selected.leagueId, apiKey)
            val oddsMatch = oddsResp.prematchOdds?.league?.match
                ?.find { it.mainId == selected.match.mainId }
            val market = oddsMatch?.odds?.find { 
                it.name.contains("1X2", ignoreCase = true) || 
                it.name.contains("Match Winner", ignoreCase = true)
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

        isLoading = false
    }

    val matchEvents = selected.match.events?.event ?: emptyList()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(appBackground())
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
                    Text(
                        "← Vissza",
                        color = AccentCyan,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    CountryLeagueLocalization.leagueHungarian(
                        selected.leagueName,
                        selected.leagueCountry
                    ),
                    color = appMuted(),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = appCard()
                ),
                border = BorderStroke(
                    1.dp,
                    AccentCyan.copy(alpha = 0.4f)
                ),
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
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f)
                        ) {
                            TeamCrestImage(
                                teamId = selected.match.home.id,
                                apiKey = apiKey
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Text(
                                selected.match.home.name,
                                color = appText(),
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        }

                        Text(
                            text = "${selected.match.home.goals} - ${selected.match.away.goals}",
                            color = AccentGold,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.ExtraBold
                        )

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f)
                        ) {
                            TeamCrestImage(
                                teamId = selected.match.away.id,
                                apiKey = apiKey
                            )

                            Spacer(modifier = Modifier.height(6.dp))

                            Text(
                                selected.match.away.name,
                                color = appText(),
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Státusz: ${matchStatusLabel(selected.match.status)} • ${formatMatchDateTime(selected.match.date, selected.match.time)}",
                        color = AccentGreen,
                        style = MaterialTheme.typography.labelLarge
                    )

                    if (homeOdd != null || drawOdd != null || awayOdd != null) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("1X2 odds", color = appMuted(), style = MaterialTheme.typography.labelSmall)
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("1" to homeOdd, "X" to drawOdd, "2" to awayOdd).forEach { (l, o) ->
                                if (o != null) {
                                    Surface(color = AccentCyan.copy(alpha = 0.18f), shape = RoundedCornerShape(8.dp)) {
                                        Text("$l  ${"%.2f".format(o)}", color = AccentCyan, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (matchEvents.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = appCard()
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            "Gólok és lapok",
                            color = AccentGold,
                            fontWeight = FontWeight.Bold
                        )

                        matchEvents.forEach { ev ->
                            val teamLabel =
                                if (ev.team.equals("home", true)) {
                                    "Hazai"
                                } else if (ev.team.equals("away", true)) {
                                    "Vendég"
                                } else {
                                    ev.team.ifBlank { "-" }
                                }

                            val minText = ev.minute +
                                (ev.extraMin
                                    ?.takeIf { it.isNotBlank() }
                                    ?.let { "+$it" } ?: "")

                            val typeLower = ev.type.lowercase(Locale.ROOT)
                            val (icon, color) = when {
                                typeLower.contains("goal") || typeLower == "g" ->
                                    "⚽" to AccentGreen
                                typeLower.contains("yellow") || typeLower == "yc" ->
                                    "🟨" to AccentGold
                                typeLower.contains("red") || typeLower == "rc" ->
                                    "🟥" to Color(0xFFFF5252)
                                typeLower.contains("subst") || typeLower.contains("sub") ->
                                    "🔄" to AccentCyan
                                typeLower.contains("pen") ->
                                    "🎯" to AccentGreen
                                else -> "•" to appMuted()
                            }

                            val playerText = ev.player?.takeIf { it.isNotBlank() } ?: ""
                            val assist = ev.assistPlayer
                                ?.takeIf { it.isNotBlank() }
                                ?.let { " (gólpassz: $it)" } ?: ""
                            val score = ev.result
                                ?.takeIf { it.isNotBlank() }
                                ?.let { " [$it]" } ?: ""

                            val typeLabel = when {
                                typeLower.contains("yellow") -> "Sárga lap"
                                typeLower.contains("red") -> "Piros lap"
                                typeLower.contains("subst") || typeLower.contains("sub") -> "Csere"
                                typeLower.contains("goal") -> "Gól"
                                typeLower.isNotBlank() && playerText.isBlank() ->
                                    typeLower.replaceFirstChar { it.titlecase() }
                                else -> ""
                            }

                            val display = buildString {
                                append("$icon $minText' [$teamLabel]")
                                if (playerText.isNotBlank()) append(" $playerText")
                                if (typeLabel.isNotBlank() && !playerText.contains(typeLabel, true)) {
                                    append(" ($typeLabel)")
                                }
                                append(assist)
                                append(score)
                            }

                            Text(
                                display,
                                color = color,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        }

        if (isLoading) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = AccentGreen)
                }
            }
        } else if (detail != null) {
            val homeStats = detail!!.teamStats?.home
            val awayStats = detail!!.teamStats?.away

            val hasRealStats = listOf(
                homeStats?.expectedGoals?.total,
                homeStats?.shots?.total,
                homeStats?.shots?.ongoal,
                homeStats?.corners?.total,
                awayStats?.expectedGoals?.total,
                awayStats?.shots?.total
            ).any { it != null && it.isNotBlank() && it != "-" && it != "0" }

            if (hasRealStats) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = appCard()
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                "Csapatstatisztikák",
                                color = AccentGreen,
                                fontWeight = FontWeight.Bold
                            )

                            StatComparisonRow("xG", homeStats?.expectedGoals?.total ?: "-", awayStats?.expectedGoals?.total ?: "-")
                            StatComparisonRow("Lövések", homeStats?.shots?.total ?: "-", awayStats?.shots?.total ?: "-")
                            StatComparisonRow("Kapura lövés", homeStats?.shots?.ongoal ?: "-", awayStats?.shots?.ongoal ?: "-")
                            StatComparisonRow("Szögletek", homeStats?.corners?.total ?: "-", awayStats?.corners?.total ?: "-")
                            StatComparisonRow("Sárga lapok", homeStats?.yellowcards?.total ?: "-", awayStats?.yellowcards?.total ?: "-")
                            StatComparisonRow("Piros lapok", homeStats?.redcards?.total ?: "-", awayStats?.redcards?.total ?: "-")
                            StatComparisonRow("Szabálytalanságok", homeStats?.fouls?.total ?: "-", awayStats?.fouls?.total ?: "-")
                        }
                    }
                }
            } else if (matchEvents.isEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = appCard()),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                "A mérkőzés még nem kezdődött el",
                                color = AccentCyan,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Részletes statisztika a kezdés után lesz elérhető.",
                                color = appMuted(),
                                textAlign = TextAlign.Center
                            )
                            if (homeOdd != null || drawOdd != null || awayOdd != null) {
                                Spacer(Modifier.height(12.dp))
                                Text("Elérhető oddsok", color = appMuted(), style = MaterialTheme.typography.labelSmall)
                                Spacer(Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("1" to homeOdd, "X" to drawOdd, "2" to awayOdd).forEach { (l, o) ->
                                        if (o != null) {
                                            Surface(color = AccentCyan.copy(alpha = 0.18f), shape = RoundedCornerShape(8.dp)) {
                                                Text("$l  ${"%.2f".format(o)}", color = AccentCyan, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else if (matchEvents.isEmpty()) {
            item {
                Text(
                    "Ehhez a mérkőzéshez jelenleg nem érhető el részletes statisztika.\n\nA mérkőzés még nem kezdődött el, vagy nincs elérhető adat.",
                    color = appMuted(),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

@Composable
private fun StatComparisonRow(
    label: String,
    homeVal: String,
    awayVal: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            homeVal.ifBlank { "-" },
            color = appText(),
            fontWeight = FontWeight.Bold
        )

        Text(label, color = appMuted())

        Text(
            awayVal.ifBlank { "-" },
            color = appText(),
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun BetsHistoryScreen(
    bets: List<UserBet>,
    onRemove: (Int) -> Unit,
    onClear: () -> Unit
) {
    val context = LocalContext.current
    var slipStake by remember { mutableStateOf("100") }
    val stakeInt = slipStake.toIntOrNull() ?: 0

    val combinedOdd = if (bets.isEmpty()) 1.0 else bets.fold(1.0) { acc, b -> acc * b.odd }
    val potential = (stakeInt * combinedOdd).toInt()

    if (bets.isEmpty()) {
        Box(
            modifier = Modifier.fillMaxSize().background(appBackground()),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Szelvényed üres", color = appMuted(), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text("Tippeld meg a meccseket az Eredmények fülön.", color = appMuted())
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.background(appBackground()),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = appHeader()),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("SZELVÉNY", fontWeight = FontWeight.ExtraBold, color = AccentGreen, style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(12.dp))

                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Tippelt meccsek", color = appMuted())
                            Text("${bets.size}", fontWeight = FontWeight.Bold, color = appText())
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Kombinált szorzó", color = appMuted())
                            Text("${"%.2f".format(combinedOdd)}", fontWeight = FontWeight.Bold, color = AccentGold, style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(12.dp))

                        OutlinedTextField(
                            value = slipStake,
                            onValueChange = { slipStake = it.filter { c -> c.isDigit() } },
                            label = { Text("Tét a szelvényre (Ft)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Potenciális nyeremény", color = appMuted())
                            Text("$potential Ft", fontWeight = FontWeight.Bold, color = AccentGreen, style = MaterialTheme.typography.titleMedium)
                        }

                        Spacer(Modifier.height(14.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val text = buildString {
                                        appendLine("SOCCERTIPS szelvény")
                                        appendLine("Kombinált szorzó: ${"%.2f".format(combinedOdd)}")
                                        appendLine("Tét: $stakeInt Ft")
                                        appendLine("Potenciális nyeremény: $potential Ft")
                                        appendLine()
                                        bets.forEach { b ->
                                            appendLine("${b.matchName} → ${b.pick} @ ${"%.2f".format(b.odd)}")
                                        }
                                    }
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, text)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Szelvény megosztása"))
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(containerColor = AccentGreen),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Megosztás", color = Color(0xFF062112), fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = onClear,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Törlés", color = Color.Red)
                            }
                        }
                    }
                }
            }

            itemsIndexed(bets, key = { index, _ -> "bet_$index" }) { index, bet ->
                Card(
                    colors = CardDefaults.cardColors(containerColor = appCard()),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, AccentCyan.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(bet.matchName, fontWeight = FontWeight.Bold, color = appText(), style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(6.dp))
                            Surface(color = AccentGold.copy(alpha = 0.15f), shape = RoundedCornerShape(8.dp)) {
                                Text(
                                    "${bet.pick}  @  ${"%.2f".format(bet.odd)}",
                                    color = AccentGold,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        IconButton(onClick = { onRemove(index) }) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Eltávolítás",
                                tint = Color.Red
                            )
                        }
                    }
                }
            }
        }
    }
}

// ============================================================
// IN-APP UPDATE HELPER
// ============================================================

object UpdateChecker {
    // Állítsd be a legfrissebb verzió URL-jét (pl. GitHub Release asset)
    const val LATEST_APK_URL = "https://github.com/apagyizsolt6-ship-it/Soccertips/releases/latest/download/app-debug.apk"
    const val LATEST_VERSION_CODE = 6 // frissítsd, ha új verziót adsz ki

    fun isUpdateAvailable(currentVersionCode: Int): Boolean {
        return LATEST_VERSION_CODE > currentVersionCode
    }
}

fun installApk(context: Context, apkFile: File) {
    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        apkFile
    )
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/vnd.android.package-archive")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}

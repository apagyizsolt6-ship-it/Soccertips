
package com.example.focitipp

import android.content.Context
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
import java.text.Collator
import java.util.Locale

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

private val LocalAppDark = compositionLocalOf { true }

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
    var selectedTab by remember { mutableIntStateOf(0) }
    var balance by remember { mutableIntStateOf(10000) }
    var myBets by remember { mutableStateOf(emptyList<UserBet>()) }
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
            NavigationBar(containerColor = appHeader()) {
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
                            apiKey = apiKey,
                            dayOffset = dayOffset,
                            onSelectOffset = { dayOffset = it },
                            leagues = leagues,
                            onlyLive = onlyLive,
                            onToggleLive = { onlyLive = it },
                            onRefresh = { loadMatches(apiKey, dayOffset) },
                            onOpenStats = { league, match ->
                                selectedMatchForStats = SelectedMatchContext(
                                    league.id,
                                    league.name,
                                    match
                                )
                            }
                        )
                    }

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
    var bitmap by remember(teamId, apiKey) {
        mutableStateOf<Bitmap?>(null)
    }

    LaunchedEffect(teamId, apiKey) {
        if (teamId.isBlank() || apiKey.isBlank()) {
            bitmap = null
            return@LaunchedEffect
        }

        bitmap = withContext(Dispatchers.IO) {
            try {
                URL(
                    StatPalService.buildTeamImageUrl(teamId, apiKey)
                ).openStream().use {
                    BitmapFactory.decodeStream(it)
                }
            } catch (_: Exception) {
                null
            }
        }
    }

    if (bitmap != null) {
        Image(
            bitmap = bitmap!!.asImageBitmap(),
            contentDescription = "Csapatlogó",
            contentScale = ContentScale.Fit,
            modifier = modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(appHeader())
                .padding(2.dp)
        )
    } else {
        Box(
            modifier = modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(appHeader()),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "⚽",
                style = MaterialTheme.typography.labelMedium,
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

private fun normalizeName(value: String): String =
    value.trim().lowercase(Locale.ROOT)
        .replace("ü", "u")
        .replace("ö", "o")
        .replace("ő", "o")
        .replace("ó", "o")
        .replace("ú", "u")
        .replace("ű", "u")
        .replace("é", "e")
        .replace("á", "a")
        .replace("í", "i")

private val countryData = mapOf(
    "england" to ("🏴" to "Anglia"),
    "united kingdom" to ("🇬🇧" to "Egyesült Királyság"),
    "uk" to ("🇬🇧" to "Egyesült Királyság"),
    "scotland" to ("🏴󠁧󠁢󠁳󠁣󠁴󠁿" to "Skócia"),
    "wales" to ("🏴󠁧󠁢󠁷󠁬󠁳󠁿" to "Wales"),
    "northern ireland" to ("🇬🇧" to "Észak-Írország"),
    "hungary" to ("🇭🇺" to "Magyarország"),
    "germany" to ("🇩🇪" to "Németország"),
    "spain" to ("🇪🇸" to "Spanyolország"),
    "italy" to ("🇮🇹" to "Olaszország"),
    "france" to ("🇫🇷" to "Franciaország"),
    "portugal" to ("🇵🇹" to "Portugália"),
    "netherlands" to ("🇳🇱" to "Hollandia"),
    "holland" to ("🇳🇱" to "Hollandia"),
    "belgium" to ("🇧🇪" to "Belgium"),
    "turkey" to ("🇹🇷" to "Törökország"),
    "turkiye" to ("🇹🇷" to "Törökország"),
    "greece" to ("🇬🇷" to "Görögország"),
    "austria" to ("🇦🇹" to "Ausztria"),
    "switzerland" to ("🇨🇭" to "Svájc"),
    "poland" to ("🇵🇱" to "Lengyelország"),
    "czech republic" to ("🇨🇿" to "Csehország"),
    "czechia" to ("🇨🇿" to "Csehország"),
    "slovakia" to ("🇸🇰" to "Szlovákia"),
    "romania" to ("🇷🇴" to "Románia"),
    "croatia" to ("🇭🇷" to "Horvátország"),
    "serbia" to ("🇷🇸" to "Szerbia"),
    "ukraine" to ("🇺🇦" to "Ukrajna"),
    "russia" to ("🇷🇺" to "Oroszország"),
    "denmark" to ("🇩🇰" to "Dánia"),
    "sweden" to ("🇸🇪" to "Svédország"),
    "norway" to ("🇳🇴" to "Norvégia"),
    "finland" to ("🇫🇮" to "Finnország"),
    "ireland" to ("🇮🇪" to "Írország"),
    "usa" to ("🇺🇸" to "Egyesült Államok"),
    "united states" to ("🇺🇸" to "Egyesült Államok"),
    "canada" to ("🇨🇦" to "Kanada"),
    "brazil" to ("🇧🇷" to "Brazília"),
    "argentina" to ("🇦🇷" to "Argentína"),
    "mexico" to ("🇲🇽" to "Mexikó"),
    "japan" to ("🇯🇵" to "Japán"),
    "south korea" to ("🇰🇷" to "Dél-Korea"),
    "korea republic" to ("🇰🇷" to "Dél-Korea"),
    "china" to ("🇨🇳" to "Kína"),
    "australia" to ("🇦🇺" to "Ausztrália"),
    "saudi arabia" to ("🇸🇦" to "Szaúd-Arábia"),
    "qatar" to ("🇶🇦" to "Katar"),
    "united arab emirates" to ("🇦🇪" to "Egyesült Arab Emírségek"),
    "uae" to ("🇦🇪" to "Egyesült Arab Emírségek"),
    "morocco" to ("🇲🇦" to "Marokkó"),
    "egypt" to ("🇪🇬" to "Egyiptom"),
    "south africa" to ("🇿🇦" to "Dél-Afrika"),
    "nigeria" to ("🇳🇬" to "Nigéria"),
    "senegal" to ("🇸🇳" to "Szenegál"),
    "international" to ("🌍" to "Nemzetközi"),
    "africa" to ("🌍" to "Afrika"),
    "albania" to ("🇦🇱" to "Albánia"),
    "algeria" to ("🇩🇿" to "Algéria"),
    "andorra" to ("🇦🇩" to "Andorra"),
    "angola" to ("🇦🇴" to "Angola"),
    "antigua and barbuda" to ("🇦🇬" to "Antigua és Barbuda"),
    "antigua_and_barbuda" to ("🇦🇬" to "Antigua és Barbuda"),
    "armenia" to ("🇦🇲" to "Örményország"),
    "azerbaijan" to ("🇦🇿" to "Azerbajdzsán"),
    "bahrain" to ("🇧🇭" to "Bahrein"),
    "bangladesh" to ("🇧🇩" to "Banglades"),
    "belarus" to ("🇧🇾" to "Fehéroroszország"),
    "bolivia" to ("🇧🇴" to "Bolívia"),
    "bosnia and herzegovina" to ("🇧🇦" to "Bosznia-Hercegovina"),
    "bosnia" to ("🇧🇦" to "Bosznia-Hercegovina"),
    "bulgaria" to ("🇧🇬" to "Bulgária"),
    "cameroon" to ("🇨🇲" to "Kamerun"),
    "chile" to ("🇨🇱" to "Chile"),
    "colombia" to ("🇨🇴" to "Kolumbia"),
    "costa rica" to ("🇨🇷" to "Costa Rica"),
    "cyprus" to ("🇨🇾" to "Ciprus"),
    "ecuador" to ("🇪🇨" to "Ecuador"),
    "estonia" to ("🇪🇪" to "Észtország"),
    "ethiopia" to ("🇪🇹" to "Etiópia"),
    "georgia" to ("🇬🇪" to "Grúzia"),
    "ghana" to ("🇬🇭" to "Ghána"),
    "iceland" to ("🇮🇸" to "Izland"),
    "india" to ("🇮🇳" to "India"),
    "indonesia" to ("🇮🇩" to "Indonézia"),
    "iran" to ("🇮🇷" to "Irán"),
    "iraq" to ("🇮🇶" to "Irak"),
    "israel" to ("🇮🇱" to "Izrael"),
    "ivory coast" to ("🇨🇮" to "Elefántcsontpart"),
    "cote d'ivoire" to ("🇨🇮" to "Elefántcsontpart"),
    "jamaica" to ("🇯🇲" to "Jamaica"),
    "jordan" to ("🇯🇴" to "Jordánia"),
    "kazakhstan" to ("🇰🇿" to "Kazahsztán"),
    "kenya" to ("🇰🇪" to "Kenya"),
    "kosovo" to ("🇽🇰" to "Koszovó"),
    "kuwait" to ("🇰🇼" to "Kuvait"),
    "latvia" to ("🇱🇻" to "Lettország"),
    "lebanon" to ("🇱🇧" to "Libanon"),
    "lithuania" to ("🇱🇹" to "Litvánia"),
    "luxembourg" to ("🇱🇺" to "Luxemburg"),
    "malaysia" to ("🇲🇾" to "Malajzia"),
    "mali" to ("🇲🇱" to "Mali"),
    "malta" to ("🇲🇹" to "Málta"),
    "moldova" to ("🇲🇩" to "Moldova"),
    "montenegro" to ("🇲🇪" to "Montenegró"),
    "north macedonia" to ("🇲🇰" to "Észak-Macedónia"),
    "macedonia" to ("🇲🇰" to "Észak-Macedónia"),
    "oman" to ("🇴🇲" to "Omán"),
    "paraguay" to ("🇵🇾" to "Paraguay"),
    "peru" to ("🇵🇪" to "Peru"),
    "philippines" to ("🇵🇭" to "Fülöp-szigetek"),
    "slovenia" to ("🇸🇮" to "Szlovénia"),
    "tunisia" to ("🇹🇳" to "Tunézia"),
    "uganda" to ("🇺🇬" to "Uganda"),
    "uruguay" to ("🇺🇾" to "Uruguay"),
    "uzbekistan" to ("🇺🇿" to "Üzbegisztán"),
    "venezuela" to ("🇻🇪" to "Venezuela"),
    "vietnam" to ("🇻🇳" to "Vietnám"),
    "zambia" to ("🇿🇲" to "Zambia"),
    "zimbabwe" to ("🇿🇼" to "Zimbabwe")
)

private fun countryFlag(country: String): String {
    val key = normalizeName(country)
    return countryData[key]?.first ?: "🌍"
}

private fun countryHungarian(country: String): String {
    val key = normalizeName(country)
    return countryData[key]?.second ?: country.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
}

private fun leagueHungarian(league: String): String {
    var cleaned = league.trim()
    // Remove country prefix like "England: " or "Africa: "
    val colonIndex = cleaned.indexOf(':')
    if (colonIndex > 0 && colonIndex < 30) {
        cleaned = cleaned.substring(colonIndex + 1).trim()
    }

    val key = normalizeName(cleaned)
    return when (key) {
        "premier league" -> "Premier League"
        "championship" -> "Championship"
        "league one" -> "League One"
        "league two" -> "League Two"
        "national league" -> "National League"
        "fa cup" -> "Angol FA-kupa"
        "efl cup", "carabao cup" -> "Angol Ligakupa"
        "la liga", "laliga" -> "La Liga"
        "segunda division", "segunda división" -> "Spanyol másodosztály"
        "copa del rey" -> "Spanyol Király-kupa"
        "serie a" -> "Serie A"
        "serie b" -> "Serie B"
        "coppa italia" -> "Olasz Kupa"
        "bundesliga" -> "Bundesliga"
        "2 bundesliga", "2. bundesliga" -> "2. Bundesliga"
        "dfb pokal" -> "Német Kupa"
        "ligue 1" -> "Ligue 1"
        "ligue 2" -> "Ligue 2"
        "coupe de france" -> "Francia Kupa"
        "eredivisie" -> "Eredivisie"
        "primeira liga", "liga portugal" -> "Portugál Liga"
        "super lig" -> "Török Szuperliga"
        "champions league", "uefa champions league", "caf champions league" -> "Bajnokok Ligája"
        "europa league", "uefa europa league" -> "Európa-liga"
        "conference league", "uefa conference league" -> "Konferencia-liga"
        "uefa nations league" -> "Nemzetek Ligája"
        "world cup" -> "Világbajnokság"
        "european championship", "euro" -> "Európa-bajnokság"
        "mls" -> "Amerikai Liga (MLS)"
        "nb i", "otp bank liga" -> "Fizz Liga"
        "a-league" -> "A-League"
        "jupiler pro league" -> "Jupiler Pro League"
        "challenger pro league" -> "Challenger Pro League"
        "vysshaya liga" -> "Felső Liga"
        "premier league 2" -> "Premier League 2"
        else -> cleaned
    }
}

@Composable
fun FlashscoreStyleMatchesScreen(
    apiKey: String,
    dayOffset: Int,
    onSelectOffset: (Int) -> Unit,
    leagues: List<LeagueGroup>,
    onlyLive: Boolean,
    onToggleLive: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onOpenStats: (LeagueGroup, SoccerMatch) -> Unit
) {
    val offsetOptions = listOf(-2, -1, 0, 1, 2, 3)

    val sortedLeagues = remember(leagues) {
        val collator = Collator.getInstance(Locale("hu", "HU"))
        leagues.sortedWith(
            compareBy<LeagueGroup> { countryHungarian(it.country) }
                .thenBy { leagueHungarian(it.name) }
                .let { comparator ->
                    Comparator { a, b ->
                        val countryCompare = collator.compare(
                            countryHungarian(a.country),
                            countryHungarian(b.country)
                        )
                        if (countryCompare != 0) {
                            countryCompare
                        } else {
                            collator.compare(
                                leagueHungarian(a.name),
                                leagueHungarian(b.name)
                            )
                        }
                    }
                }
        )
    }

    val visibleLeagues = remember(sortedLeagues, onlyLive) {
        sortedLeagues.mapNotNull { league ->
            val matches = (league.match ?: emptyList()).filter { match ->
                if (!onlyLive) {
                    true
                } else {
                    match.status !in listOf(
                        "FT", "NS", "PST", "CANC", "ABD", "AWD", "WO"
                    )
                }
            }

            if (matches.isNotEmpty()) league to matches else null
        }
    }

    val leagueKeys = remember(visibleLeagues) {
        visibleLeagues.mapIndexed { index, (league, _) ->
            val base = league.id.ifBlank { "${league.country}_${league.name}" }
            "league_${index}_$base"
        }
    }

    var expandedLeagues by remember {
        mutableStateOf<Set<String>>(emptySet())
    }

    LaunchedEffect(leagueKeys) {
        expandedLeagues = leagueKeys.toSet()
    }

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
                    if (onlyLive) {
                        "Jelenleg nincs élő mérkőzés."
                    } else {
                        "Nincs megjeleníthető mérkőzés erre a napra."
                    },
                    color = appMuted(),
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                visibleLeagues.forEachIndexed { index, (league, matches) ->
                    val key = leagueKeys.getOrElse(index) {
                        "league_${index}_${league.id.ifBlank { "${league.country}_${league.name}" }}"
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
                                countryFlag(league.country),
                                style = MaterialTheme.typography.titleMedium
                            )

                            Spacer(modifier = Modifier.width(8.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    countryHungarian(league.country),
                                    color = appMuted(),
                                    style = MaterialTheme.typography.labelSmall
                                )

                                Text(
                                    leagueHungarian(league.name),
                                    color = appText(),
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }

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
                                "${key}_match_${match.mainId.ifBlank { matchIndex.toString() }}_$matchIndex"
                            }
                        ) { _, match ->
                            FlashscoreMatchRow(
                                match = match,
                                apiKey = apiKey,
                                onOpenStats = {
                                    onOpenStats(league, match)
                                }
                            )
                        }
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
    onOpenStats: () -> Unit
) {
    val isFinished = match.status == "FT"
    val isNotStarted = match.status == "NS" || match.status.isBlank()
    val isLive = !isFinished && !isNotStarted

    val statusColor = when {
        isLive -> AccentGreen
        isFinished -> appMuted()
        else -> AccentCyan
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
                            match.time,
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
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Text(
                            text = if (isNotStarted) "-" else match.home.goals,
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
    var detail by remember {
        mutableStateOf<MatchStatsDetail?>(null)
    }

    LaunchedEffect(selected) {
        try {
            isLoading = true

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
        } finally {
            isLoading = false
        }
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
                    leagueHungarian(selected.leagueName),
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
                        text = "Státusz: ${selected.match.status.ifBlank { "-" }} • ${selected.match.date} ${selected.match.time}",
                        color = AccentGreen,
                        style = MaterialTheme.typography.labelLarge
                    )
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
                                typeLower.isNotBlank() && playerText.isBlank() -> typeLower.replaceFirstChar { it.titlecase() }
                                else -> ""
                            }

                            val display = buildString {
                                append("$icon $minText' [$teamLabel]")
                                if (playerText.isNotBlank()) append(" $playerText")
                                if (typeLabel.isNotBlank() && !playerText.contains(typeLabel, true)) append(" ($typeLabel)")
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

                        StatComparisonRow(
                            "xG",
                            homeStats?.expectedGoals?.total ?: "-",
                            awayStats?.expectedGoals?.total ?: "-"
                        )

                        StatComparisonRow(
                            "Lövések",
                            homeStats?.shots?.total ?: "-",
                            awayStats?.shots?.total ?: "-"
                        )

                        StatComparisonRow(
                            "Kapura lövés",
                            homeStats?.shots?.ongoal ?: "-",
                            awayStats?.shots?.ongoal ?: "-"
                        )

                        StatComparisonRow(
                            "Szögletek",
                            homeStats?.corners?.total ?: "-",
                            awayStats?.corners?.total ?: "-"
                        )

                        StatComparisonRow(
                            "Sárga lapok",
                            homeStats?.yellowcards?.total ?: "-",
                            awayStats?.yellowcards?.total ?: "-"
                        )

                        StatComparisonRow(
                            "Piros lapok",
                            homeStats?.redcards?.total ?: "-",
                            awayStats?.redcards?.total ?: "-"
                        )

                        StatComparisonRow(
                            "Szabálytalanságok",
                            homeStats?.fouls?.total ?: "-",
                            awayStats?.fouls?.total ?: "-"
                        )
                    }
                }
            }
        } else if (matchEvents.isEmpty()) {
            item {
                Text(
                    "Ehhez a mérkőzéshez jelenleg nem érhető el részletes statisztika.",
                    color = appMuted(),
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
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
fun BetsHistoryScreen(bets: List<UserBet>) {
    if (bets.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(appBackground()),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "Még nincs megtett tipp a szelvényeden.",
                color = appMuted()
            )
        }
    } else {
        LazyColumn(
            modifier = Modifier.background(appBackground()),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(
                bets,
                key = { index, _ -> "bet_$index" }
            ) { _, bet ->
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
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            bet.matchName,
                            fontWeight = FontWeight.Bold,
                            color = appText()
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            "Tipp: ${bet.pick} • Szorzó: ${String.format("%.2f", bet.odd)}",
                            color = AccentGold
                        )

                        Text(
                            "Tét: ${bet.stake} pt → Várható: ${(bet.stake * bet.odd).toInt()} pt",
                            color = AccentGreen,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

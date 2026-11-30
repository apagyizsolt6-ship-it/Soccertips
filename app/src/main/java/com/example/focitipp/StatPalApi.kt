package com.example.focitipp

import android.content.Context
import com.google.gson.GsonBuilder
import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.annotations.SerializedName
import com.google.gson.reflect.TypeToken
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.lang.reflect.Type

// ============================================================
// API KEY STORAGE
// ============================================================

object ApiKeyStorage {

    private const val PREFS_NAME = "soccertips_prefs"
    private const val KEY_API = "statpal_api_key"

    fun getApiKey(context: Context): String {
        return context.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        ).getString(KEY_API, "") ?: ""
    }

    fun saveApiKey(context: Context, key: String) {
        context.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        ).edit()
            .putString(KEY_API, key.trim())
            .apply()
    }
}

// ============================================================
// UNIVERSAL LIST DESERIALIZER
// Supports:
// - JSON array
// - Single JSON object
// - null
// - Missing/invalid values
// ============================================================

private inline fun <reified T> anyListDeserializer(): JsonDeserializer<List<T>> {

    return JsonDeserializer { json: JsonElement?,
                              _: Type?,
                              context: JsonDeserializationContext? ->

        if (json == null || json.isJsonNull || context == null) {
            return@JsonDeserializer emptyList<T>()
        }

        when {

            json.isJsonArray -> {
                json.asJsonArray.mapNotNull { item ->

                    if (item == null || item.isJsonNull) {
                        null
                    } else {
                        context.deserialize<T>(
                            item,
                            T::class.java
                        )
                    }
                }
            }

            json.isJsonObject -> {
                val single = context.deserialize<T>(
                    json,
                    T::class.java
                )

                if (single != null) {
                    listOf(single)
                } else {
                    emptyList()
                }
            }

            else -> emptyList()
        }
    }
}


// ============================================================
// ODDS MARKET DESERIALIZER
// Handles bookmaker as object OR array
// ============================================================
private class BookmakerDeserializer : JsonDeserializer<Bookmaker> {
    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): Bookmaker {
        if (json == null || !json.isJsonObject || context == null) return Bookmaker()
        val obj = json.asJsonObject
        val odds = mutableListOf<OddItem>()
        val oddElement = obj.get("odd")
        when {
            oddElement == null || oddElement.isJsonNull -> {}
            oddElement.isJsonArray -> {
                oddElement.asJsonArray.forEach { item ->
                    if (item != null && item.isJsonObject) {
                        try {
                            val o = context.deserialize<OddItem>(item, OddItem::class.java)
                            if (o != null) odds.add(o)
                        } catch (_: Exception) {}
                    }
                }
            }
            oddElement.isJsonObject -> {
                try {
                    val o = context.deserialize<OddItem>(oddElement, OddItem::class.java)
                    if (o != null) odds.add(o)
                } catch (_: Exception) {}
            }
        }
        return Bookmaker(odd = odds)
    }
}

private class OddsMarketDeserializer : JsonDeserializer<OddsMarket> {
    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): OddsMarket {
        if (json == null || !json.isJsonObject || context == null) {
            return OddsMarket()
        }
        val obj = json.asJsonObject
        val name = obj.get("name")?.asString ?: ""

        val bookmakers = mutableListOf<Bookmaker>()
        val bmElement = obj.get("bookmaker")
        when {
            bmElement == null || bmElement.isJsonNull -> {}
            bmElement.isJsonArray -> {
                bmElement.asJsonArray.forEach { item ->
                    if (item != null && item.isJsonObject) {
                        try {
                            val bm = context.deserialize<Bookmaker>(item, Bookmaker::class.java)
                            if (bm != null) bookmakers.add(bm)
                        } catch (_: Exception) {}
                    }
                }
            }
            bmElement.isJsonObject -> {
                try {
                    val bm = context.deserialize<Bookmaker>(bmElement, Bookmaker::class.java)
                    if (bm != null) bookmakers.add(bm)
                } catch (_: Exception) {}
            }
        }
        return OddsMarket(name = name, bookmaker = bookmakers)
    }
}

// ============================================================
// LEAGUE GROUP DESERIALIZER
//
// FIX:
// StatPal may return:
//
// "match": [ { ... }, { ... } ]
//
// OR:
//
// "match": { ... }
//
// This converts both formats into List<SoccerMatch>.
// ============================================================

private class LeagueGroupDeserializer :
    JsonDeserializer<LeagueGroup> {

    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): LeagueGroup {

        if (json == null ||
            !json.isJsonObject ||
            context == null
        ) {
            return LeagueGroup()
        }

        val obj = json.asJsonObject

        val matches = mutableListOf<SoccerMatch>()

        val matchElement = obj.get("match")

        when {

            matchElement == null || matchElement.isJsonNull -> {
                // No matches
            }

            matchElement.isJsonArray -> {

                matchElement.asJsonArray.forEach { item ->

                    if (item != null && !item.isJsonNull) {

                        try {
                            val match =
                                context.deserialize<SoccerMatch>(
                                    item,
                                    SoccerMatch::class.java
                                )

                            if (match != null) {
                                matches.add(match)
                            }

                        } catch (_: Exception) {
                            // Skip invalid match without breaking league
                        }
                    }
                }
            }

            matchElement.isJsonObject -> {

                try {
                    val match =
                        context.deserialize<SoccerMatch>(
                            matchElement,
                            SoccerMatch::class.java
                        )

                    if (match != null) {
                        matches.add(match)
                    }

                } catch (_: Exception) {
                    // Skip invalid single match
                }
            }

            else -> {
                // Unexpected format - return empty match list
            }
        }

        return LeagueGroup(
            id = obj.get("id")
                ?.takeIf { it.isJsonPrimitive }
                ?.asString
                ?: "",

            country = obj.get("country")
                ?.takeIf { it.isJsonPrimitive }
                ?.asString
                ?: "",

            name = obj.get("name")
                ?.takeIf { it.isJsonPrimitive }
                ?.asString
                ?: "",

            match = matches
        )
    }
}

// ============================================================
// DAILY MATCHES DESERIALIZER
// ============================================================

private class DailyMatchesDeserializer :
    JsonDeserializer<DailyMatchesResponse> {

    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): DailyMatchesResponse {

        if (json == null ||
            !json.isJsonObject ||
            context == null
        ) {
            return DailyMatchesResponse()
        }

        val obj = json.asJsonObject

        val key = obj.keySet()
            .firstOrNull { it.startsWith("matches_") }

        val data = key
            ?.let { obj.get(it) }
            ?.takeIf { it.isJsonObject }
            ?.let {
                context.deserialize<LiveMatchesData>(
                    it,
                    LiveMatchesData::class.java
                )
            }

        return DailyMatchesResponse(
            data = data
        )
    }
}

// ============================================================
// STATPAL API
// ============================================================

interface StatPalApi {

    @GET("v2/soccer/matches/live")
    suspend fun getLiveMatches(
        @Query("access_key") key: String
    ): LiveMatchesResponse

    @GET("v2/soccer/matches/daily")
    suspend fun getDailyMatches(
        @Query("offset") offset: Int,
        @Query("access_key") key: String
    ): DailyMatchesResponse

    @GET("v2/soccer/leagues/{leagueId}/odds/prematch")
    suspend fun getPrematchOdds(
        @Path("leagueId") leagueId: String,
        @Query("access_key") key: String
    ): PrematchOddsResponse

    @GET("v2/soccer/leagues/{leagueId}/matches/stats")
    suspend fun getLeagueMatchStats(
        @Path("leagueId") leagueId: String,
        @Query("date") date: String? = null,
        @Query("access_key") key: String
    ): MatchStatsResponse

    @GET("user-request-count")
    suspend fun getRequestCount(
        @Query("access_key") key: String
    ): RequestCountResponse
}

// ============================================================
// STATPAL SERVICE
// ============================================================

object StatPalService {

    private const val BASE_URL =
        "https://statpal.io/api/"

    fun buildTeamImageUrl(
        teamId: String,
        apiKey: String
    ): String {

        return "${BASE_URL}v2/soccer/images" +
                "?type=team" +
                "&id=${teamId.trim()}" +
                "&access_key=${apiKey.trim()}"
    }

    fun create(): StatPalApi {

        val gson = GsonBuilder()

            .registerTypeAdapter(
                DailyMatchesResponse::class.java,
                DailyMatchesDeserializer()
            )

            // FIX: Handle LeagueGroup.match as object or array
            .registerTypeAdapter(
                LeagueGroup::class.java,
                LeagueGroupDeserializer()
            )

            .registerTypeAdapter(
                object : TypeToken<List<LeagueGroup>>() {}.type,
                anyListDeserializer<LeagueGroup>()
            )

            .registerTypeAdapter(
                object : TypeToken<List<SoccerMatch>>() {}.type,
                anyListDeserializer<SoccerMatch>()
            )

            .registerTypeAdapter(
                object : TypeToken<List<MatchEventItem>>() {}.type,
                anyListDeserializer<MatchEventItem>()
            )

            .registerTypeAdapter(
                object : TypeToken<List<OddsMatch>>() {}.type,
                anyListDeserializer<OddsMatch>()
            )

            .registerTypeAdapter(
                OddsMarket::class.java,
                OddsMarketDeserializer()
            )
            .registerTypeAdapter(
                object : TypeToken<List<OddsMarket>>() {}.type,
                anyListDeserializer<OddsMarket>()
            )

            .registerTypeAdapter(
                Bookmaker::class.java,
                BookmakerDeserializer()
            )
            .registerTypeAdapter(
                object : TypeToken<List<Bookmaker>>() {}.type,
                anyListDeserializer<Bookmaker>()
            )

            .registerTypeAdapter(
                object : TypeToken<List<OddItem>>() {}.type,
                anyListDeserializer<OddItem>()
            )

            .registerTypeAdapter(
                object : TypeToken<List<MatchStatsDetail>>() {}.type,
                anyListDeserializer<MatchStatsDetail>()
            )

            .create()

        return Retrofit.Builder()
            .baseUrl(BASE_URL)
            .addConverterFactory(
                GsonConverterFactory.create(gson)
            )
            .build()
            .create(StatPalApi::class.java)
    }
}

// ============================================================
// REQUEST COUNT
// ============================================================

data class RequestCountResponse(

    @SerializedName("access_key")
    val accessKey: String? = null,

    @SerializedName("current_date")
    val currentDate: String? = null,

    @SerializedName("request_count")
    val requestCount: Int? = null
)

// ============================================================
// LIVE MATCHES
// ============================================================

data class LiveMatchesResponse(

    @SerializedName("live_matches")
    val liveMatches: LiveMatchesData? = null
)

data class DailyMatchesResponse(
    val data: LiveMatchesData? = null
)

data class LiveMatchesData(
    val league: List<LeagueGroup>? = emptyList()
)

// ============================================================
// LEAGUE
// ============================================================

data class LeagueGroup(

    val id: String = "",

    val country: String = "",

    val name: String = "",

    val match: List<SoccerMatch>? = emptyList()
)

// ============================================================
// SOCCER MATCH
// ============================================================

data class SoccerMatch(

    @SerializedName("main_id")
    val mainId: String = "",

    val status: String = "",

    val date: String = "",

    val time: String = "",

    val home: TeamSide = TeamSide(),

    val away: TeamSide = TeamSide(),

    val events: MatchEventsWrapper? = null
)

// ============================================================
// MATCH EVENTS
// ============================================================

data class MatchEventsWrapper(
    val event: List<MatchEventItem>? = emptyList()
)

data class MatchEventItem(

    val id: String = "",

    val type: String = "",

    val team: String = "",

    val minute: String = "",

    @SerializedName("extra_min")
    val extraMin: String? = null,

    val player: String? = null,

    @SerializedName("assist_player")
    val assistPlayer: String? = null,

    val result: String? = null
)

// ============================================================
// TEAM
// ============================================================

data class TeamSide(

    val id: String = "",

    val name: String = "",

    val goals: String = "0"
)

// ============================================================
// PREMATCH ODDS
// ============================================================

data class PrematchOddsResponse(

    @SerializedName("prematch_odds")
    val prematchOdds: PrematchOddsData? = null
)

data class PrematchOddsData(
    val league: OddsLeague? = null
)

data class OddsLeague(
    val match: List<OddsMatch>? = emptyList()
)

data class OddsMatch(

    @SerializedName("main_id")
    val mainId: String = "",

    val odds: List<OddsMarket>? = emptyList()
)

data class OddsMarket(

    val name: String = "",

    val bookmaker: List<Bookmaker>? = emptyList()
)

data class Bookmaker(
    val odd: List<OddItem>? = emptyList()
)

data class OddItem(

    val name: String = "",

    val value: String = ""
)

// ============================================================
// MATCH STATISTICS
// ============================================================

data class MatchStatsResponse(

    @SerializedName("match-stats")
    val matchStats: MatchStatsContainer? = null
)

data class MatchStatsContainer(
    val tournament: MatchStatsTournament? = null
)

data class MatchStatsTournament(

    val id: String = "",

    val name: String = "",

    val matches: List<MatchStatsDetail>? = emptyList()
)

data class MatchStatsDetail(

    @SerializedName("main_id")
    val mainId: String = "",

    val date: String = "",

    val time: String = "",

    val status: String = "",

    val home: TeamSide = TeamSide(),

    val away: TeamSide = TeamSide(),

    @SerializedName("team_stats")
    val teamStats: TeamStatsPair? = null
)

// ============================================================
// TEAM STATISTICS
// ============================================================

data class TeamStatsPair(

    val home: SideStatMetrics? = null,

    val away: SideStatMetrics? = null
)

data class SideStatMetrics(

    val corners: StatTotalValue? = null,

    @SerializedName("expected_goals")
    val expectedGoals: StatTotalValue? = null,

    val fouls: StatTotalValue? = null,

    val shots: ShotsStatValue? = null,

    val yellowcards: StatTotalValue? = null,

    val redcards: StatTotalValue? = null
)

data class StatTotalValue(
    val total: String? = null
)

data class ShotsStatValue(

    val total: String? = null,

    val ongoal: String? = null
)

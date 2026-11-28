package com.example.focitipp

import android.content.Context
import com.google.gson.GsonBuilder
import com.google.gson.JsonDeserializationContext
import com.google.gson.JsonDeserializer
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.annotations.SerializedName
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query
import java.lang.reflect.Type

// ==================== API Key Storage ====================

object ApiKeyStorage {
    private const val PREFS_NAME = "soccertips_prefs"
    private const val KEY_API = "statpal_api_key"

    fun getApiKey(context: Context): String {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_API, "") ?: ""
    }

    fun saveApiKey(context: Context, key: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_API, key.trim())
            .apply()
    }
}

// ==================== Rock-Solid Deserializers ====================

private inline fun <reified T> deserializeElementList(
    element: JsonElement?,
    context: JsonDeserializationContext
): List<T> {
    if (element == null || element.isJsonNull) return emptyList()
    return when {
        element.isJsonArray -> {
            element.asJsonArray.mapNotNull { item ->
                if (item == null || item.isJsonNull) null
                else context.deserialize<T>(item, T::class.java)
            }
        }
        element.isJsonObject -> {
            val single: T? = context.deserialize(element, T::class.java)
            if (single != null) listOf(single) else emptyList()
        }
        else -> emptyList()
    }
}

private fun JsonObject.str(key: String, default: String = ""): String {
    val el = get(key) ?: return default
    if (el.isJsonNull || el.isJsonObject || el.isJsonArray) return default
    return try {
        el.asString ?: default
    } catch (_: Exception) {
        default
    }
}

private class LiveMatchesDataDeserializer : JsonDeserializer<LiveMatchesData> {
    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): LiveMatchesData {
        if (json == null || !json.isJsonObject || context == null) {
            return LiveMatchesData(league = emptyList())
        }
        val leagues = deserializeElementList<LeagueGroup>(json.asJsonObject.get("league"), context)
        return LiveMatchesData(league = leagues)
    }
}

private class LeagueGroupDeserializer : JsonDeserializer<LeagueGroup> {
    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): LeagueGroup {
        if (json == null || !json.isJsonObject || context == null) {
            return LeagueGroup()
        }
        val obj = json.asJsonObject
        return LeagueGroup(
            id = obj.str("id"),
            country = obj.str("country"),
            name = obj.str("name"),
            match = deserializeElementList<SoccerMatch>(obj.get("match"), context)
        )
    }
}

private class SoccerMatchDeserializer : JsonDeserializer<SoccerMatch> {
    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): SoccerMatch {
        if (json == null || !json.isJsonObject || context == null) {
            return SoccerMatch()
        }
        val obj = json.asJsonObject
        val homeTeam = obj.get("home")?.takeIf { it.isJsonObject }
            ?.let { context.deserialize<TeamSide>(it, TeamSide::class.java) } ?: TeamSide()
        val awayTeam = obj.get("away")?.takeIf { it.isJsonObject }
            ?.let { context.deserialize<TeamSide>(it, TeamSide::class.java) } ?: TeamSide()
        val eventsWrapper = obj.get("events")?.takeIf { it.isJsonObject }?.asJsonObject
            ?.let { evObj ->
                MatchEventsWrapper(
                    event = deserializeElementList<MatchEventItem>(evObj.get("event"), context)
                )
            }

        return SoccerMatch(
            mainId = obj.str("main_id"),
            status = obj.str("status"),
            date = obj.str("date"),
            time = obj.str("time"),
            home = homeTeam,
            away = awayTeam,
            events = eventsWrapper
        )
    }
}

private class TeamSideDeserializer : JsonDeserializer<TeamSide> {
    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): TeamSide {
        if (json == null || !json.isJsonObject) return TeamSide()
        val obj = json.asJsonObject
        return TeamSide(
            id = obj.str("id"),
            name = obj.str("name"),
            goals = obj.str("goals", "0")
        )
    }
}

private class OddsLeagueDeserializer : JsonDeserializer<OddsLeague> {
    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): OddsLeague {
        if (json == null || !json.isJsonObject || context == null) {
            return OddsLeague(match = emptyList())
        }
        val matches = deserializeElementList<OddsMatch>(json.asJsonObject.get("match"), context)
        return OddsLeague(match = matches)
    }
}

private class OddsMatchDeserializer : JsonDeserializer<OddsMatch> {
    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): OddsMatch {
        if (json == null || !json.isJsonObject || context == null) return OddsMatch()
        val obj = json.asJsonObject
        return OddsMatch(
            mainId = obj.str("main_id"),
            odds = deserializeElementList<OddsMarket>(obj.get("odds"), context)
        )
    }
}

private class OddsMarketDeserializer : JsonDeserializer<OddsMarket> {
    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): OddsMarket {
        if (json == null || !json.isJsonObject || context == null) return OddsMarket()
        val obj = json.asJsonObject
        return OddsMarket(
            name = obj.str("name"),
            bookmaker = deserializeElementList<Bookmaker>(obj.get("bookmaker"), context)
        )
    }
}

private class BookmakerDeserializer : JsonDeserializer<Bookmaker> {
    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): Bookmaker {
        if (json == null || !json.isJsonObject || context == null) return Bookmaker()
        val obj = json.asJsonObject
        return Bookmaker(
            odd = deserializeElementList<OddItem>(obj.get("odd"), context)
        )
    }
}

private class MatchStatsTournamentDeserializer : JsonDeserializer<MatchStatsTournament> {
    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): MatchStatsTournament {
        if (json == null || !json.isJsonObject || context == null) {
            return MatchStatsTournament()
        }
        val obj = json.asJsonObject
        return MatchStatsTournament(
            id = obj.str("id"),
            name = obj.str("name"),
            matches = deserializeElementList<MatchStatsDetail>(obj.get("matches"), context)
        )
    }
}

private class SideEventSummaryDeserializer : JsonDeserializer<SideEventSummary> {
    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): SideEventSummary {
        if (json == null || !json.isJsonObject || context == null) {
            return SideEventSummary()
        }
        val obj = json.asJsonObject
        val goals = deserializeElementList<EventGoal>(obj.get("goals"), context)
        val yellowWrapper = obj.get("yellowcards")?.takeIf { it.isJsonObject }?.asJsonObject
            ?.let { yObj ->
                CardEventWrapper(
                    event = deserializeElementList<CardEventDetail>(yObj.get("event"), context)
                )
            }
        return SideEventSummary(
            goals = goals,
            yellowcards = yellowWrapper,
            redcards = obj.get("redcards")
        )
    }
}

private class DailyMatchesResponseDeserializer : JsonDeserializer<DailyMatchesResponse> {
    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): DailyMatchesResponse {
        if (json == null || !json.isJsonObject || context == null) {
            return DailyMatchesResponse(data = null)
        }
        val rootObj = json.asJsonObject
        val matchesEntryKey = rootObj.keySet().firstOrNull { it.startsWith("matches_") }
        val dataElement = matchesEntryKey?.let { rootObj.get(it) }
        val parsedData: LiveMatchesData? = if (dataElement != null && dataElement.isJsonObject) {
            context.deserialize(dataElement, LiveMatchesData::class.java)
        } else {
            null
        }
        return DailyMatchesResponse(data = parsedData)
    }
}

// ==================== Retrofit Service ====================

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

object StatPalService {
    private const val BASE_URL = "https://statpal.io/api/"

    fun buildTeamImageUrl(teamId: String, apiKey: String): String {
        return "${BASE_URL}v2/soccer/images?type=team&id=${teamId.trim()}&access_key=${apiKey.trim()}"
    }

    fun create(): StatPalApi {
        val gson = GsonBuilder()
            .registerTypeAdapter(DailyMatchesResponse::class.java, DailyMatchesResponseDeserializer())
            .registerTypeAdapter(LiveMatchesData::class.java, LiveMatchesDataDeserializer())
            .registerTypeAdapter(LeagueGroup::class.java, LeagueGroupDeserializer())
            .registerTypeAdapter(SoccerMatch::class.java, SoccerMatchDeserializer())
            .registerTypeAdapter(TeamSide::class.java, TeamSideDeserializer())
            .registerTypeAdapter(OddsLeague::class.java, OddsLeagueDeserializer())
            .registerTypeAdapter(OddsMatch::class.java, OddsMatchDeserializer())
            .registerTypeAdapter(OddsMarket::class.java, OddsMarketDeserializer())
            .registerTypeAdapter(Bookmaker::class.java, BookmakerDeserializer())
            .registerTypeAdapter(MatchStatsTournament::class.java, MatchStatsTournamentDeserializer())
            .registerTypeAdapter(SideEventSummary::class.java, SideEventSummaryDeserializer())
            .create()

        return Retrofit.Builder()
            .baseUrl(BASE_URL)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
            .create(StatPalApi::class.java)
    }
}

// ==================== Request Count Model ====================

data class RequestCountResponse(
    @SerializedName("access_key") val accessKey: String? = null,
    @SerializedName("current_date") val currentDate: String? = null,
    @SerializedName("request_count") val requestCount: Int? = null
)

// ==================== Live & Daily Matches Models ====================

data class LiveMatchesResponse(
    @SerializedName("live_matches") val liveMatches: LiveMatchesData? = null
)

data class DailyMatchesResponse(
    val data: LiveMatchesData? = null
)

data class LiveMatchesData(
    val league: List<LeagueGroup>? = emptyList()
)

data class LeagueGroup(
    val id: String = "",
    val country: String = "",
    val name: String = "",
    val match: List<SoccerMatch>? = emptyList()
)

data class SoccerMatch(
    @SerializedName("main_id") val mainId: String = "",
    val status: String = "",
    val date: String = "",
    val time: String = "",
    val home: TeamSide = TeamSide(),
    val away: TeamSide = TeamSide(),
    val events: MatchEventsWrapper? = null
)

data class MatchEventsWrapper(
    val event: List<MatchEventItem>? = emptyList()
)

data class MatchEventItem(
    val id: String = "",
    val type: String = "",
    val team: String = "",
    val minute: String = "",
    @SerializedName("extra_min") val extraMin: String? = null,
    val player: String? = null,
    @SerializedName("assist_player") val assistPlayer: String? = null,
    val result: String? = null
)

data class TeamSide(
    val id: String = "",
    val name: String = "",
    val goals: String = "0"
)

// ==================== Prematch Odds Models ====================

data class PrematchOddsResponse(
    @SerializedName("prematch_odds") val prematchOdds: PrematchOddsData? = null
)

data class PrematchOddsData(
    val league: OddsLeague? = null
)

data class OddsLeague(
    val match: List<OddsMatch>? = emptyList()
)

data class OddsMatch(
    @SerializedName("main_id") val mainId: String = "",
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

// ==================== Match Stats / Goals & Cards Models ====================

data class MatchStatsResponse(
    @SerializedName("match-stats") val matchStats: MatchStatsContainer? = null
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
    @SerializedName("main_id") val mainId: String = "",
    val date: String = "",
    val time: String = "",
    val status: String = "",
    val home: TeamSide = TeamSide(),
    val away: TeamSide = TeamSide(),
    @SerializedName("team_stats") val teamStats: TeamStatsPair? = null,
    @SerializedName("event_summary") val eventSummary: EventSummaryPair? = null
)

data class TeamStatsPair(
    val home: SideStatMetrics? = null,
    val away: SideStatMetrics? = null
)

data class SideStatMetrics(
    val corners: StatTotalValue? = null,
    @SerializedName("expected_goals") val expectedGoals: StatTotalValue? = null,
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

data class EventSummaryPair(
    val home: SideEventSummary? = null,
    val away: SideEventSummary? = null
)

data class SideEventSummary(
    val goals: List<EventGoal>? = emptyList(),
    val yellowcards: CardEventWrapper? = null,
    val redcards: Any? = null
)

data class CardEventWrapper(
    val event: List<CardEventDetail>? = emptyList()
)

data class EventGoal(
    val minute: String = "",
    @SerializedName("extra_min") val extraMin: String? = null,
    @SerializedName("player_name") val playerName: String = "",
    val penalty: String? = null,
    @SerializedName("own_goal") val ownGoal: String? = null
)

data class CardEventDetail(
    val minute: String = "",
    @SerializedName("extra_min") val extraMin: String? = null,
    @SerializedName("player_name") val playerName: String = "",
    val comment: String? = null
)

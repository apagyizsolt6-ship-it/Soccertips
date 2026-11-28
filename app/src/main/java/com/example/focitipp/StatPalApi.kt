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

// ==================== Flexible Deserializers ====================

private fun <T> parseObjectOrArrayList(
    json: JsonElement?,
    context: JsonDeserializationContext?,
    itemType: Type
): List<T> {
    if (json == null || json.isJsonNull || context == null) {
        return emptyList()
    }
    return when {
        json.isJsonArray -> {
            json.asJsonArray.mapNotNull { element ->
                if (element == null || element.isJsonNull) null
                else context.deserialize<T>(element, itemType)
            }
        }
        json.isJsonObject -> {
            val single: T? = context.deserialize(json, itemType)
            if (single != null) listOf(single) else emptyList()
        }
        else -> emptyList()
    }
}

private class LeagueGroupListDeserializer : JsonDeserializer<List<LeagueGroup>> {
    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): List<LeagueGroup> = parseObjectOrArrayList(json, context, LeagueGroup::class.java)
}

private class SoccerMatchListDeserializer : JsonDeserializer<List<SoccerMatch>> {
    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): List<SoccerMatch> = parseObjectOrArrayList(json, context, SoccerMatch::class.java)
}

private class OddsMatchListDeserializer : JsonDeserializer<List<OddsMatch>> {
    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): List<OddsMatch> = parseObjectOrArrayList(json, context, OddsMatch::class.java)
}

private class OddsMarketListDeserializer : JsonDeserializer<List<OddsMarket>> {
    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): List<OddsMarket> = parseObjectOrArrayList(json, context, OddsMarket::class.java)
}

private class BookmakerListDeserializer : JsonDeserializer<List<Bookmaker>> {
    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): List<Bookmaker> = parseObjectOrArrayList(json, context, Bookmaker::class.java)
}

private class OddItemListDeserializer : JsonDeserializer<List<OddItem>> {
    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): List<OddItem> = parseObjectOrArrayList(json, context, OddItem::class.java)
}

private class MatchStatsDetailListDeserializer : JsonDeserializer<List<MatchStatsDetail>> {
    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): List<MatchStatsDetail> = parseObjectOrArrayList(json, context, MatchStatsDetail::class.java)
}

private class EventGoalListDeserializer : JsonDeserializer<List<EventGoal>> {
    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): List<EventGoal> = parseObjectOrArrayList(json, context, EventGoal::class.java)
}

private class YellowCardEventListDeserializer : JsonDeserializer<List<CardEventDetail>> {
    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): List<CardEventDetail> = parseObjectOrArrayList(json, context, CardEventDetail::class.java)
}

/**
 * A /soccer/matches/daily végpont `matches_DD_MM_YYYY` kulcsát automatikusan LiveMatchesData-ra alakítja.
 */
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
            .registerTypeAdapter(
                DailyMatchesResponse::class.java,
                DailyMatchesResponseDeserializer()
            )
            .registerTypeAdapter(
                object : TypeToken<List<LeagueGroup>>() {}.type,
                LeagueGroupListDeserializer()
            )
            .registerTypeAdapter(
                object : TypeToken<List<SoccerMatch>>() {}.type,
                SoccerMatchListDeserializer()
            )
            .registerTypeAdapter(
                object : TypeToken<List<OddsMatch>>() {}.type,
                OddsMatchListDeserializer()
            )
            .registerTypeAdapter(
                object : TypeToken<List<OddsMarket>>() {}.type,
                OddsMarketListDeserializer()
            )
            .registerTypeAdapter(
                object : TypeToken<List<Bookmaker>>() {}.type,
                BookmakerListDeserializer()
            )
            .registerTypeAdapter(
                object : TypeToken<List<OddItem>>() {}.type,
                OddItemListDeserializer()
            )
            .registerTypeAdapter(
                object : TypeToken<List<MatchStatsDetail>>() {}.type,
                MatchStatsDetailListDeserializer()
            )
            .registerTypeAdapter(
                object : TypeToken<List<EventGoal>>() {}.type,
                EventGoalListDeserializer()
            )
            .registerTypeAdapter(
                object : TypeToken<List<CardEventDetail>>() {}.type,
                YellowCardEventListDeserializer()
            )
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
    val away: TeamSide = TeamSide()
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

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

private inline fun <reified T> anyListDeserializer(): JsonDeserializer<List<T>> {
    return JsonDeserializer { json: JsonElement?, _: Type?, ctx: JsonDeserializationContext? ->
        if (json == null || json.isJsonNull || ctx == null) return@JsonDeserializer emptyList()
        when {
            json.isJsonArray -> json.asJsonArray.mapNotNull { item ->
                if (item == null || item.isJsonNull) null else ctx.deserialize<T>(item, T::class.java)
            }
            json.isJsonObject -> {
                val single: T? = ctx.deserialize(json, T::class.java)
                if (single != null) listOf(single) else emptyList()
            }
            else -> emptyList()
        }
    }
}

private class DailyMatchesDeserializer : JsonDeserializer<DailyMatchesResponse> {
    override fun deserialize(
        json: JsonElement?,
        typeOfT: Type?,
        context: JsonDeserializationContext?
    ): DailyMatchesResponse {
        if (json == null || !json.isJsonObject || context == null) return DailyMatchesResponse()
        val obj = json.asJsonObject
        val key = obj.keySet().firstOrNull { it.startsWith("matches_") }
        val data = key?.let { obj.get(it) }?.takeIf { it.isJsonObject }
            ?.let { context.deserialize<LiveMatchesData>(it, LiveMatchesData::class.java) }
        return DailyMatchesResponse(data = data)
    }
}

interface StatPalApi {
    @GET("v2/soccer/matches/live")
    suspend fun getLiveMatches(@Query("access_key") key: String): LiveMatchesResponse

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
    suspend fun getRequestCount(@Query("access_key") key: String): RequestCountResponse
}

object StatPalService {
    private const val BASE_URL = "https://statpal.io/api/"

    fun buildTeamImageUrl(teamId: String, apiKey: String): String {
        return "${BASE_URL}v2/soccer/images?type=team&id=${teamId.trim()}&access_key=${apiKey.trim()}"
    }

    fun create(): StatPalApi {
        val gson = GsonBuilder()
            .registerTypeAdapter(DailyMatchesResponse::class.java, DailyMatchesDeserializer())
            .registerTypeAdapter(object : TypeToken<List<LeagueGroup>>() {}.type, anyListDeserializer<LeagueGroup>())
            .registerTypeAdapter(object : TypeToken<List<SoccerMatch>>() {}.type, anyListDeserializer<SoccerMatch>())
            .registerTypeAdapter(object : TypeToken<List<MatchEventItem>>() {}.type, anyListDeserializer<MatchEventItem>())
            .registerTypeAdapter(object : TypeToken<List<OddsMatch>>() {}.type, anyListDeserializer<OddsMatch>())
            .registerTypeAdapter(object : TypeToken<List<OddsMarket>>() {}.type, anyListDeserializer<OddsMarket>())
            .registerTypeAdapter(object : TypeToken<List<Bookmaker>>() {}.type, anyListDeserializer<Bookmaker>())
            .registerTypeAdapter(object : TypeToken<List<OddItem>>() {}.type, anyListDeserializer<OddItem>())
            .registerTypeAdapter(object : TypeToken<List<MatchStatsDetail>>() {}.type, anyListDeserializer<MatchStatsDetail>())
            .create()

        return Retrofit.Builder()
            .baseUrl(BASE_URL)
            .addConverterFactory(GsonConverterFactory.create(gson))
            .build()
            .create(StatPalApi::class.java)
    }
}

data class RequestCountResponse(
    @SerializedName("access_key") val accessKey: String? = null,
    @SerializedName("current_date") val currentDate: String? = null,
    @SerializedName("request_count") val requestCount: Int? = null
)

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

data class PrematchOddsResponse(
    @SerializedName("prematch_odds") val prematchOdds: PrematchOddsData? = null
)

data class PrematchOddsData(val league: OddsLeague? = null)
data class OddsLeague(val match: List<OddsMatch>? = emptyList())
data class OddsMatch(
    @SerializedName("main_id") val mainId: String = "",
    val odds: List<OddsMarket>? = emptyList()
)
data class OddsMarket(val name: String = "", val bookmaker: List<Bookmaker>? = emptyList())
data class Bookmaker(val odd: List<OddItem>? = emptyList())
data class OddItem(val name: String = "", val value: String = "")

data class MatchStatsResponse(@SerializedName("match-stats") val matchStats: MatchStatsContainer? = null)
data class MatchStatsContainer(val tournament: MatchStatsTournament? = null)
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
    @SerializedName("team_stats") val teamStats: TeamStatsPair? = null
)
data class TeamStatsPair(val home: SideStatMetrics? = null, val away: SideStatMetrics? = null)
data class SideStatMetrics(
    val corners: StatTotalValue? = null,
    @SerializedName("expected_goals") val expectedGoals: StatTotalValue? = null,
    val fouls: StatTotalValue? = null,
    val shots: ShotsStatValue? = null,
    val yellowcards: StatTotalValue? = null,
    val redcards: StatTotalValue? = null
)
data class StatTotalValue(val total: String? = null)
data class ShotsStatValue(val total: String? = null, val ongoal: String? = null)

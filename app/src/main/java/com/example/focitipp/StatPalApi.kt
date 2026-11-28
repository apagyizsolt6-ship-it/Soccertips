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

// ==================== Flexible List Deserializer (Object / Array / Null -> List) ====================

private inline fun <reified T> flexibleListDeserializer(): JsonDeserializer<List<T>> {
    return object : JsonDeserializer<List<T>> {
        override fun deserialize(
            json: JsonElement?,
            typeOfT: Type?,
            context: JsonDeserializationContext?
        ): List<T> {
            if (json == null || json.isJsonNull || context == null) {
                return emptyList()
            }
            return when {
                json.isJsonArray -> {
                    json.asJsonArray.mapNotNull { item ->
                        if (item == null || item.isJsonNull) null
                        else context.deserialize<T>(item, T::class.java)
                    }
                }
                json.isJsonObject -> {
                    val single = context.deserialize<T>(json, T::class.java)
                    if (single != null) listOf(single) else emptyList()
                }
                else -> emptyList()
            }
        }
    }
}

// ==================== Retrofit Service ====================

interface StatPalApi {
    @GET("v2/soccer/matches/live")
    suspend fun getLiveMatches(
        @Query("access_key") key: String
    ): LiveMatchesResponse

    @GET("v2/soccer/leagues/{leagueId}/odds/prematch")
    suspend fun getPrematchOdds(
        @Path("leagueId") leagueId: String,
        @Query("access_key") key: String
    ): PrematchOddsResponse

    @GET("user-request-count")
    suspend fun getRequestCount(
        @Query("access_key") key: String
    ): RequestCountResponse
}

object StatPalService {
    private const val BASE_URL = "https://statpal.io/api/"

    fun create(): StatPalApi {
        val gson = GsonBuilder()
            .registerTypeAdapter(
                object : TypeToken<List<LeagueGroup>>() {}.type,
                flexibleListDeserializer<LeagueGroup>()
            )
            .registerTypeAdapter(
                object : TypeToken<List<SoccerMatch>>() {}.type,
                flexibleListDeserializer<SoccerMatch>()
            )
            .registerTypeAdapter(
                object : TypeToken<List<OddsMatch>>() {}.type,
                flexibleListDeserializer<OddsMatch>()
            )
            .registerTypeAdapter(
                object : TypeToken<List<OddsMarket>>() {}.type,
                flexibleListDeserializer<OddsMarket>()
            )
            .registerTypeAdapter(
                object : TypeToken<List<Bookmaker>>() {}.type,
                flexibleListDeserializer<Bookmaker>()
            )
            .registerTypeAdapter(
                object : TypeToken<List<OddItem>>() {}.type,
                flexibleListDeserializer<OddItem>()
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

// ==================== Live Matches Models ====================

data class LiveMatchesResponse(
    @SerializedName("live_matches") val liveMatches: LiveMatchesData? = null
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
    val time: String = "",
    val home: TeamSide = TeamSide(),
    val away: TeamSide = TeamSide()
)

data class TeamSide(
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

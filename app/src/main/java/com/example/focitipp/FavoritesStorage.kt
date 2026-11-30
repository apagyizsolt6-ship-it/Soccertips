package com.example.focitipp

import android.content.Context

object FavoritesStorage {
    private const val PREFS_NAME = "soccertips_prefs"
    private const val KEY_FAVORITE_TEAMS = "favorite_teams"
    private const val KEY_FAVORITE_LEAGUES = "favorite_leagues"

    fun getFavoriteTeams(context: Context): Set<String> {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_FAVORITE_TEAMS, emptySet()) ?: emptySet()
    }

    fun toggleTeam(context: Context, teamId: String) {
        if (teamId.isBlank()) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val current = getFavoriteTeams(context).toMutableSet()
        if (current.contains(teamId)) {
            current.remove(teamId)
        } else {
            current.add(teamId)
        }
        prefs.edit().putStringSet(KEY_FAVORITE_TEAMS, current).apply()
    }

    fun isTeamFavorite(context: Context, teamId: String): Boolean {
        return getFavoriteTeams(context).contains(teamId)
    }

    fun getFavoriteLeagues(context: Context): Set<String> {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getStringSet(KEY_FAVORITE_LEAGUES, emptySet()) ?: emptySet()
    }

    fun toggleLeague(context: Context, leagueId: String) {
        if (leagueId.isBlank()) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val current = getFavoriteLeagues(context).toMutableSet()
        if (current.contains(leagueId)) {
            current.remove(leagueId)
        } else {
            current.add(leagueId)
        }
        prefs.edit().putStringSet(KEY_FAVORITE_LEAGUES, current).apply()
    }

    fun isLeagueFavorite(context: Context, leagueId: String): Boolean {
        return getFavoriteLeagues(context).contains(leagueId)
    }
}

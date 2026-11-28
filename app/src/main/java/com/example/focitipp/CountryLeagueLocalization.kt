
package com.example.focitipp

import java.util.Locale

/**
 * Ország- és bajnokságnevek magyarítása.
 *
 * Az országok neveit az Android ISO 3166 adatbázisából
 * állítja elő, így nem kell minden országot külön felvenni.
 */
object CountryLeagueLocalization {

    private val huLocale = Locale("hu", "HU")
    private val enLocale = Locale.ENGLISH

    private fun normalize(value: String): String {
        return value.trim()
            .lowercase(Locale.ROOT)
            .replace("_", " ")
            .replace("-", " ")
            .replace(Regex("\\s+"), " ")
            .replace("ü", "u")
            .replace("ö", "o")
            .replace("ő", "o")
            .replace("ó", "o")
            .replace("ú", "u")
            .replace("ű", "u")
            .replace("é", "e")
            .replace("á", "a")
            .replace("í", "i")
    }

    private val isoCountries: Map<String, String> by lazy {
        Locale.getISOCountries().associateBy { code ->
            normalize(Locale("", code).getDisplayCountry(enLocale))
        }
    }

    private val countryAliases = mapOf(
        "england" to "GB",
        "scotland" to "GB",
        "wales" to "GB",
        "northern ireland" to "GB",
        "uk" to "GB",
        "united kingdom" to "GB",
        "great britain" to "GB",
        "usa" to "US",
        "united states" to "US",
        "turkiye" to "TR",
        "turkey" to "TR",
        "holland" to "NL",
        "south korea" to "KR",
        "korea republic" to "KR",
        "korea republic of" to "KR",
        "north korea" to "KP",
        "cote d ivoire" to "CI",
        "ivory coast" to "CI",
        "bosnia" to "BA",
        "bosnia and herzegovina" to "BA",
        "czechia" to "CZ",
        "czech republic" to "CZ",
        "macedonia" to "MK",
        "north macedonia" to "MK",
        "russia" to "RU",
        "iran" to "IR",
        "syria" to "SY",
        "cape verde" to "CV",
        "curacao" to "CW",
        "kosovo" to "XK"
    )

    private val specialCountryNames = mapOf(
        "england" to "Anglia",
        "scotland" to "Skócia",
        "wales" to "Wales",
        "northern ireland" to "Észak-Írország",
        "kosovo" to "Koszovó"
    )

    /**
     * ISO országkód meghatározása.
     */
    fun countryCode(country: String): String? {
        val key = normalize(country)

        countryAliases[key]?.let { return it }

        return isoCountries[key]
    }

    /**
     * Ország zászlajának előállítása ISO kódból.
     */
    private fun flagFromCode(code: String): String {
        if (code.length != 2 || !code.all { it in 'A'..'Z' }) {
            return "🌍"
        }

        val first = Character.toChars(
            0x1F1E6 + (code[0] - 'A')
        )

        val second = Character.toChars(
            0x1F1E6 + (code[1] - 'A')
        )

        return String(first) + String(second)
    }

    /**
     * Ország zászlaja.
     */
    fun countryFlag(country: String): String {
        val code = countryCode(country) ?: return "🌍"

        return flagFromCode(code)
    }

    /**
     * Ország magyar neve.
     */
    fun countryHungarian(country: String): String {
        val key = normalize(country)

        specialCountryNames[key]?.let { return it }

        val code = countryCode(country) ?: return country

        if (code == "XK") return "Koszovó"

        return Locale("", code).getDisplayCountry(huLocale)
            .ifBlank { country }
    }

    /**
     * Bajnokságnevek ismert magyar megfelelői.
     *
     * Az ismeretlen bajnokságok eredeti neve megmarad.
     */
    private val leagueTranslations = mapOf(
        "premier league" to "Angol Premier League",
        "english premier league" to "Angol Premier League",
        "championship" to "Angol Championship",
        "league one" to "Angol League One",
        "league two" to "Angol League Two",
        "national league" to "Angol National League",
        "fa cup" to "Angol FA-kupa",
        "efl cup" to "Angol Ligakupa",
        "carabao cup" to "Angol Ligakupa",

        "la liga" to "Spanyol La Liga",
        "laliga" to "Spanyol La Liga",
        "segunda division" to "Spanyol másodosztály",
        "segunda division rfef" to "Spanyol Segunda División RFEF",
        "copa del rey" to "Spanyol Király-kupa",
        "supercopa de espana" to "Spanyol Szuperkupa",

        "serie a" to "Olasz Serie A",
        "serie b" to "Olasz Serie B",
        "coppa italia" to "Olasz Kupa",
        "supercoppa italiana" to "Olasz Szuperkupa",

        "bundesliga" to "Német Bundesliga",
        "2 bundesliga" to "Német 2. Bundesliga",
        "3 liga" to "Német 3. Liga",
        "dfb pokal" to "Német Kupa",

        "ligue 1" to "Francia Ligue 1",
        "ligue 2" to "Francia Ligue 2",
        "coupe de france" to "Francia Kupa",
        "trophee des champions" to "Francia Szuperkupa",

        "eredivisie" to "Holland Eredivisie",
        "eerste divisie" to "Holland másodosztály",
        "knvb beker" to "Holland Kupa",

        "primeira liga" to "Portugál Primeira Liga",
        "liga portugal" to "Portugál Liga",
        "liga portugal 2" to "Portugál másodosztály",
        "taca de portugal" to "Portugál Kupa",

        "jupiler pro league" to "Belga Jupiler Pro League",
        "challenger pro league" to "Belga Challenger Pro League",

        "super lig" to "Török Szuperliga",
        "1 lig" to "Török első osztály",

        "nb i" to "Magyar NB I",
        "otp bank liga" to "Magyar NB I",
        "fizz liga" to "Magyar NB I",
        "magyar kupa" to "Magyar Kupa",
        "magyar kupa" to "Magyar Kupa",

        "champions league" to "Bajnokok Ligája",
        "uefa champions league" to "Bajnokok Ligája",
        "caf champions league" to "Afrikai Bajnokok Ligája",
        "europa league" to "Európa-liga",
        "uefa europa league" to "Európa-liga",
        "conference league" to "Konferencia-liga",
        "uefa conference league" to "Konferencia-liga",
        "uefa nations league" to "Nemzetek Ligája",
        "uefa super cup" to "Európai Szuperkupa",

        "world cup" to "Világbajnokság",
        "fifa world cup" to "Labdarúgó-világbajnokság",
        "world cup qualification" to "Világbajnoki selejtező",
        "european championship" to "Európa-bajnokság",
        "euro" to "Európa-bajnokság",
        "copa america" to "Copa América",
        "africa cup of nations" to "Afrikai Nemzetek Kupája",
        "asian cup" to "Ázsia-kupa",
        "gold cup" to "CONCACAF Arany-kupa",

        "mls" to "Amerikai MLS",
        "liga mx" to "Mexikói Liga MX",
        "brasileirao" to "Brazil bajnokság",
        "brasileirao serie a" to "Brazil Serie A",
        "argentina primera division" to "Argentin első osztály",
        "a league" to "Ausztrál A-League",
        "j league" to "Japán J-League",
        "k league 1" to "Dél-koreai K League 1",
        "saudi pro league" to "Szaúdi Pro League"
    )

    /**
     * Bajnokság magyar neve.
     */
    fun leagueHungarian(league: String): String {
        val original = league.trim()

        if (original.isBlank()) return original

        val cleaned = original
            .substringAfterLast(':')
            .trim()

        val key = normalize(cleaned)

        return leagueTranslations[key] ?: cleaned
    }

    /**
     * Magyar ABC szerinti ország- és bajnokságnév.
     */
    fun sortLeagues(
        leagues: List<LeagueGroup>
    ): List<LeagueGroup> {
        val collator = java.text.Collator.getInstance(huLocale)

        return leagues.sortedWith(
            Comparator { first, second ->
                val countryResult = collator.compare(
                    countryHungarian(first.country),
                    countryHungarian(second.country)
                )

                if (countryResult != 0) {
                    countryResult
                } else {
                    collator.compare(
                        leagueHungarian(first.name),
                        leagueHungarian(second.name)
                    )
                }
            }
        )
    }
}

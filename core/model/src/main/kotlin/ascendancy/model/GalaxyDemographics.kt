package ascendancy.model

import kotlinx.serialization.Serializable

/**
 * Curated, offline 22 VSY Galaxy Demographics Catalog covering all 71 star systems
 * and all cataloged planets, moons, gas giants, asteroid colonies, and stations.
 *
 * Rules:
 * - Every world is individually specified (no strategicValue * multiplier formula).
 * - System totals equal the exact 64-bit sum of their cataloged inhabited bodies (no double counting).
 * - Gas giants (Yavin, Endor) have 0 planetary population; their moons are tracked separately.
 * - Stars (BodyKind.STAR) are always uninhabited (population = 0).
 * - Unknown populations (e.g., Tython in 22 VSY) use `population = null` / `known = false` and are never disguised as 0.
 * - Continuity, source, scope, era, and confidence are documented explicitly for every entry.
 * - Raw population counts are strictly decoupled from military/economic balance outputs.
 */
@Serializable
enum class DemographicsContinuity(val label: String) {
    CANON("Kanon"),
    LEGENDS("Legends"),
    SCENARIO_ESTIMATE("Szenarioschätzung"),
    UNKNOWN("Unbekannt"),
}

@Serializable
enum class DemographicsConfidence(val label: String) {
    HIGH("Hoch"),
    MEDIUM("Mittel"),
    ESTIMATE("Schätzung"),
    UNKNOWN("Unbekannt"),
}

@Serializable
data class DemographicEntry(
    val id: String,
    val systemId: String,
    val name: String,
    val population: Long?, // null = unknown (never disguised as 0)
    val industrialSharePct: Int, // 0..100, non-overlapping portion of population
    val serviceSharePct: Int, // 0..100, non-overlapping portion of population
    val unit: String = "Einwohner",
    val scope: String,
    val era: String = "22 VSY",
    val continuity: DemographicsContinuity,
    val source: String,
    val confidence: DemographicsConfidence,
    val note: String,
) {
    val inhabited: Boolean get() = (population ?: 0L) > 0L

    fun toPopulation(): Population {
        val total = population ?: return Population(0L, 0L, 0L, known = false)
        if (total <= 0L) return Population(0L, 0L, 0L, known = true)
        val ind = Math.multiplyExact(total / 100L, industrialSharePct.toLong()) +
            ((total % 100L) * industrialSharePct.toLong()) / 100L
        val srv = Math.multiplyExact(total / 100L, serviceSharePct.toLong()) +
            ((total % 100L) * serviceSharePct.toLong()) / 100L
        val civ = Math.subtractExact(total, Math.addExact(ind, srv))
        return Population(civilian = civ, industrial = ind, service = srv, known = true)
    }
}

object GalaxyDemographics {
    const val CATALOG_VERSION = 1

    private const val TSD = 1_000L
    private const val MIO = 1_000_000L
    private const val MRD = 1_000_000_000L
    private const val BIO = 1_000_000_000_000L

    private fun entry(
        slug: String,
        name: String,
        pop: Long?,
        indPct: Int,
        srvPct: Int,
        scope: String,
        continuity: DemographicsContinuity,
        source: String,
        confidence: DemographicsConfidence,
        note: String,
        bodyId: String = "body.$slug",
        systemId: String = "system.$slug",
    ) = DemographicEntry(
        id = bodyId,
        systemId = systemId,
        name = name,
        population = pop,
        industrialSharePct = indPct,
        serviceSharePct = srvPct,
        scope = scope,
        continuity = continuity,
        source = source,
        confidence = confidence,
        note = note,
    )

    /**
     * All non-star celestial body demographic entries (planets, moons, stations, asteroid colonies).
     * Every star (`body.*.star`) is implicitly uninhabited (`0L`).
     */
    val bodies: List<DemographicEntry> = listOf(
        // --- Core Worlds & Deep Core ---
        entry(
            "coruscant", "Coruscant", 1 * BIO, 14, 10, "Hauptplanet (Ökumenopolis)",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas; starwars.com Inside Intel: Coruscant; Wookieepedia Coruscant/Legends",
            DemographicsConfidence.HIGH,
            "Dokumentierter Legends-Referenzwert von ca. 1 Billion (1.000 Mrd.) Einwohnern; Kanon-Quellen nennen teils abweichende Schätzungen.",
        ),
        entry(
            "kuat", "Kuat", 3_600 * MIO, 34, 9, "Hauptplanet inkl. Orbitalwerftringe",
            DemographicsContinuity.LEGENDS,
            "Coruscant and the Core Worlds; The Essential Atlas",
            DemographicsConfidence.HIGH,
            "Hauptplanet und Kuat-Drive-Yards-Werftring als kombinierter Bevölkerungsbestand ohne Doppelzählung.",
        ),
        entry(
            "anaxes", "Anaxes", 1_200 * MIO, 16, 18, "Hauptplanet",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas; Coruscant and the Core Worlds",
            DemographicsConfidence.MEDIUM,
            "Traditionsreicher Marinestandort mit starkem militärischem Dienstleistungsanteil.",
        ),
        entry(
            "corellia", "Corellia", 3 * MRD, 28, 8, "Hauptplanet",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas; Coruscant and the Core Worlds",
            DemographicsConfidence.HIGH,
            "Industrie-, Werft- und Handelszentrum des Corellianischen Sektors.",
        ),
        entry(
            "alderaan", "Alderaan", 2 * MRD, 12, 6, "Hauptplanet",
            DemographicsContinuity.CANON,
            "Star Wars: Absolutely Everything You Need to Know; The Essential Atlas",
            DemographicsConfidence.HIGH,
            "Friedliche Kernwelt mit geringem militärischem Anteil in 22 VSY.",
        ),
        entry(
            "chandrila", "Chandrila", 1_200 * MIO, 11, 7, "Hauptplanet",
            DemographicsContinuity.LEGENDS,
            "Coruscant and the Core Worlds; The Essential Atlas",
            DemographicsConfidence.HIGH,
            "Politisch einflussreiche Agrar- und Verwaltungswelt im Kern.",
        ),
        entry(
            "brentaal", "Brentaal IV", 68 * MRD, 24, 9, "Hauptplanet",
            DemographicsContinuity.LEGENDS,
            "Coruscant and the Core Worlds; The Essential Atlas",
            DemographicsConfidence.HIGH,
            "Hochverdichteter Handelsknoten an der Kreuzung von Hydian Way und Perlemian Trade Route.",
        ),
        entry(
            "ralltiir", "Ralltiir", 8 * MRD, 20, 8, "Hauptplanet",
            DemographicsContinuity.LEGENDS,
            "Coruscant and the Core Worlds",
            DemographicsConfidence.MEDIUM,
            "Finanz- und Handelswelt entlang der Perlemian Trade Route.",
        ),
        entry(
            "vulpter", "Vulpter", 420 * MIO, 38, 7, "Hauptplanet",
            DemographicsContinuity.SCENARIO_ESTIMATE,
            "Szenarioschätzung 22 VSY (auf Basis Coruscant and the Core Worlds: stark industrialisierte Welt)",
            DemographicsConfidence.ESTIMATE,
            "Stark industrialisierte, ökologisch belastete Kernwelt im Transitkorridor.",
        ),
        entry(
            "abregado", "Abregado-rae", 500 * MIO, 18, 6, "Hauptplanet",
            DemographicsContinuity.LEGENDS,
            "Heir to the Empire Sourcebook; The Essential Atlas",
            DemographicsConfidence.MEDIUM,
            "Handels- und Raumhafenwelt am Rand der Kernwelten.",
        ),
        entry(
            "aargau", "Aargau", 6 * MRD, 16, 12, "Hauptplanet",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas; Legends-Bankenwelt-Referenz",
            DemographicsConfidence.MEDIUM,
            "Hochgesicherte Finanz- und Bankenwelt der Bank von Aargau.",
        ),
        entry(
            "empress-teta", "Empress Teta", 310 * MRD, 30, 8, "Hauptplanet (Ökumenopolis)",
            DemographicsContinuity.LEGENDS,
            "Coruscant and the Core Worlds; The Essential Atlas",
            DemographicsConfidence.HIGH,
            "Dicht besiedelte Tiefkern-Industriewelt (ehem. Koros Major) mit Carbonit-Wirtschaft.",
        ),
        entry(
            "tython", "Tython", null, 0, 0, "Hauptplanet",
            DemographicsContinuity.UNKNOWN,
            "Keine verlässlichen 22-VSY-Zensusdaten (Tiefkern-Reliktwelt)",
            DemographicsConfidence.UNKNOWN,
            "Bevölkerung in 22 VSY unbekannt; wird bewusst nicht als 0 getarnt.",
        ),

        // --- Colonies & Inner Rim ---
        entry(
            "cato-neimoidia", "Cato Neimoidia", 10 * MIO, 22, 12, "Hauptplanet (Brückenstädte)",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas; Revenge of the Sith Visual Dictionary",
            DemographicsConfidence.HIGH,
            "Wohlhabende neimoidianische Schatzwelt mit exklusiven Brückenstädten.",
        ),
        entry(
            "neimoidia", "Neimoidia", 4 * MRD, 26, 9, "Hauptplanet",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas",
            DemographicsConfidence.MEDIUM,
            "Heimatwelt der Neimoidianer und Zentrum der Handelsföderation.",
        ),
        entry(
            "onderon", "Onderon", 2 * MRD, 16, 10, "Hauptplanet (Iziz & Hochland)",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas",
            DemographicsConfidence.MEDIUM,
            "Befestigte Metropole Iziz; in 22 VSY politisch umkämpft.",
        ),
        entry(
            "thyferra", "Thyferra", 120 * MIO, 32, 8, "Hauptplanet",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas; X-Wing-Quellen",
            DemographicsConfidence.MEDIUM,
            "Weltweite Schlüsselproduzentin von Bacta (Vratix und Konzernsiedlungen).",
        ),
        entry(
            "jakku", "Jakku", 25 * TSD, 12, 4, "Hauptplanet",
            DemographicsContinuity.SCENARIO_ESTIMATE,
            "Szenarioschätzung 22 VSY (spärliche Wüstensiedlungen vor der imperialen Ära)",
            DemographicsConfidence.ESTIMATE,
            "Keine späteren Post-Endor-Zahlen auf 22 VSY übertragen.",
        ),

        // --- Expansion Region & Mid Rim ---
        entry(
            "umbara", "Umbara", 850 * MIO, 22, 14, "Hauptplanet",
            DemographicsContinuity.SCENARIO_ESTIMATE,
            "Szenarioschätzung 22 VSY (Star Wars Databank: technologisch hochentwickelte Schattenwelt)",
            DemographicsConfidence.ESTIMATE,
            "Hochentwickelte Schattenwelt; in 22 VSY separatistischer Frontsektor.",
        ),
        entry(
            "mimban", "Mimban", 40 * MIO, 26, 6, "Hauptplanet",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas; Splinter of the Mind's Eye-Referenz",
            DemographicsConfidence.MEDIUM,
            "Sumpf- und Bergbauwelt der Expansionsregion.",
        ),
        entry(
            "naboo", "Naboo", 4_500 * MIO, 12, 6, "Hauptplanet (Menschen & Gungans)",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas; Star Wars Databank",
            DemographicsConfidence.HIGH,
            "Kombinierte Bevölkerung der Oberflächenstädte und Gungan-Unterwasserstädte; Mond Rori separat erfasst.",
        ),
        entry(
            "rori", "Rori", 3_500 * TSD, 14, 5, "Mond von Naboo",
            DemographicsContinuity.LEGENDS,
            "Star Wars Galaxies / Legends-Szenarioreferenz",
            DemographicsConfidence.MEDIUM,
            "Sumpfiger Mond im Naboo-System; separat zum Hauptplaneten summiert.",
            bodyId = "body.rori",
            systemId = "system.naboo",
        ),
        entry(
            "bothawui", "Bothawui", 2_500 * MIO, 18, 12, "Hauptplanet",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas",
            DemographicsConfidence.HIGH,
            "Heimatwelt der Bothaner und zentraler Nachrichten- und Handelsknoten.",
        ),
        entry(
            "kothlis", "Kothlis", 180 * MIO, 16, 10, "Hauptplanet",
            DemographicsContinuity.SCENARIO_ESTIMATE,
            "Szenarioschätzung 22 VSY (bothanische Kolonialwelt)",
            DemographicsConfidence.ESTIMATE,
            "Bothanische Kolonie nahe Bothawui.",
        ),
        entry(
            "kashyyyk", "Kashyyyk", 45 * MIO, 14, 8, "Hauptplanet",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas; Heir to the Empire Sourcebook",
            DemographicsConfidence.HIGH,
            "Heimatwelt der Wookiees in den Wroshyr-Baumstädten.",
        ),
        entry(
            "trandosha", "Trandosha", 850 * MIO, 20, 12, "Hauptplanet",
            DemographicsContinuity.SCENARIO_ESTIMATE,
            "Szenarioschätzung 22 VSY (Nachbarwelt im Kashyyyk-Sektor)",
            DemographicsConfidence.ESTIMATE,
            "Heimatwelt der Trandoshaner im selben Sektor wie Kashyyyk.",
        ),
        entry(
            "malastare", "Malastare", 2 * MRD, 30, 8, "Hauptplanet",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas",
            DemographicsConfidence.HIGH,
            "Treibstoffreiche Welt der Dug und Gran-Protektorate.",
        ),
        entry(
            "sullust", "Sullust", 18_500 * MIO, 36, 8, "Hauptplanet (Untergrundstädte)",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas",
            DemographicsConfidence.HIGH,
            "Vulkanische Industriewelt mit dicht besiedelten unterirdischen Städten und SoroSuub-Werken.",
        ),
        entry(
            "druckenwell", "Druckenwell", 14 * MRD, 34, 8, "Hauptplanet",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas",
            DemographicsConfidence.MEDIUM,
            "Stark urbanisierte Werft- und Industriewelt im Mittleren Rand.",
        ),
        entry(
            "ord-mantell", "Ord Mantell", 4 * MRD, 24, 10, "Hauptplanet",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas",
            DemographicsConfidence.HIGH,
            "Historischer Militär- und Handelsstützpunkt am Bright Jewel Corridor.",
        ),
        entry(
            "celanon", "Celanon", 3_200 * MIO, 22, 8, "Hauptplanet",
            DemographicsContinuity.SCENARIO_ESTIMATE,
            "Szenarioschätzung 22 VSY (Handelsmetropole an der Hydian Way)",
            DemographicsConfidence.ESTIMATE,
            "Wichtiger Raumhafen zwischen Kernkorridor und Äußerem Rand.",
        ),
        entry(
            "wayland", "Wayland", 4_500 * TSD, 10, 4, "Hauptplanet",
            DemographicsContinuity.LEGENDS,
            "Heir to the Empire Sourcebook; The Essential Atlas",
            DemographicsConfidence.MEDIUM,
            "Waldreiche Welt mit kleinen einheimischen und kolonialen Siedlungen.",
        ),
        entry(
            "dathomir", "Dathomir", 5_200L, 4, 16, "Hauptplanet",
            DemographicsContinuity.LEGENDS,
            "The Courtship of Princess Leia / The Essential Atlas",
            DemographicsConfidence.MEDIUM,
            "Dünn besiedelte Welt der Nachtschwestern- und Nachtbrüder-Klans.",
        ),
        entry(
            "atollon", "Atollon", 0L, 0, 0, "Hauptplanet (Unbewohnt)",
            DemographicsContinuity.CANON,
            "Star Wars Databank (unbewohnte Korallenwüstenwelt)",
            DemographicsConfidence.HIGH,
            "In 22 VSY unbewohnte Welt ohne ständige Zivilbevölkerung.",
        ),
        entry(
            "roche", "Roche-Asteroiden", 80 * MIO, 42, 8, "Asteroidenfeld (Verpine-Nester)",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas",
            DemographicsConfidence.MEDIUM,
            "Asteroidenfeld mit hochentwickelten Verpine-Werkstätten statt eines Hauptplaneten.",
            bodyId = "body.roche-asteroids",
            systemId = "system.roche",
        ),

        // --- Outer Rim, Wild Space & Unknown Regions ---
        entry(
            "kamino", "Kamino", 1 * MRD, 22, 16, "Hauptplanet (Kaminoaner & Ausbildungsanlagen)",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas; Star Wars Databank",
            DemographicsConfidence.HIGH,
            "Ozeanwelt mit Kuppelstädten (Tipoca City); Dienstanteil bildet Klonausbildungs- und Wachpersonal ab.",
        ),
        entry(
            "rothana", "Rothana", 35 * MIO, 48, 12, "Hauptplanet",
            DemographicsContinuity.SCENARIO_ESTIMATE,
            "Szenarioschätzung 22 VSY (Rothana Heavy Engineering Geheimwerften)",
            DemographicsConfidence.ESTIMATE,
            "Schwerindustrielle Werft- und Fahrzeugschmiede von Kuat/Rothana im Wilden/Äußeren Rand.",
        ),
        entry(
            "geonosis", "Geonosis", 100 * MRD, 34, 14, "Hauptplanet (Geonosianische Stöcke)",
            DemographicsContinuity.CANON,
            "Star Wars: Complete Locations; The Essential Atlas",
            DemographicsConfidence.HIGH,
            "Gewaltige unterirdische Stöcke und Droidengießereien in 22 VSY (vor späteren Ereignissen).",
        ),
        entry(
            "muunilinst", "Muunilinst", 5 * MRD, 26, 10, "Hauptplanet",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas",
            DemographicsConfidence.HIGH,
            "Sitz des InterGalaktischen Bankenverbands und schwerer Finanz-/Werftinfrastruktur.",
        ),
        entry(
            "mygeeto", "Mygeeto", 120 * MIO, 38, 10, "Hauptplanet",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas",
            DemographicsConfidence.MEDIUM,
            "Eisige Kristall- und Bergbauwelt unter Kontrolle des Bankenverbands.",
        ),
        entry(
            "ryloth", "Ryloth", 1_500 * MIO, 20, 8, "Hauptplanet",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas",
            DemographicsConfidence.HIGH,
            "Heimatwelt der Twi'lek mit unterirdischen und Äquatorstädten.",
        ),
        entry(
            "christophsis", "Christophsis", 650 * MIO, 24, 9, "Hauptplanet",
            DemographicsContinuity.SCENARIO_ESTIMATE,
            "Szenarioschätzung 22 VSY (The Clone Wars: urbane Kristallhandelswelt)",
            DemographicsConfidence.ESTIMATE,
            "Strategische Kristallwelt mit dicht bebauten Turmstädten.",
        ),
        entry(
            "tatooine", "Tatooine", 200 * TSD, 14, 5, "Hauptplanet",
            DemographicsContinuity.LEGENDS,
            "Star Wars Sourcebook; The Essential Atlas",
            DemographicsConfidence.HIGH,
            "Spärlich besiedelte Wüstenwelt mit Raumhäfen Mos Eisley, Mos Espa und Feuchtfarmen.",
        ),
        entry(
            "mandalore", "Mandalore", 4 * MIO, 20, 14, "Hauptplanet (Sundari & Kuppeln)",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas; The Clone Wars",
            DemographicsConfidence.HIGH,
            "Ökologisch verwüstete Oberfläche mit Kuppelstädten (Sundari); Mond Concordia separat erfasst.",
        ),
        entry(
            "concordia", "Concordia", 120 * TSD, 32, 10, "Mond von Mandalore",
            DemographicsContinuity.SCENARIO_ESTIMATE,
            "Szenarioschätzung 22 VSY (The Clone Wars: bewaldeter Bergbaumond)",
            DemographicsConfidence.ESTIMATE,
            "Bergbau- und Exilmond im Mandalore-System; separat zum Hauptplaneten erfasst.",
            bodyId = "body.concordia",
            systemId = "system.mandalore",
        ),
        entry(
            "concord-dawn", "Concord Dawn", 9 * MIO, 16, 10, "Hauptplanet",
            DemographicsContinuity.SCENARIO_ESTIMATE,
            "Szenarioschätzung 22 VSY (Agrar- und Grenzwelt im Mandalore-Sektor)",
            DemographicsConfidence.ESTIMATE,
            "Mandalorianische Agrarwelt im äußeren Sektor.",
        ),
        entry(
            "kalevala", "Kalevala", 18 * MIO, 14, 8, "Hauptplanet",
            DemographicsContinuity.SCENARIO_ESTIMATE,
            "Szenarioschätzung 22 VSY (Heimatwelt des Hauses Kryze im Mandalore-Sektor)",
            DemographicsConfidence.ESTIMATE,
            "Loyale Welt der Neuen Mandalorianer.",
        ),
        entry(
            "mon-cala", "Mon Cala", 27 * MRD, 30, 10, "Hauptplanet (Mon Calamari & Quarren)",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas",
            DemographicsConfidence.HIGH,
            "Ozeanwelt mit gewaltigen schwimmenden Städten und Tiefsee-Schiffswerften.",
        ),
        entry(
            "ilum", "Ilum", 0L, 0, 0, "Hauptplanet (Unbewohnt)",
            DemographicsContinuity.CANON,
            "Star Wars Databank (heilige, unbewohnte Kyber-Eiswelt)",
            DemographicsConfidence.HIGH,
            "Keine dauerhafte Bevölkerung in 22 VSY; nur zeitweilige Jedi-Initiationen.",
        ),
        entry(
            "felucia", "Felucia", 8_500 * TSD, 12, 6, "Hauptplanet",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas",
            DemographicsConfidence.MEDIUM,
            "Pilzdschungelwelt mit verstreuten Agrarkolonien und einheimischen Felucianern.",
        ),
        entry(
            "saleucami", "Saleucami", 18 * MIO, 14, 7, "Hauptplanet",
            DemographicsContinuity.SCENARIO_ESTIMATE,
            "Szenarioschätzung 22 VSY (Oasen- und Agrarwelt am Äußeren Rand)",
            DemographicsConfidence.ESTIMATE,
            "Strategische Versorgungs- und Agrarwelt im Suolriep-Sektor.",
        ),
        entry(
            "columex", "Columex", 90 * MIO, 20, 6, "Hauptplanet",
            DemographicsContinuity.SCENARIO_ESTIMATE,
            "Szenarioschätzung 22 VSY (Transitwelt im Äußeren Rand)",
            DemographicsConfidence.ESTIMATE,
            "Regionale Handels- und Transitwelt.",
        ),
        entry(
            "taris", "Taris", 6 * MRD, 24, 8, "Hauptplanet (Wiederaufgebaute Oberstadt)",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas",
            DemographicsConfidence.MEDIUM,
            "Nach historischer Zerstörung über Jahrtausende wiederaufgebaute Metropole.",
        ),
        entry(
            "dantooine", "Dantooine", 340 * TSD, 10, 6, "Hauptplanet",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas",
            DemographicsConfidence.MEDIUM,
            "Ländliche Graslandwelt mit kleinen Farmen und historischer Jedi-Enklave.",
        ),
        entry(
            "serenno", "Serenno", 450 * MIO, 16, 12, "Hauptplanet",
            DemographicsContinuity.SCENARIO_ESTIMATE,
            "Szenarioschätzung 22 VSY (Adels- und Finanzwelt, Heimat Graf Dookus)",
            DemographicsConfidence.ESTIMATE,
            "Wohlhabende Adelswelt und politisches Machtzentrum der KUS.",
        ),
        entry(
            "yavin", "Yavin", 0L, 0, 0, "Gasriese (Unbewohnt)",
            DemographicsContinuity.CANON,
            "Star Wars Databank (unbewohnter roter Gasriese)",
            DemographicsConfidence.HIGH,
            "Gasriese ohne eigene Bevölkerung; Mond Yavin 4 separat erfasst.",
        ),
        entry(
            "yavin-iv", "Yavin 4", 0L, 0, 0, "Mond von Yavin (Unbewohnt in 22 VSY)",
            DemographicsContinuity.CANON,
            "Star Wars Databank (verlassene Massassi-Tempel, keine Basis in 22 VSY)",
            DemographicsConfidence.HIGH,
            "In 22 VSY unbewohnter Dschungelmond; Rebellenbasis existiert erst Jahrzehnte später.",
            bodyId = "body.yavin-iv",
            systemId = "system.yavin",
        ),
        entry(
            "ossus", "Ossus", 1_800 * TSD, 8, 5, "Hauptplanet",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas (spärliche Nachkommen der Ysanna & Reliktsiedlungen)",
            DemographicsConfidence.MEDIUM,
            "Verwüstete historische Jedi-Bibliothekswelt mit geringer Restbevölkerung.",
        ),
        entry(
            "kessel", "Kessel", 12 * MIO, 58, 12, "Hauptplanet (Gewürzminen)",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas",
            DemographicsConfidence.MEDIUM,
            "Bergbau- und Gewürzabbauwelt unter Syndikats- und Pyke-Einfluss.",
        ),
        entry(
            "formos", "Formos", 18 * MIO, 24, 6, "Hauptplanet",
            DemographicsContinuity.SCENARIO_ESTIMATE,
            "Szenarioschätzung 22 VSY (Raumhafen am Kessel-Run)",
            DemographicsConfidence.ESTIMATE,
            "Schmuggel- und Umschlagstation nahe Kessel.",
        ),
        entry(
            "nal-hutta", "Nal Hutta", 7 * MRD, 24, 8, "Hauptplanet (Hutt-Raum)",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas",
            DemographicsConfidence.HIGH,
            "Hauptsitz des Hutt-Kartells; Mond Nar Shaddaa wird separat ohne Doppelzählung summiert.",
        ),
        entry(
            "nar-shaddaa", "Nar Shaddaa", 85 * MRD, 30, 10, "Mond von Nal Hutta (Schmugglermond-Ökumenopolis)",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas; Hutt Space",
            DemographicsConfidence.HIGH,
            "Vollständig überbauter Mond mit gigantischer urbaner Bevölkerung.",
            bodyId = "body.nar-shaddaa",
            systemId = "system.nal-hutta",
        ),
        entry(
            "sarrish", "Sarrish", 65 * MIO, 20, 10, "Hauptplanet",
            DemographicsContinuity.SCENARIO_ESTIMATE,
            "Szenarioschätzung 22 VSY (Klonkriegs-Frontwelt im Äußeren Rand)",
            DemographicsConfidence.ESTIMATE,
            "Umstrittene KUS-Garnisonswelt im südlichen Rand.",
        ),
        entry(
            "subterrel", "Subterrel", 42 * MIO, 36, 5, "Hauptplanet",
            DemographicsContinuity.SCENARIO_ESTIMATE,
            "Szenarioschätzung 22 VSY (Bergbausektor nahe Kamino)",
            DemographicsConfidence.ESTIMATE,
            "Erz- und Prospektorenwelt am Rand des Wilden Raums.",
        ),
        entry(
            "utapau", "Utapau", 95 * MIO, 22, 8, "Hauptplanet (Senklöcher)",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas; Revenge of the Sith",
            DemographicsConfidence.HIGH,
            "Heimat der Pau'aner und Utai in tiefen Senkloch-Städten.",
        ),
        entry(
            "polis-massa", "Polis-Massa-Station", 12 * TSD, 20, 45, "Asteroiden-Forschungsstation",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas; Revenge of the Sith Visual Dictionary",
            DemographicsConfidence.HIGH,
            "Kallidahin-Archäologie- und Medizinstation im Asteroidenfeld ohne Hauptplaneten.",
            bodyId = "body.polis-massa-station",
            systemId = "system.polis-massa",
        ),
        entry(
            "mustafar", "Mustafar", 20 * TSD, 52, 8, "Hauptplanet",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas",
            DemographicsConfidence.HIGH,
            "Lavawelt mit Mustafarianern und automatisierten Bergbauanlagen der Techno-Union.",
        ),
        entry(
            "eriadu", "Eriadu", 22 * MRD, 36, 10, "Hauptplanet",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas",
            DemographicsConfidence.HIGH,
            "Bedeutendste Industriemetropole des Seswenna-Sektors am Rimma Trade Route.",
        ),
        entry(
            "jabiim", "Jabiim", 32 * MIO, 28, 12, "Hauptplanet",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas; Republic-Comic-Referenz",
            DemographicsConfidence.MEDIUM,
            "Regen- und Erz-Welt mit unruhiger politischer Lage in den Klonkriegen.",
        ),
        entry(
            "rishi", "Rishi", 15 * MIO, 18, 12, "Hauptplanet (inkl. Horchposten-Sektor)",
            DemographicsContinuity.SCENARIO_ESTIMATE,
            "Szenarioschätzung 22 VSY (The Clone Wars: Rishi-System nahe Kamino)",
            DemographicsConfidence.ESTIMATE,
            "Tropische Welt am Zugang zum Kamino-Korridor.",
        ),
        entry(
            "bespin", "Bespin", 6 * MIO, 38, 10, "Gasriese mit Wolkenstädten (Cloud City & Plattformen)",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas",
            DemographicsConfidence.HIGH,
            "Bevölkerung lebt ausschließlich in schwebenden Tibanna-Gas-Siedlungen der bewohnbaren Atmosphärenzone.",
        ),
        entry(
            "anoat", "Anoat", 120 * TSD, 28, 5, "Hauptplanet",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas",
            DemographicsConfidence.MEDIUM,
            "Stark verschmutzte Randwelt mit geringer verbliebener Industriebevölkerung.",
        ),
        entry(
            "hoth", "Hoth", 0L, 0, 0, "Hauptplanet (Unbewohnt)",
            DemographicsContinuity.CANON,
            "Star Wars Databank (unbewohnte Eiswelt)",
            DemographicsConfidence.HIGH,
            "In 22 VSY vollständig unbewohnte Eiswelt.",
        ),
        entry(
            "endor", "Endor", 0L, 0, 0, "Gasriese (Unbewohnt)",
            DemographicsContinuity.CANON,
            "Star Wars Databank (unbewohnter Gasriese)",
            DemographicsConfidence.HIGH,
            "Gasriese ohne eigene Bevölkerung; Waldmond von Endor separat erfasst.",
        ),
        entry(
            "forest-moon", "Waldmond von Endor", 30 * MIO, 4, 2, "Mond von Endor (Ewoks & Stämme)",
            DemographicsContinuity.LEGENDS,
            "The Essential Atlas",
            DemographicsConfidence.HIGH,
            "Bewohnter Waldmond; gesamte Systembevölkerung von Endor stammt ausschließlich von diesem Mond.",
            bodyId = "body.forest-moon",
            systemId = "system.endor",
        ),
        entry(
            "bakura", "Bakura", 65 * MIO, 20, 8, "Hauptplanet",
            DemographicsContinuity.LEGENDS,
            "The Truce at Bakura Sourcebook; The Essential Atlas",
            DemographicsConfidence.HIGH,
            "Entlegene Welt im Wilden Raum mit Repulsorlift-Industrie und Namana-Agrarwirtschaft.",
        ),
    )

    val byBodyId: Map<String, DemographicEntry> by lazy { bodies.associateBy { it.id } }
    val bySystemId: Map<String, List<DemographicEntry>> by lazy { bodies.groupBy { it.systemId } }

    fun forSystem(systemId: EntityId): List<DemographicEntry> = bySystemId[systemId.value].orEmpty()

    fun forBody(bodyId: EntityId): DemographicEntry? = byBodyId[bodyId.value]

    fun systemPopulation(systemId: EntityId): Population {
        val entries = bySystemId[systemId.value].orEmpty()
        if (entries.isEmpty()) return Population(0L, 0L, 0L, known = false)
        if (entries.all { it.population == null }) return Population(0L, 0L, 0L, known = false)
        var civ = 0L
        var ind = 0L
        var srv = 0L
        for (e in entries) {
            if (e.population == null) continue
            val p = e.toPopulation()
            civ = Math.addExact(civ, p.civilian)
            ind = Math.addExact(ind, p.industrial)
            srv = Math.addExact(srv, p.service)
        }
        return Population(civ, ind, srv, known = true)
    }

    fun systemSummaryMeta(systemId: EntityId): DemographicEntry? {
        val entries = bySystemId[systemId.value].orEmpty()
        return entries.maxByOrNull { it.population ?: -1L } ?: entries.firstOrNull()
    }

    /**
     * Idempotent upgrade/normalization for legacy Format 1–5 saves that still carry the old
     * `strategicValue * 240_000L` placeholder populations or lack station/asteroid bodies.
     * Preserves all dynamic resources, stock, output, demand, control, fleets, and career state!
     */
    fun normalizeWorld(world: WorldState): WorldState {
        var changed = false
        val updatedSystems = world.systems.map { sys ->
            val eco = sys.economy ?: return@map sys
            if (eco.demographicsVersion >= CATALOG_VERSION) return@map sys
            if (sys.id.value !in bySystemId) return@map sys.copy(economy = eco.copy(demographicsVersion = CATALOG_VERSION))
            changed = true
            sys.copy(
                economy = eco.copy(
                    population = systemPopulation(sys.id),
                    demographicsVersion = CATALOG_VERSION,
                ),
            )
        }
        val existingBodies = world.bodies.associateBy { it.id }
        val updatedBodies = world.bodies.map { body ->
            if (body.kind == BodyKind.STAR) {
                if (body.population != 0L || body.inhabited || body.demographicsNote.isBlank()) {
                    changed = true
                    body.copy(population = 0L, inhabited = false, demographicsNote = "Unbewohnter Primärstern")
                } else body
            } else {
                val meta = byBodyId[body.id.value]
                if (meta != null && (body.population != meta.population || body.inhabited != meta.inhabited || body.demographicsNote != meta.note)) {
                    changed = true
                    body.copy(population = meta.population, inhabited = meta.inhabited, demographicsNote = meta.note)
                } else body
            }
        }.toMutableList()

        // Ensure Roche & Polis Massa station/asteroid bodies exist for legacy Format 1–5 saves
        val extraBodies = listOf(
            CelestialBody(
                id = EntityId("body.roche-asteroids"),
                systemId = EntityId("system.roche"),
                name = "Roche-Asteroiden",
                kind = BodyKind.ASTEROID_BELT,
                parentId = null,
                reference = null,
                artwork = AssetId("system.roche"),
                population = byBodyId["body.roche-asteroids"]?.population,
                inhabited = true,
                demographicsNote = byBodyId["body.roche-asteroids"]?.note.orEmpty(),
            ),
            CelestialBody(
                id = EntityId("body.polis-massa-station"),
                systemId = EntityId("system.polis-massa"),
                name = "Polis-Massa-Station",
                kind = BodyKind.STATION,
                parentId = null,
                reference = null,
                artwork = AssetId("system.polis-massa"),
                population = byBodyId["body.polis-massa-station"]?.population,
                inhabited = true,
                demographicsNote = byBodyId["body.polis-massa-station"]?.note.orEmpty(),
            ),
        )
        for (extra in extraBodies) {
            if (extra.systemId in world.systemsById && extra.id !in existingBodies) {
                changed = true
                updatedBodies += extra
            }
        }
        return if (!changed) world else world.copy(systems = updatedSystems, bodies = updatedBodies)
    }

    /** German compact 64-bit population formatting: Bio., Mrd., Mio., Tsd., Unbewohnt, Unbekannt. */
    fun formatCompact(population: Long?, known: Boolean = true): String {
        if (!known || population == null) return "Unbekannt"
        if (population <= 0L) return "Unbewohnt"
        return when {
            population >= BIO -> "${formatDecimal(population, BIO)} Bio."
            population >= MRD -> "${formatDecimal(population, MRD)} Mrd."
            population >= MIO -> "${formatDecimal(population, MIO)} Mio."
            population >= TSD -> "${formatDecimal(population, TSD)} Tsd."
            else -> formatExact(population, true)
        }
    }

    fun formatCompact(pop: Population): String = formatCompact(if (pop.known) pop.total else null, pop.known)

    /** Exact German dot-grouped 64-bit number (e.g., 1.000.000.000.000), never disguising unknown as 0. */
    fun formatExact(population: Long?, known: Boolean = true): String {
        if (!known || population == null) return "Unbekannt"
        if (population == 0L) return "0 (Unbewohnt)"
        val raw = population.toString()
        val sb = StringBuilder()
        for (i in raw.indices) {
            if (i > 0 && (raw.length - i) % 3 == 0) sb.append('.')
            sb.append(raw[i])
        }
        return sb.toString()
    }

    fun formatExact(pop: Population): String = formatExact(if (pop.known) pop.total else null, pop.known)

    private fun formatDecimal(value: Long, unit: Long): String {
        val whole = value / unit
        val tenth = ((value % unit) * 10L) / unit
        return if (tenth == 0L) "$whole" else "$whole,$tenth"
    }
}

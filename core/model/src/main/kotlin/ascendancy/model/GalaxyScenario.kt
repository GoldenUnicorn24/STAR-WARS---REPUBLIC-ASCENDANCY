package ascendancy.model

/**
 * Schematic opening map. Coordinates, gameplay sectors, control and lane times are scenario data.
 * Names on the short source list link to Databank entries for the depicted places.
 */
internal object GalaxyScenario {
    private val regions = mapOf(
        "K" to "Kernwelten", "I" to "Innerer Rand", "E" to "Expansionsregion",
        "M" to "Mittlerer Rand", "A" to "Äußerer Rand", "T" to "Tiefkern",
        "U" to "Unbekannte Regionen", "W" to "Wilder Raum", "C" to "Kolonien",
    )
    private val sectors = regions.map { (code, name) ->
        Sector(EntityId("sector.scenario.${code.lowercase()}"), "$name · Kartensektor", name)
    }
    private val factionIds = mapOf(
        "R" to EntityId("faction.republic"), "S" to EntityId("faction.cis"), "N" to EntityId("faction.neutral"),
    )
    private val sources = mapOf(
        "coruscant" to "coruscant", "kamino" to "kamino", "geonosis" to "geonosis",
        "ryloth" to "ryloth", "naboo" to "naboo", "corellia" to "corellia",
        "christophsis" to "christophsis", "tatooine" to "tatooine", "mandalore" to "mandalore",
        "mon-cala" to "mon-cala", "umbara" to "umbara", "mygeeto" to "mygeeto",
        "kashyyyk" to "kashyyyk", "ilum" to "ilum",
    )

    private val briefings = mapOf(
        "kamino" to "Ozeanwelt mit republikanischer Klonausbildung in Tipoca City.",
        "rothana" to "Schwerindustrieller Standort mit kurzen Wegen zum Kamino-Korridor.",
        "christophsis" to "Kristallwelt und Verbindungspunkt zwischen den Einsatzgebieten von Ryloth und Geonosis.",
        "tatooine" to "Wüstenwelt mit neutraler Korridoraufsicht im Spielstart.",
        "mandalore" to "Das mandalorianische Zentrum bleibt zu Beginn der Kampagne neutral.",
        "mon-cala" to "Ozeanwelt und Industriestandort am östlichen Außenrand.",
        "umbara" to "Umkämpfter Zugang zur Expansionsregion mit angespannter Versorgung.",
        "mygeeto" to "Separatistisch geführter Industriestandort mit Anbindung an Muunilinst.",
        "kashyyyk" to "Heimat der Wookiees mit Verbindungen in den Kernkorridor.",
        "ilum" to "Eiswelt mit Kybervorkommen. Der Zugang führt über Ord Mantell.",
    )

    // slug | displayed place | region | political owner | controller | x | y | priority | neighbors
    private val catalog = """
        coruscant|Coruscant|K|R|R|380|407|100|
        kuat|Kuat|K|R|R|533|390|97|
        anaxes|Anaxes|K|R|R|405|220|86|
        corellia|Corellia|K|R|R|360|638|91|
        vulpter|Vulpter|K|N|N|615|567|92|
        bothawui|Bothawui|M|N|N|720|692|66|
        naboo|Naboo|M|R|R|538|784|89|
        ryloth|Ryloth|A|R|R|800|816|87|
        geonosis|Geonosis|A|S|S|861|636|95|
        muunilinst|Muunilinst|A|S|S|193|159|75|
        alderaan|Alderaan|K|R|R|512|467|80|coruscant,brentaal
        chandrila|Chandrila|K|R|R|436|466|70|coruscant,brentaal
        brentaal|Brentaal IV|K|R|R|521|310|83|anaxes,kuat
        ralltiir|Ralltiir|K|R|R|463|289|59|anaxes,brentaal
        onderon|Onderon|I|N|S|694|411|75|taris,umbara
        kamino|Kamino|W|R|R|942|779|98|ryloth,rothana
        rothana|Rothana|A|R|R|910|704|71|christophsis
        christophsis|Christophsis|A|R|R|841|740|86|ryloth,bothawui
        tatooine|Tatooine|A|N|N|919|616|93|geonosis,christophsis
        mandalore|Mandalore|A|N|N|604|187|91|concord-dawn,celanon
        concord-dawn|Concord Dawn|A|N|N|648|133|61|taris
        kalevala|Kalevala|A|N|N|548|142|54|mandalore
        mon-cala|Mon Cala|A|R|R|954|317|92|felucia,columex
        umbara|Umbara|E|R|S|762|406|85|columex
        mygeeto|Mygeeto|A|S|S|114|214|79|muunilinst,ord-mantell
        kashyyyk|Kashyyyk|M|R|R|739|535|92|vulpter,trandosha
        trandosha|Trandosha|M|N|N|778|508|59|roche
        ilum|Ilum|U|N|N|94|96|87|ord-mantell
        felucia|Felucia|A|S|S|900|262|83|saleucami
        saleucami|Saleucami|A|S|S|867|360|74|columex,umbara
        columex|Columex|A|N|N|818|311|61|roche
        roche|Roche|M|N|N|778|326|69|taris
        taris|Taris|A|R|R|712|241|76|brentaal
        celanon|Celanon|M|R|R|555|225|66|anaxes,taris
        ord-mantell|Ord Mantell|M|N|N|228|251|80|anaxes
        dantooine|Dantooine|A|N|N|307|109|71|ord-mantell,celanon
        wayland|Wayland|M|N|N|472|128|53|celanon,dantooine
        dathomir|Dathomir|M|N|N|411|94|83|wayland,mandalore
        serenno|Serenno|A|S|S|360|162|78|dathomir,ord-mantell
        yavin|Yavin|A|N|N|817|179|80|taris,felucia
        ossus|Ossus|A|N|N|880|165|75|yavin,felucia
        kessel|Kessel|A|N|N|918|477|77|formos
        formos|Formos|A|N|N|875|473|60|columex,roche
        nal-hutta|Nal Hutta|A|N|N|943|540|82|kessel,tatooine
        malastare|Malastare|M|R|R|486|844|77|naboo,druckenwell
        sarrish|Sarrish|A|S|S|643|904|61|bothawui
        subterrel|Subterrel|A|N|N|867|904|53|kamino,ryloth
        utapau|Utapau|A|N|N|452|933|80|malastare,polis-massa
        polis-massa|Polis Massa|A|N|N|329|933|65|sullust
        mustafar|Mustafar|A|S|S|282|878|82|sullust,polis-massa
        sullust|Sullust|M|R|R|348|839|80|naboo,eriadu
        eriadu|Eriadu|A|R|R|255|806|81|cato-neimoidia,druckenwell
        druckenwell|Druckenwell|M|R|R|399|762|64|corellia,malastare
        cato-neimoidia|Cato Neimoidia|C|S|S|332|510|79|coruscant,corellia
        neimoidia|Neimoidia|C|S|S|284|482|65|cato-neimoidia
        kothlis|Kothlis|M|N|N|727|759|58|bothawui,christophsis
        mimban|Mimban|E|N|N|663|530|69|vulpter,kashyyyk
        jakku|Jakku|I|N|N|184|628|55|atollon
        atollon|Atollon|M|N|N|163|514|50|ord-mantell
        jabiim|Jabiim|A|N|N|959|416|74|formos,mon-cala
        rishi|Rishi|A|N|N|795|879|59|kamino,ryloth
        bespin|Bespin|A|N|N|149|843|70|eriadu,anoat
        anoat|Anoat|A|N|N|92|880|48|hoth
        hoth|Hoth|A|N|N|74|951|54|
        endor|Endor|A|N|N|100|703|55|bakura,jakku
        bakura|Bakura|W|N|N|52|754|50|bespin
        thyferra|Thyferra|I|N|N|251|685|73|corellia,eriadu
        abregado|Abregado-rae|K|R|R|282|580|61|corellia,thyferra
        aargau|Aargau|K|R|R|578|461|68|alderaan,vulpter
        empress-teta|Empress Teta|T|R|R|294|362|66|coruscant
        tython|Tython|T|N|N|258|397|68|empress-teta
    """.trimIndent().lines().map { it.split('|') }

    fun expand(world: WorldState, startingSystems: List<StarSystem>): WorldState {
        val existing = world.systems.associateBy { it.id }
        val fallback = startingSystems.associateBy { it.id }
        val systems = catalog.map { row ->
            val (slug, name, regionCode, ownerKey, controllerKey) = row
            val region = regions.getValue(regionCode)
            val id = EntityId("system.$slug")
            val strategicValue = row[7].toInt()
            val stock = 100L + strategicValue
            val isIndustrial = slug in setOf("kuat", "rothana", "corellia", "geonosis", "sullust", "mon-cala")
            val isVulnerable = slug in setOf("ryloth", "umbara", "jabiim")
            val economy = LocalEconomy(
                population = GalaxyDemographics.systemPopulation(id),
                stock = Resources(0, stock, stock),
                output = Resources(0, if (isIndustrial) 18 else 7, 9),
                demand = Resources(0, if (isVulnerable) 11 else 7, 9),
                infrastructure = strategicValue,
                security = if (isVulnerable) 45 else 75,
                demographicsVersion = GalaxyDemographics.CATALOG_VERSION,
            )
            val base = existing[id] ?: fallback[id] ?: StarSystem(
                id, name, region, factionIds.getValue(ownerKey), factionIds.getValue(controllerKey),
                row[5].toInt(), row[6].toInt(), briefings[slug].orEmpty(),
            )
            base.copy(
                sectorId = sectors.first { it.region == base.region }.id,
                strategicValue = strategicValue,
                reference = sources[slug]?.let { "https://www.starwars.com/databank/$it" },
                economy = economy,
            )
        } + world.systems.filter { old -> catalog.none { "system.${it[0]}" == old.id.value } }
        val routes = (world.routes + catalog.flatMap { row ->
            val from = EntityId("system.${row[0]}")
            row[8].split(',').filter { it.isNotBlank() }.map { toSlug ->
                val to = EntityId("system.$toSlug")
                val a = systems.first { it.id == from }
                val b = systems.first { it.id == to }
                val hours = 20 + (kotlin.math.abs(a.mapX - b.mapX) + kotlin.math.abs(a.mapY - b.mapY)) / 9
                Route(EntityId("route.${row[0]}.$toSlug"), from, to, hours)
            }
        }).distinctBy { setOf(it.from, it.to) }
        fun bodyWithMeta(
            id: String,
            systemId: EntityId,
            name: String,
            kind: BodyKind,
            parentId: EntityId? = null,
            reference: String? = null,
            artwork: AssetId = AssetId(id),
        ): CelestialBody {
            val meta = GalaxyDemographics.byBodyId[id]
            return CelestialBody(
                id = EntityId(id),
                systemId = systemId,
                name = name,
                kind = kind,
                parentId = parentId,
                reference = reference,
                artwork = artwork,
                population = if (kind == BodyKind.STAR) 0L else meta?.population,
                inhabited = kind != BodyKind.STAR && (meta?.inhabited == true),
                demographicsNote = if (kind == BodyKind.STAR) "Unbewohnter Primärstern" else meta?.note.orEmpty(),
            )
        }
        val bodies = systems.flatMap { system ->
            val slug = system.id.value.removePrefix("system.")
            when (slug) {
                "roche" -> listOf(
                    bodyWithMeta("body.roche-asteroids", system.id, "Roche-Asteroiden", BodyKind.ASTEROID_BELT, artwork = AssetId("system.roche")),
                )
                "polis-massa" -> listOf(
                    bodyWithMeta("body.polis-massa-station", system.id, "Polis-Massa-Station", BodyKind.STATION, artwork = AssetId("system.polis-massa")),
                )
                else -> listOf(
                    bodyWithMeta("body.$slug.star", system.id, "Primärstern", BodyKind.STAR),
                    bodyWithMeta(
                        "body.$slug", system.id, system.name, BodyKind.PLANET,
                        EntityId("body.$slug.star"), system.reference,
                    ),
                )
            }
        } + listOf(
            bodyWithMeta("body.nar-shaddaa", EntityId("system.nal-hutta"), "Nar Shaddaa", BodyKind.MOON, EntityId("body.nal-hutta")),
            bodyWithMeta("body.concordia", EntityId("system.mandalore"), "Concordia", BodyKind.MOON, EntityId("body.mandalore")),
            bodyWithMeta("body.rori", EntityId("system.naboo"), "Rori", BodyKind.MOON, EntityId("body.naboo")),
            bodyWithMeta("body.yavin-iv", EntityId("system.yavin"), "Yavin 4", BodyKind.MOON, EntityId("body.yavin")),
            bodyWithMeta("body.forest-moon", EntityId("system.endor"), "Waldmond von Endor", BodyKind.MOON, EntityId("body.endor")),
        )
        return world.copy(systems = systems, routes = routes, sectors = sectors, bodies = bodies)
    }
}

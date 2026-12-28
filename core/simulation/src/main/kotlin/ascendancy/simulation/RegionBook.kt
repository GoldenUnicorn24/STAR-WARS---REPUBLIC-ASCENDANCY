package ascendancy.simulation

import ascendancy.model.*

/** What an outcome changes. Everything here is booked on the campaign, nothing is only text. */
internal class Turn(
    val text: String, val next: String? = null, val result: ChainResult? = null,
    val infrastructure: Int = 0, val security: Int = 0, val alloy: Long = 0, val fuel: Long = 0,
    val trust: Int = 0, val renown: Int = 0, val influence: Int = 0, val assess: Int = 0, val stress: Int = 0,
)

/**
 * One way to go. [skill] and [ease] give the chance, which is shown before. [task] sends an own fleet as an ordinary task of the staff and takes its real result.
 * [cost] is paid from the service account, [own] from the private one.
 */
internal class Way(
    val key: String, val label: String, val text: String, val hours: Long, val good: Turn, val bad: Turn? = null,
    val skill: Skill? = null, val ease: Int = 0, val cost: Long = 0, val own: Long = 0, val task: StaffTaskKind? = null,
)

internal class Stage(val key: String, val title: String, val text: String, val days: Int, val ways: List<Way>)
internal class ChainPlot(val kind: ChainKind, val title: String, val lead: String, val missed: Turn, val stages: List<Stage>, val fits: (WorldState, StarSystem) -> Boolean) { val byKey = stages.associateBy { it.key } }

/**
 * The chains of events of a region. All places come from the situation of the campaign, all people are its own. Placeholders: {ort}, {person}, {region}.
 * Every chain has at least two ways at every stage and one that needs neither a fleet nor an office.
 */
internal object RegionBook {
    private fun end(text: String, result: ChainResult, infrastructure: Int = 0, security: Int = 0, alloy: Long = 0, fuel: Long = 0, trust: Int = 0, renown: Int = 0, influence: Int = 0, assess: Int = 0, stress: Int = 0) =
        Turn(text, null, result, infrastructure, security, alloy, fuel, trust, renown, influence, assess, stress)
    private val SUCCESS = ChainResult.SUCCESS; private val PARTIAL = ChainResult.PARTIAL; private val FAILED = ChainResult.FAILED

    private fun economy(s: StarSystem) = s.economy
    private fun exposed(w: WorldState, s: StarSystem) = w.routesBySystem[s.id].orEmpty().any { r -> MilitaryRules.isHostileFaction(w, s.controllerId, w.system(if (r.from == s.id) r.to else r.from).controllerId) }
    private fun neutral(w: WorldState, s: StarSystem) = w.routesBySystem[s.id].orEmpty().any { r -> w.system(if (r.from == s.id) r.to else r.from).controllerId.let { c -> c != s.controllerId && !MilitaryRules.isHostileFaction(w, s.controllerId, c) } }

    val plots = listOf(
        ChainPlot(ChainKind.RESCUE, "Notruf vor {ort}", "Ein Frachter treibt ohne Antrieb im Vorfeld von {ort}. An Bord sind 212 Menschen, die Luft reicht noch drei Tage.",
            end("Niemand hat geantwortet. Ein vorbeifliegender Erzfrachter nahm die Menschen an Bord, zwei Tage später als nötig.", FAILED, security = -3, trust = -3, renown = -1),
            listOf(
                Stage("ruf", "Wer hilft?", "{person} hält Funkkontakt. Der Kapitän ist ruhig, die Stimmen hinter ihm sind es nicht.", 3, listOf(
                    Way("verband", "Verband schicken", "Deine Schiffe fliegen hin und sichern die Bergung.", 0, Turn("Deine Schiffe sind längsseits. Die ersten Boote legen ab.", "auf", security = 1), Turn("Der Verband kam nicht durch. Die Zeit wird knapp.", "knapp"), task = StaffTaskKind.ESCORT),
                    Way("hafen", "Rettungsboote aus {ort} rufen", "Du überzeugst die Hafenmeisterei, drei Boote loszuschicken.", 14, Turn("Die Boote sind unterwegs und erreichen den Frachter rechtzeitig.", "auf"), Turn("Zwei Boote drehen um, eines erreicht den Frachter.", "knapp"), Skill.DIPLOMACY, 20),
                    Way("haendler", "Einen Händler bezahlen", "Ein Frachter in der Nähe nimmt den Umweg gegen Geld auf sich.", 18, Turn("Der Händler hält Wort und nimmt die Menschen an Bord.", "auf"), own = 260))),
                Stage("knapp", "Die Luft wird dünn", "Noch zwanzig Stunden. {person} fragt, wer zuerst von Bord soll und ob ihr noch warten könnt.", 1, listOf(
                    Way("technik", "Technik per Funk anleiten", "Du gehst mit dem Maschinisten Leitung für Leitung durch, bis die Luftaufbereitung wieder läuft.", 6, Turn("Die Aufbereitung läuft mit halber Kraft. Das reicht.", "auf", renown = 1), end("Der Versuch kostet Zeit. Alle werden gerettet, elf Menschen brauchen lange im Lazarett.", PARTIAL, trust = 1, stress = 6), Skill.INTELLIGENCE, 12),
                    Way("teilen", "Alle in die vorderen Decks", "Weniger Raum, weniger Verbrauch. Unbequem, aber sicher.", 10, end("Eng, laut und warm, aber alle leben. Ein Schlepper bringt den Frachter ein.", PARTIAL, security = 1, trust = 2)))),
                Stage("auf", "Wohin mit den Geretteten?", "Die Menschen stehen im Hafen von {ort}. Viele wollten hier neu anfangen und haben alles verloren.", 5, listOf(
                    Way("bleiben", "Bleiben lassen", "Unterkünfte und Arbeit in {ort}. Das kostet und zahlt sich später aus.", 60, end("Nach zwei Wochen arbeiten die ersten im Hafen. {ort} hat Leute gewonnen, die anpacken.", SUCCESS, infrastructure = 4, security = 1, trust = 4, renown = 2, influence = 1), cost = 1_100),
                    Way("sammeln", "Um Hilfe bitten", "Du wendest dich an die Bewohner. Vielleicht rücken sie zusammen.", 30, end("Familien nehmen Fremde auf. In {ort} spricht man noch lange davon.", SUCCESS, infrastructure = 2, security = 2, trust = 5, renown = 2), end("Einige helfen, die meisten zucken mit den Schultern. Viele ziehen weiter.", PARTIAL, trust = 1), Skill.DIPLOMACY, 14),
                    Way("weiter", "Weiterreise ordnen", "Listen, Fahrkarten, Papiere. Jeder kommt dorthin, wo er Verwandte hat.", 24, end("In drei Tagen ist der letzte abgereist. Ordentlich gemacht.", SUCCESS, trust = 2, assess = 1), skill = Skill.ADMINISTRATION, ease = 30, bad = end("Es dauert Wochen und kostet Nerven, am Ende sind alle versorgt.", PARTIAL, stress = 5)))))) { w, s -> (economy(s)?.security ?: 100) < 85 },

        ChainPlot(ChainKind.CONVOY, "Ein Geleit für {ort}", "Drei Frachter mit Medizin und Saatgut warten seit Tagen. Kein Kapitän fliegt allein nach {ort}, seit dort Schiffe verschwunden sind.",
            end("Die Frachter haben sich eine andere Route gesucht. {ort} wartet weiter auf seine Lieferung.", FAILED, infrastructure = -2, trust = -2),
            listOf(
                Stage("sammeln", "Vor dem Aufbruch", "{person} vertritt die Kapitäne. Sie wollen wissen, wer vorausfliegt und welchen Weg ihr nehmt.", 5, listOf(
                    Way("verband", "Selbst Geleit geben", "Ein eigener Verband fliegt mit und bleibt, bis entladen ist.", 0, Turn("Der Konvoi erreicht {ort} ohne Verluste.", "ankunft", security = 2), Turn("Der Verband musste abdrehen. Ein Frachter ist durchgekommen.", "verspaetet"), task = StaffTaskKind.ESCORT),
                    Way("umweg", "Umweg durch ruhigen Raum", "Zwei Tage länger, dafür abseits der bekannten Überfälle. Du planst den Kurs.", 52, Turn("Zwei Tage Umweg, kein Zwischenfall.", "ankunft"), Turn("Ein Triebwerk streikt auf halbem Weg.", "verspaetet"), Skill.STRATEGY, 18),
                    Way("wache", "Hafenwache anheuern", "Kleine Boote und Leute, die den Raum kennen.", 30, Turn("Die Hafenwache kennt jeden Schatten. Niemand traut sich heran.", "ankunft", security = 1), cost = 850))),
                Stage("verspaetet", "Ein Teil ist angekommen", "Der Rest liegt fest. {person} fragt, ob ihr nachkommt oder das Vorhandene verteilt.", 4, listOf(
                    Way("teilen", "Verteilen, was da ist", "Erst die Krankenstationen, dann die Felder.", 16, end("Es reicht für die Schwächsten. Die Aussaat verschiebt sich.", PARTIAL, infrastructure = 1, trust = 2)),
                    Way("holen", "Den Rest nachholen", "Du suchst Ersatzteile und eine zweite Besatzung.", 40, Turn("Der Rest trifft mit einer Woche Verspätung ein.", "ankunft"), end("Die Fracht verdirbt im Lager. Bitter.", FAILED, trust = -1, stress = 4), Skill.ADMINISTRATION, 16))),
                Stage("ankunft", "Entladen in {ort}", "Im Hafen stehen Händler und Helfer nebeneinander. Beide wollen die Ladung.", 4, listOf(
                    Way("gerecht", "Nach Bedarf verteilen", "Listen statt Lautstärke.", 20, end("Jede Krankenstation bekommt ihren Teil, jedes Dorf sein Saatgut.", SUCCESS, infrastructure = 3, security = 2, trust = 4, renown = 1), end("Die Listen waren lückenhaft, einige gehen leer aus.", PARTIAL, infrastructure = 2), Skill.ADMINISTRATION, 28),
                    Way("markt", "Den Markt öffnen", "Händler zahlen Gebühren, die dem Hafen zugutekommen.", 12, end("Der Hafen verdient, die Regale sind voll. Wer wenig hat, zahlt trotzdem.", PARTIAL, infrastructure = 5, security = -1, influence = 1)))))) { w, s -> exposed(w, s) || (economy(s)?.security ?: 100) < 70 },

        ChainPlot(ChainKind.SUPPLY, "Leere Lager in {ort}", "Die Lager von {ort} reichen noch für zwei Wochen. {person} hat zweimal gewarnt und keine Antwort bekommen.",
            end("Rationierung in {ort}. Es gibt Schlangen, Streit und einen Aufruf, dass sich das nicht wiederholen darf.", FAILED, infrastructure = -3, security = -4, trust = -4),
            listOf(
                Stage("lage", "Was fehlt?", "Die Zahlen passen nicht zusammen. Entweder fehlt Ware, oder jemand hat falsch gebucht.", 6, listOf(
                    Way("pruefen", "Bücher prüfen", "Du gehst die Lagerlisten durch, bis sie stimmen.", 20, Turn("Ein Drittel der Ware stand im falschen Lager. Das verschafft euch Zeit.", "loesung", alloy = 60, fuel = 40), Turn("Die Bücher stimmen. Es fehlt wirklich Ware.", "loesung"), Skill.ADMINISTRATION, 16),
                    Way("sofort", "Sofort Güter schicken", "Ein eigener Verband bringt Material vom Dienstkonto.", 0, Turn("Die erste Lieferung ist da. Jetzt geht es um die nächste.", "loesung", security = 2), Turn("Die Lieferung kam nicht an.", "loesung", security = -1), task = StaffTaskKind.SUPPLY),
                    Way("reden", "Mit den Leuten reden", "Eine offene Ansage hilft gegen Gerüchte.", 8, Turn("Wer weiß, woran er ist, hamstert weniger.", "loesung", security = 2), Turn("Die Ansage geht unter.", "loesung"), Skill.DIPLOMACY, 24))),
                Stage("loesung", "Damit es nicht wieder passiert", "{person} hat drei Entwürfe auf dem Tisch. Jeder hilft, keiner ist umsonst.", 8, listOf(
                    Way("vertrag", "Liefervertrag aushandeln", "Eine Nachbarwelt liefert regelmäßig, {ort} zahlt mit Reparaturen.", 60, end("Unterschrieben. Jede Woche kommt ein Frachter, jede Woche geht einer repariert zurück.", SUCCESS, infrastructure = 2, security = 3, alloy = 90, fuel = 60, trust = 4, influence = 2), end("Man einigt sich nur für einen Monat.", PARTIAL, alloy = 40, trust = 1), Skill.ECONOMICS, 14),
                    Way("lager", "Größeres Lager bauen", "Teuer, dafür für Jahre.", 90, end("Das neue Lager fasst Vorrat für acht Wochen.", SUCCESS, infrastructure = 5, alloy = 50, trust = 3, assess = 1), cost = 1_900),
                    Way("sparen", "Verbrauch senken", "Werkstätten arbeiten nachts, Licht aus, wo niemand ist.", 40, end("Es reicht knapp. Beliebt macht man sich damit nicht.", PARTIAL, security = -1, assess = 1)))))) { _, s -> economy(s)?.let { it.shortage || it.stock.alloy < it.demand.alloy * 2 } == true },

        ChainPlot(ChainKind.PARLEY, "Zwei Seiten in {ort}", "Zwei Hafengemeinschaften in {ort} sperren sich gegenseitig die Anleger. {person} sagt, seit gestern fliegen Steine.",
            end("Der Streit ist nicht gelöst, nur müde geworden. Die Anleger bleiben halb leer.", FAILED, infrastructure = -2, security = -3),
            listOf(
                Stage("zuhoeren", "Erst zuhören", "Beide Seiten sind bereit zu reden, aber nicht miteinander.", 4, listOf(
                    Way("getrennt", "Mit jeder Seite allein", "Zwei lange Abende, viel Kaffee.", 16, Turn("Am Ende geht es um einen Vertrag, der seit neun Jahren niemandem mehr passt.", "tisch", trust = 2), Turn("Beide erzählen dir, was der andere falsch macht. Mehr nicht.", "tisch"), Skill.DIPLOMACY, 22),
                    Way("papiere", "Die alten Verträge lesen", "Irgendwo steht, wem welcher Anleger gehört.", 14, Turn("Es steht dort, und es überrascht beide.", "tisch", trust = 1), Turn("Der entscheidende Anhang fehlt.", "tisch"), Skill.POLITICS, 18),
                    Way("wache", "Erst Ruhe schaffen", "Die Hafenwache trennt die Lager.", 10, Turn("Niemand wirft mehr Steine. Geredet wird auch weniger.", "tisch", security = 3), cost = 500))),
                Stage("tisch", "Alle an einem Tisch", "Sie sitzen sich gegenüber. {person} schiebt dir einen Zettel zu: „Jetzt oder in einem Jahr.“", 4, listOf(
                    Way("neu", "Neuen Vertrag schreiben", "Beide geben etwas ab. Das ist schwer zu verkaufen.", 20, end("Um zwei Uhr nachts unterschreiben beide. Am Morgen legen sechs Frachter zugleich an.", SUCCESS, infrastructure = 3, security = 5, trust = 5, renown = 2, influence = 3), end("Sie gehen ohne Ergebnis. Immerhin grüßen sie sich wieder.", PARTIAL, security = 2, trust = 1), Skill.DIPLOMACY, 10),
                    Way("probe", "Drei Monate auf Probe", "Kein großer Wurf, aber ein Anfang.", 10, end("Drei Monate Ruhe sind vereinbart. Danach wird neu gesprochen.", PARTIAL, infrastructure = 1, security = 3, trust = 3)),
                    Way("spruch", "Du entscheidest", "Schnell und klar. Eine Seite wird es dir übel nehmen.", 4, end("Dein Wort gilt. Nicht alle finden es gerecht.", PARTIAL, security = 4, trust = -2, assess = 1)))))) { w, s -> neutral(w, s) || (economy(s)?.security ?: 100) < 75 },

        ChainPlot(ChainKind.REBUILD, "{ort} fängt neu an", "Die Kämpfe sind vorbei, die Trümmer liegen noch. {person} leitet eine Handvoll Freiwilliger und braucht jemanden, der entscheidet.",
            end("Es wird gebaut, aber ohne Plan. Manches zweimal, manches gar nicht.", PARTIAL, infrastructure = 1),
            listOf(
                Stage("zuerst", "Was zuerst?", "Wasser, Hafen oder Schule. Für alles zugleich reicht es nicht.", 7, listOf(
                    Way("wasser", "Wasser", "Ohne Wasser bleibt niemand.", 48, Turn("Nach zwei Tagen läuft an drei Stellen sauberes Wasser.", "helfer", infrastructure = 3, trust = 3)),
                    Way("hafen", "Hafen", "Was nicht landen kann, kann nicht helfen.", 60, Turn("Der erste große Frachter setzt auf. Ab jetzt geht es schneller.", "helfer", infrastructure = 4, alloy = 40), Turn("Ein Kran bricht ein. Niemand ist verletzt, aber der Hafen bleibt zu.", "helfer", infrastructure = 1), Skill.ADMINISTRATION, 24),
                    Way("schule", "Schule", "Wenn die Kinder versorgt sind, können die Eltern bauen.", 48, Turn("In der Turnhalle schlafen achtzig Kinder. Ihre Eltern bauen draußen die Straße.", "helfer", infrastructure = 2, security = 3, trust = 4)))),
                Stage("helfer", "Hände und Geld", "Nach der ersten Woche werden die Helfer müde. {person} auch.", 6, listOf(
                    Way("bezahlen", "Löhne zahlen", "Wer arbeitet, soll davon leben können.", 40, Turn("Aus Freiwilligen werden Bautrupps.", "feier", infrastructure = 3), cost = 1_300),
                    Way("anpacken", "Selbst mit anpacken", "Zwei Tage Schutt schleppen. Man sieht dich.", 48, Turn("Du hast Blasen an den Händen und kennst die Hälfte der Straße beim Namen.", "feier", infrastructure = 1, trust = 6, renown = 2, stress = 8)),
                    Way("rufen", "In der Region um Hilfe bitten", "Vielleicht schicken Nachbarn Leute.", 36, Turn("Zwei Schiffe voller Handwerker treffen ein.", "feier", infrastructure = 3, trust = 2), Turn("Freundliche Worte, keine Schiffe.", "feier"), Skill.DIPLOMACY, 14))),
                Stage("feier", "Ein Platz wird frei", "Mitten in {ort} ist der Schutt weg. Die Leute streiten freundlich, was dort hin soll.", 8, listOf(
                    Way("markt", "Ein Marktplatz", "Handel bringt Leben zurück.", 30, end("Am ersten Markttag ist mehr los als vor dem Krieg.", SUCCESS, infrastructure = 4, trust = 3, renown = 1, influence = 1)),
                    Way("garten", "Ein Garten mit den Namen", "Ein stiller Ort für die, die fehlen.", 30, end("Jemand hat für jeden Namen einen Baum gepflanzt. Abends sitzen dort viele.", SUCCESS, security = 4, trust = 6, renown = 1)),
                    Way("werkstatt", "Eine Lehrwerkstatt", "Die Jungen sollen bleiben können.", 40, end("Vierzig Lehrplätze, hundert Bewerbungen.", SUCCESS, infrastructure = 5, security = 1, trust = 3, assess = 1), cost = 700))))) { _, s -> economy(s)?.let { it.rebuild != null || it.infrastructure < 55 } == true },

        ChainPlot(ChainKind.SCHOOL, "Ein Jahrgang in {ort}", "Achtzehn junge Leute haben sich in {ort} zur Ausbildung gemeldet. {person} hat eine Halle, aber keinen Plan und keine Ausbilder.",
            end("Die Halle steht leer. Die Hälfte der Bewerber hat anderswo unterschrieben.", FAILED, trust = -2),
            listOf(
                Stage("plan", "Was sollen sie lernen?", "Für einen Jahrgang reicht die Zeit, für einen Umweg nicht.", 6, listOf(
                    Way("rettung", "Rettung und Technik", "Was überall gebraucht wird.", 40, Turn("Nach einer Woche können sie Schotts schließen und Verbände anlegen.", "pruefung", infrastructure = 1)),
                    Way("streng", "Strenger Dienstplan", "Früh auf, klare Regeln, viel Übung.", 40, Turn("Zwei geben auf, sechzehn werden gut.", "pruefung", security = 2), Turn("Fünf geben auf. {person} bittet um mehr Geduld.", "pruefung", trust = -1), Skill.DISCIPLINE, 24),
                    Way("lehrer", "Ausbilder bezahlen", "Zwei erfahrene Leute für vier Wochen.", 30, Turn("Die beiden sind ihr Geld wert.", "pruefung", infrastructure = 1, security = 1), cost = 800))),
                Stage("pruefung", "Der Prüfungstag", "Eine Übung im Freien, ein Fehler in der Planung: Ein Fahrzeug steht quer, zwei Gruppen warten aufeinander.", 4, listOf(
                    Way("laufen", "Sie selbst lösen lassen", "Aus Fehlern lernt man, wenn jemand zusieht.", 8, end("Eine Stille übernimmt und ordnet das Ganze. Sie wird einmal andere führen.", SUCCESS, security = 3, trust = 4, renown = 1, assess = 1), end("Es wird Abend, bis alles steht. Bestanden haben trotzdem die meisten.", PARTIAL, security = 1, trust = 2), Skill.LEADERSHIP, 16),
                    Way("eingreifen", "Eingreifen und erklären", "Sicher und lehrreich, aber deine Lösung.", 6, end("Alle bestehen. Einige hätten es gern selbst geschafft.", PARTIAL, security = 2, trust = 1, assess = 1)))))) { w, s -> w.facilities.any { it.systemId == s.id } || (economy(s)?.infrastructure ?: 0) >= 50 },

        ChainPlot(ChainKind.SALVAGE, "Wrack bei {ort}", "Bei {ort} treibt ein altes Wrack auf die Fahrrinne zu. Es hat noch brauchbares Material und einen Reaktor, dem niemand traut.",
            end("Das Wrack ist zerbrochen. Die Fahrrinne ist für Wochen nur halb offen.", FAILED, infrastructure = -2, security = -2),
            listOf(
                Stage("ansehen", "Ist es sicher?", "{person} hat das Wrack vermessen. Der Reaktor ist kalt, sagt das Gerät. Die Erfahrung sagt etwas anderes.", 5, listOf(
                    Way("messen", "Noch einmal messen", "Eine Drohne, viele Zahlen, ein halber Tag.", 12, Turn("Zwei Kammern sind noch unter Druck. Jetzt wisst ihr, welche.", "bergen"), Turn("Die Werte widersprechen sich.", "bergen", stress = 3), Skill.INTELLIGENCE, 24),
                    Way("sperren", "Raum sperren", "Ein eigener Verband hält die Fahrrinne frei von Schiffen.", 0, Turn("Der Raum ist gesperrt, niemand kommt zu nah.", "bergen", security = 2), Turn("Die Sperre hält nicht.", "bergen", security = -1), task = StaffTaskKind.PATROL),
                    Way("fachleute", "Bergungsfirma rufen", "Sie machen das jeden Monat.", 24, Turn("Die Firma übernimmt die gefährliche Hälfte.", "bergen"), cost = 700))),
                Stage("bergen", "Holen oder sprengen", "Das Material wäre in {ort} viel wert. Die Zeit läuft.", 4, listOf(
                    Way("holen", "Material bergen", "Vorsichtig, Stück für Stück.", 36, end("Drei Hallen voller Platten und kein Kratzer. {ort} baut wochenlang damit.", SUCCESS, infrastructure = 3, alloy = 180, trust = 3, assess = 1), end("Ein Teil reißt ab. Die Hälfte ist geborgen, der Rest treibt davon.", PARTIAL, alloy = 80, stress = 4), Skill.ADMINISTRATION, 18),
                    Way("schleppen", "Aus der Bahn schleppen", "Kein Gewinn, aber auch keine Gefahr.", 20, end("Das Wrack zieht harmlos an {ort} vorbei.", SUCCESS, security = 3, trust = 2)),
                    Way("teilen", "Den Bewohnern überlassen", "Ihr sichert, sie bergen und behalten.", 30, end("Ganze Familien rücken an. Am Ende gibt es ein Fest und neue Dächer.", SUCCESS, infrastructure = 2, alloy = 60, trust = 6, renown = 1), end("Es gibt Streit um die besten Stücke.", PARTIAL, alloy = 40, security = -1), Skill.LEADERSHIP, 22))))) { _, s -> (economy(s)?.infrastructure ?: 100) < 80 },

        ChainPlot(ChainKind.DEFENCE, "Unruhe an der Grenze von {ort}", "Seit einer Woche tauchen am Rand von {ort} fremde Kennungen auf. Sie kommen näher und verschwinden wieder. {person} glaubt nicht an Zufall.",
            end("Nichts ist geschehen, diesmal. In {ort} schläft man trotzdem schlechter.", FAILED, security = -5, trust = -3),
            listOf(
                Stage("deuten", "Was wollen sie?", "Es sind kurze Vorstöße, immer zur gleichen Stunde.", 4, listOf(
                    Way("lesen", "Muster auswerten", "Du legst die Meldungen übereinander.", 12, Turn("Sie zählen eure Wachwechsel. Jetzt wisst ihr, wann sie kommen.", "halten", security = 1), Turn("Kein klares Bild. Ihr müsst mit allem rechnen.", "halten"), Skill.INTELLIGENCE, 18),
                    Way("wachen", "Verband auf Wache", "Deine Schiffe zeigen sich.", 0, Turn("Seit deine Schiffe dort stehen, bleiben die Kennungen weg.", "halten", security = 3), Turn("Der Verband kann nicht bleiben.", "halten", security = -1), task = StaffTaskKind.GUARD),
                    Way("melden", "Vorgesetzte einschalten", "Du schilderst die Lage und bittest um Hilfe.", 16, Turn("Man nimmt dich ernst und verlegt eine Wache.", "halten", security = 2, assess = 1), Turn("Man nimmt es zur Kenntnis.", "halten"), Skill.STRATEGY, 16))),
                Stage("halten", "Die Leute vorbereiten", "{ort} hat Schutzräume, aber kaum jemand kennt sie.", 5, listOf(
                    Way("ueben", "Eine Übung ansetzen", "Sirenen, Wege, Sammelstellen.", 20, end("Beim zweiten Mal sind alle in acht Minuten unten. Die Ruhe ist echt.", SUCCESS, security = 6, trust = 3, renown = 1), end("Durcheinander, aber jetzt wissen alle, wohin.", PARTIAL, security = 3), Skill.LEADERSHIP, 20),
                    Way("ausbauen", "Schutzräume ausbauen", "Das bleibt, auch wenn niemand kommt.", 50, end("Neue Türen, neue Filter, neue Zuversicht.", SUCCESS, infrastructure = 3, security = 5, trust = 2), cost = 1_200),
                    Way("offen", "Offen darüber reden", "Keine Panik, keine Beschönigung.", 10, end("Die Leute danken es dir mit Geduld.", PARTIAL, security = 3, trust = 4)))))) { w, s -> exposed(w, s) },

        ChainPlot(ChainKind.EVACUATION, "Hangrutsch auf {ort}", "Der Hang über der Siedlung von {ort} bewegt sich. {person} rechnet mit einer Woche, die Geräte sagen fünf Tage.",
            end("Der Hang ist gekommen. Die Leute waren rechtzeitig gegangen, ihre Häuser nicht.", FAILED, infrastructure = -5, trust = -3),
            listOf(
                Stage("raeumen", "Gehen oder abwarten?", "Viertausend Menschen, zwei Straßen, ein Landeplatz.", 3, listOf(
                    Way("sofort", "Sofort räumen", "Lieber zu früh. Manche werden schimpfen.", 20, Turn("Am Abend steht die Siedlung leer. Ein Hund ist noch da, dann auch nicht mehr.", "danach", trust = 2), Turn("Es staut sich an der Brücke, doch alle kommen durch.", "danach", stress = 5), Skill.LEADERSHIP, 26),
                    Way("schiffe", "Transporter anfordern", "Dein Verband deckt den Luftraum und bringt Material.", 0, Turn("Die Transporter fliegen im Zehnminutentakt.", "danach", security = 2), Turn("Die Transporter kommen zu spät, die Straße hat gereicht.", "danach"), task = StaffTaskKind.ESCORT),
                    Way("stuetzen", "Den Hang stützen", "Bohren, verankern, hoffen.", 40, end("Der Hang hält. Die Fachleute können es selbst kaum glauben.", SUCCESS, infrastructure = 4, trust = 4, renown = 2), Turn("Die Anker reißen. Jetzt muss es schnell gehen.", "danach", stress = 6), Skill.ADMINISTRATION, 4))),
                Stage("danach", "Nach dem Rutsch", "Die Häuser sind weg, die Menschen sind da. {person} fragt, ob ihr dort wieder baut.", 7, listOf(
                    Way("neu", "An anderer Stelle bauen", "Teurer, aber für immer.", 80, end("Die neue Siedlung liegt am Fluss. Das erste Haus wird die Schule.", SUCCESS, infrastructure = 4, security = 2, trust = 4), cost = 1_500),
                    Way("verteilen", "Familien in der Region aufnehmen", "Viele Türen, die jemand öffnen muss.", 40, end("Jede Familie findet ein Dach. Einige bleiben für immer.", SUCCESS, security = 2, trust = 4, influence = 2), end("Nicht jede Tür geht auf. Die Unterkünfte bleiben voll.", PARTIAL, security = -1), Skill.DIPLOMACY, 18),
                    Way("zurueck", "Am alten Ort mit Schutzwall", "Viele wollen heim.", 60, end("Der Wall steht, die Lichter gehen wieder an.", PARTIAL, infrastructure = 3, trust = 3)))))) { _, s -> economy(s)?.population?.total?.let { it > 0 } == true },

        ChainPlot(ChainKind.OUTPOST, "Eine Dienststelle für {ort}", "{ort} liegt weit draußen und wird oft vergessen. Jetzt soll dort eine Dienststelle entstehen, und {person} soll sie leiten.",
            end("Die Mittel sind an einen anderen Ort gegangen.", FAILED, trust = -2),
            listOf(
                Stage("ort", "Wo soll sie stehen?", "Am Hafen ist Verkehr, im Ort sind die Menschen.", 8, listOf(
                    Way("hafen", "Am Hafen", "Nah an den Schiffen.", 40, Turn("Die Dienststelle riecht nach Treibstoff und ist immer besetzt.", "leute", infrastructure = 2)),
                    Way("ort", "Mitten im Ort", "Nah an den Leuten.", 40, Turn("Neben dem Bäcker. Schon am ersten Tag kommen elf Leute mit Fragen.", "leute", security = 2, trust = 2)),
                    Way("fragen", "Die Bewohner fragen", "Dauert länger, hält länger.", 60, Turn("Sie wählen den Platz an der Brücke, an dem sich ohnehin alle treffen.", "leute", security = 2, trust = 4, renown = 1), Turn("Es gibt vier Vorschläge und fünf Meinungen.", "leute"), Skill.POLITICS, 24))),
                Stage("leute", "Wer arbeitet dort?", "{person} hat neun Bewerbungen und drei Stellen.", 7, listOf(
                    Way("hiesige", "Leute aus {ort}", "Sie kennen jeden Weg und jeden Streit.", 30, end("Die Dienststelle gehört bald zum Ort wie der Brunnen.", SUCCESS, infrastructure = 2, security = 4, trust = 5, influence = 1)),
                    Way("erfahrene", "Erfahrene von außen", "Fertig ausgebildet, aber fremd.", 20, end("Die Arbeit läuft vom ersten Tag an sauber.", SUCCESS, security = 5, trust = 1, assess = 1)),
                    Way("gemischt", "Beides mischen und anlernen", "Aufwendig. Wenn es gelingt, das Beste.", 50, end("Nach zwei Monaten merkt man nicht mehr, wer woher kommt.", SUCCESS, infrastructure = 3, security = 5, trust = 4, renown = 1), end("Zwei Lager, eine Kaffeekanne. Es braucht noch Zeit.", PARTIAL, security = 2), Skill.LEADERSHIP, 14))))) { _, s -> (economy(s)?.security ?: 100) < 80 && s.strategicValue < 85 },
    )
    val byKind = plots.associateBy { it.kind }
}

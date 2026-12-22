package ascendancy.simulation.ai

/** Subject to the ways of saying it. "TALK:x" names a subject of [ascendancy.simulation.Talk]. Written for this game. */
internal val examples: Map<String, String> = mapOf(
    "WELLBEING" to """
        ist bei dir alles gut
        wie läuft es bei dir
        na wie steht es bei dir
        hast du dich eingelebt
        wie war dein Tag
        wie war die Woche bei dir
        wie ist es dir ergangen
        hattest du einen guten Tag
        und wie geht es dir heute
        geht es dir besser
        hast du dich ausgeruht
        konntest du dich ausruhen
        bist du wieder fit
        was macht die Gesundheit
        wie fühlst du dich nach dem Einsatz
        alles im grünen Bereich bei dir
        wie hältst du dich
        bist du müde
    """, "ACTIVITY" to """
        was machst du gerade
        was tust du so
        womit bist du beschäftigt
        was treibt ihr da
        woran arbeitest du
        bist du beschäftigt
        störe ich dich gerade
        was steht heute bei dir an
    """, "LOCATION" to """
        wo bist du
        wo treibst du dich herum
        an welchem Ort bist du
        bist du noch auf dem Schiff
        in welchem System sind wir
        wo sind wir gerade
        wie lautet unsere Position
        geben Sie mir unsere Position
        wo liegt der Verband
    """, "MEET" to """
        ich würde gern etwas mit dir machen
        um acht bei mir
        sehen wir uns bald
        lass uns um fünf treffen
        können wir uns kurz zusammensetzen
        treffen um zehn zur Besprechung
        wollen wir uns treffen
        hast du Lust etwas zu unternehmen
        gehen wir zusammen essen
        ich möchte dich sehen
        lass uns ausgehen
        treffen wir uns heute Abend
        gehst du mit mir spazieren
        kommst du heute vorbei
        ich lade dich zum Essen ein
        wann treffen wir uns das nächste Mal
        darf ich dich besuchen
        ich möchte Zeit mit dir verbringen
        ein Abend nur für uns
        was trinken gehen am Wochenende
        ich will dich unbedingt bald sehen
    """, "AVAILABLE" to """
        was machst du heute Abend
        bist du am Wochenende frei
        hast du nachher Zeit
        klappt es am Dienstag
        geht es am Mittwoch bei dir
        passt dir der Termin
        hast du am Montag Zeit
        bist du am Abend frei
        ginge auch Freitag
        wäre dir der Nachmittag recht
    """, "POSTPONE" to """
        wir machen es lieber am nächsten Tag
        lieber einen Tag später
        können wir den Termin verschieben
        lass uns das verlegen
        machen wir es ein anderes Mal
        geht es auch einen Tag später
        ich verspäte mich
        ich komme später als geplant
        ich bin zu spät dran
        es wird bei mir später
        verlegen wir das auf die nächste Woche
        ich brauche noch etwas mehr Zeit
        geben Sie mir noch einen Tag
    """, "CANCEL" to """
        das wird heute nichts mehr
        ich bin morgen verhindert
        ich kann nicht zum Unterricht kommen
        ich muss leider absagen
        das Treffen fällt aus
        ich kann doch nicht kommen
        daraus wird nichts
        heute geht es bei mir nicht
        ich komme heute nicht
        vergiss das Treffen
        mir ist etwas dazwischengekommen
        ich schaffe es nicht zu unserem Treffen
        der Termin ist gestrichen
        morgen klappt es bei mir nicht
        ich habe leider keine Zeit
    """, "AFFECTION" to """
        ich denke oft an dich
        du bist etwas Besonderes
        ich bin froh dass ich dich habe
        gut dass es Menschen wie dich gibt
        du bedeutest mir alles
        ich mag dich sehr
        bei dir fühle ich mich zu Hause
        ich bin gern mit dir zusammen
        mein Herz schlägt für dich
        es ist schön dich zu kennen
    """, "RELATION" to """
        was denkst du über uns
        meinst du das wird etwas mit uns
        wir sollten nur Freunde sein
        was ist das zwischen uns
        was sind wir füreinander
        was bin ich für dich
        sind wir ein Paar
        wie stehst du zu mir
        was empfindest du für mich
        haben wir beide eine gemeinsame Zukunft
        ich will mehr als Freundschaft
        ich möchte dass wir nur Freunde sind
        bin ich dir zu viel
        gehe ich dir auf die Nerven
        sind wir noch Freunde
        wie soll es mit uns weitergehen
    """, "MEMORY" to """
        weißt du noch damals
        erinnerst du dich an den Abend
        denkst du noch an unseren Ausflug
        der Abend mit dir war wunderschön
        gestern war richtig schön
        das war ein schöner Abend
        ich denke gern an gestern zurück
        weißt du noch wie wir uns kennengelernt haben
    """, "WORRY" to """
        ich mache mir Sorgen
        ich fühle mich verloren
        ich habe Angst
        niemand ist für mich da
        mir wird das alles zu viel
        ich kann nicht mehr
        ich weiß nicht wo mir der Kopf steht
        das macht mich fertig
        ich fühle mich einsam
        ich bin traurig
        mir geht es nicht gut
        das hat mir wehgetan
        deine Worte haben mich verletzt
        ich halte das nicht mehr aus
        ich habe Angst was morgen kommt
        ich fürchte mich vor dem Einsatz
        ich bin am Ende meiner Kräfte
        ich mache mir Gedanken um dich
        ich habe alles falsch gemacht
    """, "APOLOGY" to """
        ich habe einen Fehler gemacht
        ich habe Unsinn gemacht und es tut mir leid
        das hätte ich nicht sagen dürfen
        ich war gemein zu dir
        verzeih mir bitte
        ich wollte dich nicht verletzen
        ich habe überreagiert
    """, "COMPLIMENT" to """
        du machst das wirklich gut
        ich vertraue auf dich
        ich zähle auf dich
        du erfüllst mich mit Stolz
        das hast du gut gemacht
        das hast du super hinbekommen
        starke Leistung
        ich bin beeindruckt
        saubere Arbeit
        du kannst stolz auf dich sein
        ich bin stolz auf dich
        auf dich ist Verlass
        ich weiß dass ich mich auf dich verlassen kann
        das war hervorragend von dir
        niemand macht das besser als du
    """, "THANKS" to """
        ich danke dir für alles
        danke dass du da bist
        danke fürs Kommen
        vielen Dank für deine Hilfe
        ich weiß das zu schätzen
        danke für die Mühe
        danke dass du mir zugehört hast
    """, "FAREWELL" to """
        schlaf gut und träum etwas Schönes
        also bis morgen
        wir sehen uns morgen
        bis zum nächsten Mal
        ich muss jetzt los
        gute Nacht und schlaf gut
        träum schön
        süße Träume
        leb wohl
        mach es gut
        bis nachher
    """, "GREETING" to """
        schönen guten Morgen
        hallo da bin ich
        na wie gehts
        guten Abend zusammen
        ich grüße dich
    """, "RETURN" to """
        ich bin zurück
        ich bin wieder da
        gerade angekommen
        ich bin gut zu Hause angekommen
        wir sind wieder im Hafen
        melde mich zurück
        zurück vom Einsatz
        ich melde mich zurück zum Dienst
    """, "HELP" to """
        ich brauche deine Hilfe
        kannst du mir beistehen
        hilfst du mir dabei
        ich komme allein nicht weiter
        könntest du mich unterstützen
    """, "ADVICE" to """
        was sagen Sie dazu was sollen wir tun
        ich bin ratlos
        was hat jetzt Vorrang
        wie schätzen Sie die Sache ein
        was rätst du mir
        was würdest du an meiner Stelle tun
        ich brauche deinen Rat
        was soll ich tun
        was empfiehlst du
        was schlägst du vor
        wie würdest du entscheiden
        haben Sie einen Vorschlag
        was wäre jetzt das Klügste
        ist das eine gute Idee
        wäre es klug das zu tun
        ich weiß nicht wie ich mich entscheiden soll
        was sollte zuerst erledigt werden
        was ist im Moment am wichtigsten
        womit sollen wir anfangen
    """, "OPINION" to """
        kennen Sie diese Person
        was für ein Mensch ist das
        sehen Sie das auch so
        bist du damit zufrieden
        wie gefällt dir das
        wie denkst du darüber
        was meinst du dazu
        was hältst du von der Sache
        wie findest du meine Entscheidung
        gefällt dir die Idee
        haben Sie Einwände
        gibt es bei Ihnen Bedenken
        haben Sie Zweifel
        stimmen Sie mir zu
        sind Sie anderer Ansicht
        bist du damit einverstanden
        was ist deine ehrliche Meinung
        da bin ich nicht deiner Meinung
        das sehe ich anders
    """, "YES" to """
        ja gern
        ich bin dabei
        abgemacht
        einverstanden machen wir
        auf jeden Fall
        klar doch
        so machen wir es
        sehr gern ich freue mich
    """, "NO" to """
        lass mich zufrieden
        ich will jetzt allein sein
        ich bin dagegen
        nein danke
        lieber nicht
        lass es gut sein
        nein lass mal
        das will ich nicht
        auf keinen Fall
        damit bin ich nicht zufrieden
        das genügt mir nicht
        das reicht mir so nicht
        das lehne ich ab
        kommt nicht in Frage
        lass mich bitte allein
        hör auf damit
        greif nicht an
        führen Sie den Befehl nicht aus
        der Befehl ist aufgehoben
        der Einsatz ist abgesagt
        wir greifen nicht an
        der Angriff findet nicht statt
    """, "HOLD" to """
        alle Schiffe halten Position
        die Flotte rührt sich nicht
        wir verschieben den Angriff
        ohne mich passiert nichts
        warten Sie auf mein Kommando
        warten Sie noch
        halten Sie die Stellung bis ich mich melde
        alle bleiben auf ihren Positionen
        niemand bewegt sich ohne Befehl
        die Schiffe bleiben hier
        der Start wird verschoben
        wir warten noch mit dem Angriff
        keiner verlässt den Orbit
        wir halten die Position
        Aufbruch erst auf mein Zeichen
    """, "ACK" to """
        verstanden
        zu Befehl
        jawohl ich kümmere mich
        wird erledigt
        alles klar
        ich habe verstanden
        geht in Ordnung
        ich übernehme das
        ich mache das
        in Ordnung so machen wir es
    """, "MORE" to """
        erzähl weiter
        und was noch
        gibt es sonst noch etwas
        sonst noch Punkte
        machen Sie weiter ich höre
        was kommt danach
        ich will mehr darüber wissen
        berichten Sie weiter
        ist das alles
    """, "WHY" to """
        wie kommst du darauf
        aus welchem Grund
        warum hast du das gemacht
        was war der Grund dafür
        erklär mir das
        wie konnte das passieren
        kannst du mir das erklären
    """, "WHEN" to """
        wann kommen wir an
        wann erreichen wir das Ziel
        wann ist es so weit
        wie lange noch
        ab wann geht es los
        wann sind wir da
    """, "WHO" to """
        wer leitet den Einsatz
        wer fliegt die Patrouille
        wer ist dafür verantwortlich
        wer hat das angeordnet
        wer führt den Verband
        wer hat hier das Kommando
        wer war das
        wer ist das
        wer ist für mich zuständig
        an wen kann ich mich wenden
        wen haben Sie damit betraut
    """, "NEWS" to """
        was gibt es Neues
        irgendwelche Neuigkeiten
        was ist passiert während ich weg war
        habe ich etwas verpasst
        ist etwas vorgefallen
        was erzählt man sich
    """, "FRONT" to """
        welche Welten sind in Gefahr
        wo braucht man uns am dringendsten
        wie sieht es an der Front aus
        wo wird gekämpft
        welche Systeme sind in Gefahr
        wo steht der Feind
        wo greift der Gegner an
        gibt es Feindbewegungen
        welche Planeten werden angegriffen
        haben wir Kontakt zum Feind
        wo ist die Lage am schlimmsten
        wo sind die Separatisten am stärksten
        sind feindliche Schiffe in der Nähe
    """, "STATUS" to """
        wie ist die Verfassung der Flotte
        wo befindet sich die Flotte
        Bericht zur Lage
        Status
        Zustand der Schiffe
        wie ist der Zustand der Schiffe
        Bericht bitte
        Statusbericht
        geben Sie mir einen Überblick
        wie steht es um den Verband
        sind die Schiffe bereit
        wie viele Schiffe haben wir
        wie viele Schiffe sind bereit
        ist der Verband kampfbereit
        zeigen Sie mir die Bereitschaft
        in welcher Verfassung sind unsere Schiffe
    """, "OUTCOME" to """
        melde Einsatz abgeschlossen
        wir haben es geschafft der Einsatz ist zu Ende
        wie ist die letzte Schlacht verlaufen
        haben wir gesiegt
        wie ist es ausgegangen
        was kam dabei heraus
        haben wir den Kampf gewonnen
        wie hoch sind die Verluste
        wie viele haben wir verloren
        war der Einsatz erfolgreich
        was ist aus dem Auftrag geworden
        wie lief die letzte Mission
        der Auftrag ist abgeschlossen
        Mission erfüllt
        der Einsatz ist vorbei
        ich habe den Auftrag ausgeführt
    """, "TASKS" to """
        welche Aufträge sind offen
        woran arbeitet der Stab
        was läuft gerade alles
        gibt es laufende Einsätze
        wer kümmert sich gerade worum
        welche Aufgaben sind noch nicht erledigt
    """, "EXPECT" to """
        ich bitte um einen Auftrag
        welche Aufgabe bekomme ich
        neue Befehle bitte
        was soll ich als Nächstes tun
        was sind meine Befehle
        ich erwarte Ihre Befehle
        haben Sie Arbeit für mich
        gibt es etwas für mich zu tun
        was verlangen Sie von mir
        ich stehe zur Verfügung
        ich bin bereit für einen neuen Auftrag
        wie lautet mein Auftrag
        welche Befehle haben Sie für mich
        ich melde mich wie befohlen
    """, "JUDGE" to """
        wie beurteilen Sie mich
        waren Sie mit mir zufrieden
        wie habe ich mich geschlagen
        wo muss ich besser werden
        was mache ich falsch
        habe ich Fehler gemacht
        wie bewerten Sie meinen Dienst
        bin ich gut genug
    """, "CAREER" to """
        wie stehen die Aussichten für meinen Aufstieg
        werde ich bald befördert
        wie komme ich weiter
        wann bekomme ich einen höheren Rang
        ich will aufsteigen
        habe ich Aussicht auf eine Beförderung
        ich möchte einen anderen Posten
        ich will mich versetzen lassen
        ich bitte um meine Versetzung
        gibt es eine freie Stelle für mich
        wie wird man Kapitän
    """, "TRAINING" to """
        wie gut kommst du mit dem Lernen voran
        was fehlt dir noch zum Abschluss
        welche Fähigkeiten musst du verbessern
        was kommt als Nächstes in der Ausbildung
        wie läuft deine Ausbildung
        hast du Fortschritte gemacht
        wo hast du noch Schwierigkeiten
        was fällt dir noch schwer
        was musst du noch lernen
        welches Thema liegt dir nicht
        hat dir die Übung etwas gebracht
        was hast du aus der Lektion mitgenommen
        wie war die letzte Übung für dich
        fühlst du dich der Prüfung gewachsen
        glaubst du dass du bestehst
        wann ist deine Prüfung
        was möchtest du als Nächstes üben
        bist du gut vorangekommen
        worin musst du besser werden
    """, "PLANS" to """
        welche Schritte planen Sie
        was unternehmen Sie jetzt
        was hast du vor
        was sind deine Pläne
        was machst du nächste Woche
        was planst du
        wie geht es jetzt weiter
        wie sehen Ihre nächsten Schritte aus
        was haben Sie als Nächstes vor
    """, "GOALS" to """
        was sind deine Ziele
        wovon träumst du
        was willst du im Leben erreichen
        was möchtest du einmal werden
        wo siehst du dich in zehn Jahren
        was ist dein größter Wunsch
    """, "HOBBY" to """
        bäckst du gern
        siehst du gern Filme
        was unternimmst du am liebsten
        was isst und trinkst du gern
        was machst du in deiner Freizeit
        hast du ein Hobby
        womit entspannst du dich
        was tust du gern
        liest du gern
        welche Musik hörst du
        magst du Tiere
        spielst du ein Instrument
        treibst du Sport
        was macht dir am meisten Spaß
        welche Bücher gefallen dir
        tanzt du gern
        welche Geschichten magst du
    """, "WHO_CAN" to """
        wer ist frei
        wer steht zur Verfügung
        wer eignet sich dafür
        wen schlagen Sie als Führung vor
        wer könnte das Kommando übernehmen
        können Sie die Führung übernehmen
        könnten Sie den Auftrag übernehmen
        wen kann ich einsetzen
        wer von den Leuten hat gerade nichts zu tun
        übernehmen Sie das selbst
    """, "PRIORITY" to """
        das hat Vorrang
        zuerst die Reparaturen
        kümmern Sie sich zuerst um die Vorräte
        bevor wir aufbrechen müssen die Schiffe repariert werden
        erst wenn alles repariert ist geht es weiter
        ich will zuerst die Schäden beseitigt haben
        die Schiffe müssen bis morgen bereit sein
        Treibstoff ist jetzt am wichtigsten
        die Leute kommen zuerst
        vor allem brauchen wir Nachschub
    """, "COUNCIL" to """
        sitzt du auch in dem Gremium
        bist du Mitglied im Ausschuss
        stimmst du für mich
        darf ich auf deine Stimme zählen
        wie weit sind die Gespräche mit der anderen Seite
        was gibt es Neues aus dem Ausschuss
        wie steht mein Antrag
        wird meine Petition angenommen
        wann stimmt der Ausschuss ab
        wie ist die Abstimmung ausgegangen
        wer sitzt im Ausschuss
        was hat der Rat beschlossen
        wirst du für meinen Antrag stimmen
        bist du für oder gegen den Antrag
        wie stehen die Mehrheiten
        was macht der Senat
        arbeitest du für den Ausschuss
        wie läuft das Abkommen
        was ist mit dem Handelsabkommen
        kommen die Verhandlungen voran
        hält die Waffenruhe
        wie viel Geld hat der Ausschuss noch
        können wir mit der Gegenseite verhandeln
    """, "DIPLOMACY" to """
        wer kontrolliert welche Welten
        wie sind die Beziehungen zu den Neutralen
        ist Frieden möglich
        reden wir mit den Separatisten
        wie ist die politische Lage
        auf wessen Seite steht das System
    """, "INSULT" to """
        das war schwach
        ich hatte mehr von Ihnen erwartet
        lass mich in Frieden
        du nervst
        du bist unmöglich
        halt dich da raus
        das war eine schwache Leistung
        ich bin enttäuscht von dir
        du hast versagt
        verschwinde
    """, "CONGRATULATE" to """
        herzlichen Glückwunsch
        ich gratuliere dir
        alles Liebe zum Geburtstag
        Glückwunsch zur Beförderung
    """, "CLARIFY" to """
        wie bitte
        das habe ich nicht verstanden
        sagen Sie das noch einmal
        kannst du das wiederholen
        was genau meinst du
        ich verstehe nicht was du meinst
    """,
    "TALK:sleep" to """
        guten Morgen hast du gut geschlafen
        hast du gut geschlafen
        schläfst du schlecht
        kannst du nachts schlafen
        wie war deine Nacht
        hattest du Albträume
        bekommst du genug Schlaf
    """, "TALK:rest" to """
        hab Geduld mit dir
        überfordere dich nicht
        ruh dich endlich aus
        nimm dir eine Pause
        überanstreng dich nicht
        du brauchst Ruhe
        leg dich hin
        schone dich
        sei nicht so streng mit dir
    """, "TALK:miss" to """
        ich vermisse dich
        ohne dich ist es leer hier
        habe ich dir gefehlt
        fehle ich dir
        du fehlst hier
        ich wünschte du wärst hier
    """, "TALK:angry" to """
        bist du sauer
        bist du noch wütend auf mich
        habe ich etwas Falsches gesagt
        nimmst du mir das übel
        ist zwischen uns alles in Ordnung
    """, "TALK:vent" to """
        ich habe die Nase voll
        heute ging alles schief
        das war ein furchtbarer Tag
        mich regt das alles auf
        so ein Mist
        ich bin völlig fertig
        mir reicht es
    """, "TALK:family" to """
        hast du Familie
        was machen deine Eltern
        lebt deine Mutter noch
        siehst du deine Familie oft
        erzähl mir von deinen Eltern
    """, "TALK:later" to """
        schreib mir wenn du angekommen bist
        melde dich sobald du kannst
        gib Bescheid wenn du da bist
        sag mir dann wie es war
        ich melde mich später
    """, "TALK:hope" to """
        ich hoffe der Krieg endet bald
        gutes Gelingen
        viel Erfolg bei der Sache
        hoffentlich geht alles gut
        ich hoffe das Beste
        wünsch mir Glück
        drück uns die Daumen
        viel Glück
        ich wünsche Ihnen viel Erfolg
        möge alles gelingen
    """, "TALK:cheer" to """
        du schaffst das
        gib nicht auf
        Kopf hoch das wird wieder
        ich glaube fest an dich
        zusammen schaffen wir das
        gemeinsam sind wir stark
        halten Sie durch
        vertrau auf dich
        hab ein wenig Geduld mit dir selbst
        nur Mut
    """, "TALK:believe" to """
        traust du mir das zu
        hast du Vertrauen in mich
        glaubst du dass ich das kann
        vertraust du mir
        denkst du ich schaffe das
    """, "TALK:ready" to """
        lohnt es sich das System zu halten
        sind wir ihnen überlegen
        haben wir genug Schiffe für einen Angriff
        sind wir stark genug für einen Angriff
        können wir das System halten
        haben wir gegen den Feind eine Chance
        können wir gewinnen
        reichen unsere Kräfte dafür
        trauen Sie dem Verband das zu
        schaffen wir das mit diesen Schiffen
        sollten wir jetzt angreifen
        wäre ein Angriff jetzt sinnvoll
        fühlst du dich dem gewachsen
        bist du bereit dafür
        sind Sie bereit
    """, "TALK:against" to """
        was ist das Risiko
        was könnte schiefgehen
        welche Gefahren gibt es
        was spricht dagegen
        gibt es Gründe es nicht zu tun
    """, "TALK:abort" to """
        brechen Sie ab
        Abbruch
        kehren Sie sofort um
        drehen Sie um
        ziehen Sie sich zurück
        Rückzug
        blasen Sie das ab
        alle zurück
        der Befehl wird zurückgenommen
    """, "TALK:morale" to """
        wie geht es der Mannschaft
        wie ist die Stimmung in der Truppe
        sind die Leute erschöpft
        haben die Leute genug Ruhe
        ist die Besatzung zufrieden
        wie halten sich die Soldaten
    """, "TALK:crewtrouble" to """
        ist etwas Ungewöhnliches passiert
        gab es besondere Vorkommnisse
        gab es Ärger an Bord
        sind Unfälle passiert
        gibt es Verletzte
        ist an Bord etwas passiert
        gibt es Streit in der Mannschaft
    """, "TALK:needs" to """
        wir brauchen sofort Unterstützung
        was brauchst du
        was fehlt dir
        kann ich etwas für Sie tun
        womit kann ich helfen
        was benötigen Sie
        woran fehlt es
    """, "TALK:doing" to """
        wie ist die Lage bei Ihnen
        brauchen Sie Unterstützung von uns
        schildern Sie mir Ihre Lage
        wie kommen Sie zurecht
        wie sieht es bei Ihnen aus
        halten Sie noch durch
        wie lange halten Sie das noch aus
        wie steht es an Ihrer Front
        brauchen Sie Hilfe
        werden Sie angegriffen
    """, "TALK:stores" to """
        reichen die Vorräte
        wie voll sind die Lager
        uns gehen die Vorräte aus
        die Lager sind leer
        haben wir genug zu essen
    """, "TALK:fuel" to """
        wie lange kommen wir mit dem Treibstoff hin
        wie viel Treibstoff haben wir
        reicht der Treibstoff noch
        sind die Tanks voll
        wie weit kommen wir mit dem Treibstoff
    """, "TALK:travel" to """
        wie weit ist es dorthin
        wie lange fliegen wir
        wie lange dauert der Flug
        wie viele Stunden sind es bis zum Ziel
        wie weit ist der Weg
    """, "TALK:losses" to """
        wie viele sind gefallen
    """, "TALK:blame" to """
        das ist meine Schuld
        ich nehme das auf mich
        das habe ich zu verantworten
        ich habe es vermasselt
        ich habe Mist gebaut
        ich habe es verbockt
    """, "TALK:avoid" to """
        was hätten wir anders machen können
        wo lag der Fehler
        was ist schiefgelaufen
        was habe ich falsch gemacht
        hätten wir das verhindern können
        so etwas darf nicht noch einmal passieren
    """, "TALK:holiday" to """
        ich möchte ein paar Tage Pause vom Dienst
        ich brauche Zeit für mich weg vom Dienst
        ich hätte gern Urlaub
        darf ich ein paar Tage freinehmen
        ich brauche eine Auszeit
        wann habe ich frei
        ich möchte für einige Tage weg
    """, "TALK:talkmore" to """
        darf ich ehrlich sein
        ich möchte mit dir reden
        hast du einen Moment für mich
        kann ich dich kurz sprechen
        ich muss dir etwas sagen
        wir müssen reden
        erlauben Sie mir ein offenes Wort
    """, "TALK:warend" to """
        wann hört der Krieg auf
        wird es je Frieden geben
        ich habe den Krieg satt
        ich wünschte der Krieg wäre zu Ende
        gibt es Hoffnung auf Frieden
    """, "TALK:careful" to """
        pass auf dich auf
        sei vorsichtig
        komm heil zurück
        bring dich nicht in Gefahr
        gib auf dich acht
    """, "TALK:bored" to """
        hier ist nichts los
        ich langweile mich
        mir fällt die Decke auf den Kopf
    """, "TALK:joke" to """
        erzähl mir einen Witz
        bring mich zum Lachen
        sag etwas Lustiges
        kennst du einen guten Witz
    """, "TALK:eaten" to """
        was gab es zu essen
        hast du heute etwas gegessen
        hast du Hunger
        isst du genug
    """, "TALK:force" to """
        spürst du die Macht
        vertraue der Macht
        höre auf die Macht
        was sagt dir die Macht
        folge deinem Gefühl
        lass dich von der Macht leiten
    """, "TALK:loveme" to """
        hast du mich lieb
        liebst du mich noch
        sag dass du mich liebst
    """, "TALK:help.offer" to """
        kann ich dir helfen
        ich helfe dir gern
        soll ich dir etwas abnehmen
        ich bin für dich da
        brauchst du Unterstützung
    """, "TALK:promise" to """
        ich verspreche es dir
        versprich es mir
        du hast es versprochen
        ich halte mein Wort
        was hattest du mir zugesagt
    """, "TALK:dismiss" to """
        das wäre alles
        Sie können gehen
        machen Sie weiter wie bisher
        wegtreten
        fortfahren
        fahren Sie bitte damit fort
        zurück an die Arbeit
    """, "TALK:handle" to """
        kümmern Sie sich darum
        regeln Sie das
        erledigen Sie das für mich
    """, "TALK:work" to """
        wie läuft der Dienst
        hast du viel zu tun
        wie ist deine Arbeit
        was macht die Arbeit
        kommst du mit deiner Arbeit voran
    """,
)

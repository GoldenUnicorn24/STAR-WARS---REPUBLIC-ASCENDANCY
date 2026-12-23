package ascendancy.simulation.ai

/**
 * Written for 1.2.0: the three practice lists of this version and everyday sentences around what they had shown to be weak. Own sentences. The measuring sets holdout/v110.tsv and
 * holdout/v120.tsv are not part of it, HoldoutV120Test compares every line.
 */
internal val examplesV120: Map<String, String> = mapOf(
    "ABOUT" to """
        Wie heißt du nochmal mit Nachnamen?
        Unter welchem Namen führe ich Sie in der Liste?
        Welchen Dienstgrad haben Sie?
        Was ist Ihr Rang?
        Welchen Rang bekleiden Sie eigentlich?
        Welches Schiff kommandieren Sie?
        Wie alt bist du inzwischen?
        Darf ich fragen, wie alt Sie sind?
        Auf wessen Seite stehen Sie?
        Für wen arbeitest du eigentlich?
        Wie heißen Sie und welchen Rang haben Sie?
        Erzähl mal was über dich
        Was hast du früher gemacht, bevor du hier warst?
        Sag mir bitte noch mal deinen Namen
        Mit wem habe ich das Vergnügen?
        Als was dienen Sie hier?
        Seit wann führen Sie Ihr Schiff?
        Und Ihr Dienstgrad?
        Darf ich Ihr Alter erfahren?
        Dienen Sie der Republik?
        Wie alt ist Personenname?
        Welchen Rang hat Personenname?
        Welches Schiff gehört Ihnen?
        Bin ich mit einer KI verbunden?
        Wer bist du und was machst du hier?
        Verrätst du mir, wie alt du bist?
        Wie darf ich Sie ansprechen?
        Welche Position haben Sie inne?
        Zu welcher Seite gehören Sie?
    """,
    "ACK" to """
        Ich melde Vollzug
        ist notiert
        gut zu wissen
        so machen wir es
        geht klar
        das ist erledigt
        alles angekommen
        verstanden Ende
        habe ich gelesen
        Auftrag ausgeführt
        zur Kenntnis genommen
    """,
    "ADVICE" to """
        Sollten wir die Schilde vorher reparieren?
        Du musst geduldiger werden
        was schlagen Sie vor
        wie würden Sie vorgehen
        was halten Sie für klug
        lohnt sich ein Angriff
        welchen Weg sollen wir nehmen
        wozu würdest du mir raten
        ist das eine gute Idee
        was wäre der nächste Schritt
        sollte ich warten oder handeln
    """,
    "AFFECTION" to """
        Du hast mir gefehlt
        Ich kann dich gut leiden
        ich hab dich echt gern
        du bedeutest mir viel
        ich mag dich wirklich
        ich habe dich gern um mich
        bei dir fühle ich mich wohl
        du bist mir ans Herz gewachsen
        ich bin froh dass es dich gibt
        mit dir ist alles leichter
    """,
    "APOLOGY" to """
    """,
    "AVAILABLE" to """
        Es ist nicht so, dass ich keine Zeit hätte
        hast du heute frei
        wann hast du Zeit für mich
        bist du morgen erreichbar
        passt es dir gerade
        habe ich dich bei etwas gestört
    """,
    "CANCEL" to """
        ich muss unser Treffen absagen
        unser Abend fällt leider aus
        ich schaffe es doch nicht zu unserem Treffen
        streich den Termin bitte
        wir müssen die Verabredung absagen
    """,
    "CAREER" to """
        Wann werde ich befördert?
    """,
    "COMFORT" to """
        Ruh dich heute aus
        Kopf hoch
        du bist nicht allein
        ich stehe hinter dir
        das hast du nicht verdient
        nimm es dir nicht so zu Herzen
        wir kriegen das zusammen hin
        ich bleibe bei dir
    """,
    "COMPLIMENT" to """
        Ich bin mit deinem Fortschritt zufrieden
    """,
    "CONGRATULATE" to """
        Glückwunsch zur Beförderung!
    """,
    "COUNCIL" to """
        Wie steht es im Rat um meine Vorlage?
        Wann wird abgestimmt?
        Welche Partei stellt den Kanzler?
        Wer führt den Senat?
        wer führt den Senat
        wer sitzt im Ausschuss
        welche Mehrheit haben wir
        wie stimmen die anderen
        ist die Vorlage durch
        wer ist dagegen
        wie viele Stimmen fehlen
        was sagt der Kanzler dazu
        wer stellt die Mehrheit
    """,
    "CREW" to """
        Wir brauchen Ersatz für die Gefallenen
    """,
    "ECONOMY" to """
        Wie viel Geld steht auf dem Dienstkonto?
    """,
    "EXPECT" to """
        Was erwarten Sie von mir?
        Haben Sie einen Auftrag für mich?
        was wird von mir verlangt
        welche Erwartungen haben Sie
        woran messen Sie mich
        was soll ich als Nächstes tun
        haben Sie Weisungen für mich
        gibt es Arbeit für mich
        ich stehe zu Ihrer Verfügung
    """,
    "FAREWELL" to """
        Schlaf gut und bis bald
    """,
    "FRONT" to """
        Wo wird gerade gekämpft?
        Reicht unsere Stärke für Ortsname?
    """,
    "GREETING" to """
    """,
    "HELP" to """
        Sag Bescheid, falls du etwas brauchst
        Ich hätte da eine Frage
    """,
    "HOBBY" to """
        Was machst du in deiner Freizeit?
        Ich mag keine Partys
        Kannst du Klavier spielen?
        spielst du ein Instrument
        machst du Sport
        liest du gern
        was machst du zum Ausgleich
        magst du Tiere
        malst du noch
        womit vertreibst du dir die Zeit
        hörst du gern Musik
    """,
    "HOLD" to """
        Bitte noch nicht auslaufen
        Ich will keinen Angriff, solange die Reserve fehlt
        Greifen Sie auf keinen Fall Ortsname an
        Nicht reparieren, wir brauchen das Schiff sofort
        Unter keinen Umständen landen
        Ich habe nicht vor, Ortsname anzugreifen
        Wir greifen Ortsname nicht an, verstanden?
        Der Verband soll Ortsname nicht verlassen
        Es wird heute nicht gestartet
        Kein Schiff verlässt den Orbit
        keiner bricht heute auf
        heute startet niemand
        es wird vorerst nicht geflogen
        kein Verband verlässt das System
        niemand rührt sich ohne mein Wort
        wir bleiben wo wir sind
        der Einsatz ruht bis morgen
        vorläufig keine weiteren Flüge
        das Schiff bleibt im Dock
        alle bleiben auf Position
        wir warten auf die Reserve
        den Angriff verschieben wir auf unbestimmte Zeit
        der Verband hält sich nur bereit
    """,
    "HOUSEHOLD" to """
        Wollen wir zusammenziehen?
        Bei wem wohnst du?
    """,
    "JUDGE" to """
        Wie beurteilen Sie meine Arbeit bisher?
        Ich habe Zweifel, ob du bereit bist
        sind Sie mit mir zufrieden
        war das in Ordnung so
        habe ich es richtig gemacht
        was sagen Sie zu meiner Leistung
        wie habe ich mich geschlagen
        bin ich gut genug
    """,
    "LOCATION" to """
        Wo befinden Sie sich zurzeit?
        Wo sind Sie und was brauchen Sie?
        In welcher Stadt bist du grad?
        Ihre Position bitte
    """,
    "MEET" to """
        Morgen früh trainieren wir mit dem Lichtschwert
        Heute nicht, aber morgen um 18 Uhr gern
        Willst du heute mit mir meditieren?
        darf ich mich anschließen
        darf ich dich begleiten
        dann komme ich zu dir
        ich komme bei dir vorbei
        ich hole dich ab
        soll ich dich abholen
        nimmst du mich mit
        ich bringe etwas zu essen mit
        lass uns zusammen hingehen
        wollen wir das zusammen machen
        bist du dabei wenn ich morgen ausgehe
        komm doch einfach zu mir
        treffen wir uns am Hafen
        hättest du Lust auf einen Ausflug
        ich würde dich gern wiedersehen
        gehen wir ein Stück zusammen
        sehen wir uns nach deiner Schicht
        ich möchte dich einladen
        darf ich dich zum Essen einladen
        trinken wir nachher etwas zusammen
    """,
    "MEMORY" to """
        Seit wann kennen wir uns?
        Weißt du noch, was wir letzte Woche gemacht haben?
        Was haben wir zuletzt zusammen erlebt?
        Ich habe heute an unseren letzten Abend gedacht
        ich denke oft an unseren Abend
        der letzte Abend war schön
        ich musste an damals denken
        das erinnert mich an unser Essen
        weißt du noch wie wir gelacht haben
        unser Spaziergang geht mir nicht aus dem Kopf
        was war dein schönster Moment mit mir
        erzähl mir noch einmal von damals
        was ist dir von unserem Treffen geblieben
        wann haben wir uns zuletzt gesehen
    """,
    "MISSION" to """
        Klären Sie bitte Ortsname auf
        Ortsname patrouillieren, sobald möglich
    """,
    "MORE" to """
        und weiter
        erzähl weiter
        was noch
        geht es etwas ausführlicher
        ich will alles wissen
        kannst du das genauer sagen
        und was geschah dann
        noch etwas
    """,
    "NEWS" to """
        was tut sich in der Galaxis
        gibt es Neues von der Front
        was wird so geredet
        hast du etwas gehört
        was steht im Holonet
    """,
    "NO" to """
        Ich will heute niemanden sehen
        Ich hab nicht gesagt, dass ich komme
        Kein Interesse, danke
        Lass mich bitte in Ruhe
        Übermorgen? Nein, da habe ich Dienst
        lieber nicht
        das möchte ich nicht
        dafür habe ich gerade keinen Kopf
        heute wird das nichts mehr
        ich komme nicht mit
        das kommt nicht in Frage
        ich habe keine Lust dazu
        danke aber nein
        ohne mich
        das lassen wir
    """,
    "OPERATION" to """
        Haben Sie Ortsname schon aufgeklärt?
    """,
    "OPINION" to """
        Kennst du Personenname?
        was hältst du von Personenname
        magst du Personenname
        kann man Personenname trauen
        ist Personenname zuverlässig
        wie findest du Personenname
    """,
    "OUTCOME" to """
        haben wir das Gefecht gewonnen
        wie ist der Einsatz ausgegangen
        was hat die Aufklärung ergeben
        hat es sich gelohnt
        ist der Konvoi angekommen
        was kam bei der Patrouille heraus
        wie viele haben wir verloren
        gab es Verluste
    """,
    "PLANS" to """
        Was haben Sie heute noch vor, und wer vertritt Sie?
        was hast du morgen vor
        was machst du nach dem Dienst
        wie sieht dein Tag morgen aus
        was planst du für die Woche
        hast du am Wochenende schon etwas vor
    """,
    "POSTPONE" to """
        Morgen passt mir gar nicht, wie wäre es am Tag danach?
        Morgen nicht, lieber am Freitag
        Nicht um acht, sondern um neun Uhr
        können wir den Termin verlegen
        geht es auch einen Tag später
        lass uns das auf nächste Woche schieben
        eine Stunde später wäre besser
        mir passt es am Abend besser als am Mittag
    """,
    "PRIORITY" to """
        Was hat im Moment Vorrang?
        was hat Vorrang
        was muss zuerst passieren
        womit fangen wir an
        was ist am dringendsten
        was sollte ich zuerst erledigen
        was brennt am meisten
        worum kümmern wir uns zuerst
    """,
    "RELATION" to """
        Was sind wir eigentlich füreinander?
        wie stehst du eigentlich zu mir
        vertraust du mir
        sind wir noch Freunde
        was bin ich für dich
        bist du mir wohlgesonnen
        was verbindet uns
        stehen wir uns nahe
    """,
    "REPAIR" to """
        Lassen Sie das Schiff in die Werft bringen
        bringen Sie die Schiffe in Ordnung
        lassen Sie die Schäden beheben
        setzen Sie das Schiff instand
        das Schiff muss in die Werft
    """,
    "SMALLTALK" to """
        schönes Wetter heute
        was für ein Tag
        ich wollte nur kurz schreiben
        mir ist langweilig erzähl was
        nichts Besonderes ich wollte nur hallo sagen
        ist ja ruhig hier
    """,
    "STATUS" to """
        Wie viele Schiffe hat Ihr Verband?
        Wie ist die Moral an Bord?
        Haben Sie Verluste zu beklagen?
        Ist Ihr Schiff einsatzbereit, und wo liegt es?
        Wie groß ist die Besatzung Ihres Schiffs?
        Aus wie vielen Schiffen besteht Ihr Verband?
        wie viele Leute sind an Bord
        wie groß ist Ihre Mannschaft
        sind alle Schiffe klar
        wie sieht es mit den Schilden aus
        haben wir noch genug Reserven
        wie ist es um den Verband bestellt
        meldet die Technik etwas
        liegt etwas im Argen
        geben Sie mir einen kurzen Überblick
        was meldet die Brücke
    """,
    "SUPPLY" to """
        Wie lange reicht der Treibstoff?
        der Verband braucht Nachschub
        füllen Sie die Lager auf
        lassen Sie Munition an Bord bringen
        versorgen Sie bitte die Schiffe
    """,
    "TALK:angry" to """
        Das war nicht nett von dir
        Ich bin nicht sauer auf dich
        Bist du mir noch böse?
        bist du mir noch böse
        bist du sauer auf mich
        habe ich dich verärgert
        bist du beleidigt
        zürnst du mir noch
    """,
    "TALK:believe" to """
        Was ist der Sinn des Lebens?
    """,
    "TALK:birthday" to """
        Du hast bald Geburtstag, oder?
    """,
    "TALK:hope" to """
        vielleicht wird es ja noch gut
        morgen sieht die Welt anders aus
        es kann nur besser werden
        irgendwann geht es wieder aufwärts
        das wird schon wieder
        ich hoffe auf bessere Tage
    """,
    "TALK:later" to """
        sag Bescheid wenn etwas ist
        melde dich falls du etwas brauchst
        lass von dir hören
        schreib mir wenn du angekommen bist
        halt mich auf dem Laufenden
    """,
    "TALK:likeme" to """
        kannst du mich leiden
        magst du mich überhaupt
        findest du mich nett
    """,
    "TALK:nice" to """
        das ist lieb von dir
        wie nett von dir
        du bist sehr freundlich
    """,
    "TALK:rest" to """
        leg dich hin
        ruh dich aus
        mach mal Pause
        du solltest dich schonen
        schlaf dich aus
        gönn dir eine Pause
        nimm dir den Abend frei
    """,
    "TALK:talkmore" to """
        Darf ich offen sprechen?
        darf ich offen reden
        darf ich ehrlich sein
        ich hätte eine Frage
        kann ich dich etwas fragen
        darf ich etwas Persönliches fragen
        hast du ein offenes Ohr
    """,
    "TALK:warend" to """
        Glaubst du, der Krieg geht bald zu Ende?
    """,
    "TASKS" to """
        Wofür sind Sie bei uns zuständig?
        Was steht für mich als Nächstes an?
        Was genau ist Ihre Aufgabe bei uns?
        was liegt heute an
        was muss heute noch erledigt werden
        welche Pflichten habe ich
        was steht im Dienstplan
        was habe ich heute zu tun
        habe ich heute noch Termine im Dienst
        worum soll ich mich kümmern
    """,
    "THANKS" to """
        Du brauchst dich nicht zu entschuldigen
        Danke, das genügt mir
    """,
    "TRAINING" to """
        Wie läuft deine Ausbildung?
        Was hast du heute gelernt?
        Hast du Angst vor der Prüfung?
        Was kannst du schon gut?
        wie weit bist du mit der Ausbildung
        was fällt dir beim Lernen schwer
        fühlst du dich bereit für die Prüfung
        was hast du heute geübt
        wie macht sich mein Schüler
        welche Lektion kommt als Nächstes
    """,
    "WELLBEING" to """
        Wie geht es dir, und wo bist du gerade?
        Hallo! Wie war dein Tag, und hast du morgen Zeit?
    """,
    "WHEN" to """
        Welcher Tag ist heute?
        wie lange noch
        wie lange dauert das
        bis wann ist das fertig
        wann genau
        ab wann
        dauert es noch lange
        wann seid ihr da
    """,
    "WHERE" to """
        Wo hält sich Personenname auf?
        wo steckt Personenname
        wo hält sich Personenname auf
        wo finde ich Personenname
        weißt du wo Personenname ist
        ist Personenname noch auf Ortsname
    """,
    "WHO" to """
        Wer ist gerade dein Vorgesetzter?
        Wem sind Sie unterstellt?
        Wer erteilt Ihnen die Befehle?
        Wer ist dein Meister?
        Wer vertritt Sie, wenn Sie ausfallen?
        Wer ist Ihr Chef?
        Wie heißt Ihr Vorgesetzter?
        wer ist eigentlich Personenname
        kennst du Personenname gut
        wer ist bei uns der Dienstälteste
        von wem kommt der Befehl
    """,
    "WHO_CAN" to """
        Wer aus meinem Stab ist frei?
        wer springt für Sie ein
        wer macht das wenn Sie nicht da sind
        wer ist Ihre Vertretung
        wer könnte das für mich erledigen
        wem kann ich das anvertrauen
        wer hat gerade Luft
    """,
    "WHY" to """
        wofür denn
        wozu das
        aus welchem Grund
        was ist der Grund dafür
        wie kommt das
        weswegen
        woran liegt das
    """,
    "WORRY" to """
        Mir geht es heute nicht besonders
        Ich habe schlecht geschlafen
        Ich fühle mich gerade nicht gut
        ich bin heute nicht ich selbst
        mir ist alles zu viel
        ich kriege den Kopf nicht frei
        heute war ein schlimmer Tag
        ich könnte heulen
        mir fehlt die Kraft
        ich fühle mich leer
        ich habe Kopfschmerzen
        ich halte das nicht mehr lange durch
        es läuft gerade alles schief bei mir
        ich mache kein Auge mehr zu
        ich bin am Ende meiner Kräfte
    """,
)

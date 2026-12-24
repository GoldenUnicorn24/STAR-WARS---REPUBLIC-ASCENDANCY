# Funktionen und Wege in 1.3.0

Stand der Oberfläche von 1.3.0. Jede Funktion aus 1.2.0 ist noch da; diese Liste sagt, wo sie jetzt liegt. `NavigationV130Test` öffnet die Seiten hinter „Mehr“, das Lagebild und Personal wirklich, die übrigen Wege werden in den älteren Abläufen gegangen.

## Fünf feste Bereiche

| Bereich | Wofür | In 1.2.0 |
|---|---|---|
| Zentrale | Wer bin ich, wo bin ich, was ist jetzt dran | „Heute“ |
| Galaxis | Karte, Systeme, Front, Kurse | „Galaxis“ |
| Kommando | Zuständigkeit, Stab, Einsätze, Flotten, Truppen, Produktion | „Kommando“ oder „Dienst“, je nach Laufbahn |
| Karriere | Rang, nächster Schritt, Fähigkeiten, Ämter, Geschichte, Konten | „Person“ |
| Mehr | Hilfe, Suche, Begriffe, Politik, Verzeichnisse, Speicherstände, Einstellungen, Hauptmenü | verteilt auf Person, Suche und Kommando |

Das HoloNet (Chats, Menschen, Meldungen, Nachrichten) öffnet sich von überall mit dem Zeichen oben rechts. Es trägt die Zahl der ungelesenen Nachrichten und dienstlichen Meldungen. „Zurück“ führt aus jedem Bereich zuerst zur Zentrale und erst von dort ins Hauptmenü.

## Funktion für Funktion

| Funktion | Weg in 1.2.0 | Weg in 1.3.0 |
|---|---|---|
| Wichtigste Sache | Heute, oben | Zentrale, oben (eine Regel für alle Laufbahnen: `PlayerJourney`) |
| Weitere wartende Sachen | Heute, eigene Karten untereinander | Zentrale, „Außerdem möglich“ (höchstens drei), alle im Lagebild |
| Auftrag: annehmen, Schritte, Abschluss | Heute | Zentrale; auch Kommando, „Zum Auftrag“ |
| Erster Tag mit Begleitung | Heute | Zentrale, fünf Schritte |
| Ankunft ohne Begleitung | gab es nicht | Zentrale, einmal, „Zum Briefing“ |
| Tagesvorschläge | Heute, Dein Tag | Zentrale, „Außerdem möglich“ |
| Zeit weiterlaufen lassen | Heute, Uhr | Zentrale, Uhr oben („Zeit“) |
| Zusammenfassung des Tages | gab es nicht | Zentrale am Morgen, im geführten Spiel |
| Starthilfe mit sieben Schritten | Heute, unten | Mehr, Spielweise und Tagesziele |
| Eigene Verbände, Werften, Dienstkonto | Heute und Kommando | Zentrale, „Dein Verband“; Kommando; Lagebild |
| Brennpunkte an der Front | Heute, Galaxis | Lagebild, Galaxis, Mehr |
| Geschichten und Anliegen, laufende und beendete | Heute | Lagebild; was eine Entscheidung braucht, steht auf der Zentrale |
| Tagesbriefing, letzte 24 Stunden | Heute | Lagebild |
| Gefährten und Partner | Heute, An deiner Seite | Zentrale, Personal |
| Vorgesetzte, Stab, Bekannte | Kontakte, Kommando | Zentrale, Personal |
| Alle Personen mit Suche und Filtern | Kontakte, Menschen | Personal, „Alle Personen“; HoloNet, Menschen |
| Person: anschreiben | Akte, Schreiben | Akte, „Kontakt aufnehmen“ |
| Person: gemeinsamer Dienst | Dienstplan | Akte, „Gemeinsam“; Dienstplan |
| Person: einladen, interagieren, vergleichen | Akte | Akte |
| Privatleben, Quartier, Wohnung | Person | Zentrale, Privatleben; Karriere |
| Dienstplan | Heute, Dienstplan | Zentrale, Dienstplan |
| Training | Person, Fähigkeiten, ganz unten | Karriere, Training, ganz oben; ohne Kommando auch auf der Zentrale |
| Laufbahn, Beförderung, Stellen | Person | Karriere; ohne Kommando auch unter Kommando |
| Stab, Einsätze, Flotten, Truppen, Produktion | Kommando | Kommando; ohne Befehlsgewalt unter „Register einsehen“ |
| Politik und Diplomatie | Person, Kommando | Mehr; Karriere; Kommando |
| Organisationen | Suche, Akten | Mehr; Akten |
| Wirtschaft und Buchungen | Dienstkonto | Mehr; Karriere |
| Chronik | Person | Mehr; Karriere |
| Kanon-Archiv | Suche | Mehr |
| Suche und Befehle | oben rechts | Mehr |
| Begriffe | gab es nicht | Mehr |
| Speicherstände, Einstellungen, Hauptmenü | Person, ganz unten | Mehr |
| Spielweise umstellen | Heute, Starthilfe | Mehr; Einstellungen |

## Was die Zentrale nach oben stellt

1. Gefecht, Angriff auf eigene Truppen, Gefangenschaft, Reise
2. Ankunft und erster Tag
3. laufender Auftrag, sobald etwas zu tun ist
4. Entscheidungen anderer: Begegnung, Anliegen, Antwort im Chat, Rückfrage des Stabs, Geschichte, Ausschuss
5. was schon fest steht: Dienst, Verabredung, ein Auftrag, der gerade nur Zeit braucht
6. ein neuer Auftrag
7. ein Vorschlag für den Tag
8. „Dein Dienst ist erledigt“ mit dem Sprung zum nächsten Ereignis

Die Regel liest nur den Spielstand. Sie führt nichts aus, speichert nichts und wird vor jedem Tippen noch einmal gefragt.

"""Schlichte Antworten, die zur Satzart passen. Damit lernt das Modell, bei fremden Themen auf dem Boden zu bleiben, statt etwas Eigenwilliges zu erfinden.
Die Anfragen kommen aus Tatoeba (CC BY 2.0, daten/schlicht.txt), die Antworten stehen hier. [a|b] heißt: a bei „du“, b bei „Sie“. Die erste passende Regel gilt, Sätze ohne Regel bleiben draußen."""
import re
S=r"(du|Sie)"
REGELN=[
 # erst was heikel ist: krank, tot, Streit, Angst
 (r"\b(gestorben|starb|tot\b|verstorben|Beerdigung|begraben|Fehlgeburt|umgekommen|ertrunken|getötet)",["Das tut mir sehr leid.","Das tut mir leid. Ich bin da, wenn [du|Sie] reden [magst|möchten].","Wie furchtbar. Das muss schwer sein.","Mein Beileid. Mir fehlen die Worte.","Das tut mir leid. [Willst du|Möchten Sie] davon erzählen?"]),
 (r"\b(krank|Krebs|Fieber|Schmerzen|verletzt|Krankenhaus|Unfall|gebrochen|weh\b|übel\b|schwindlig|schlecht fühle)",["Das tut mir leid. Hat sich das schon jemand angesehen?","Oh nein. Wie schlimm ist es denn?","Das klingt nicht gut. Kann ich etwas tun?","Hoffentlich wird es bald besser.","Das tut mir leid. Gute Besserung!"],r"^(Ich|Mir|Mein|Meine|Er|Sie|Es) [^?]*$"),
 (r"^(Ich|Mir|Mich)\b[^?]*\b(Angst|allein|einsam|traurig|geweint|weinen|verzweifelt|enttäuscht|müde|erschöpft|verloren|Sorgen|hasse mich|schäme)\b",["Das tut mir leid. [Magst du|Möchten Sie] erzählen, was los ist?","Das kann ich verstehen. Was ist denn passiert?","Das klingt schwer. Ich höre [dir|Ihnen] zu.","So etwas kenne ich. Seit wann geht das so?","Das glaube ich [dir|Ihnen]. Was würde [dir|Ihnen] jetzt helfen?"]),
 (r"\b(Idiot|dumm|Lügner|Arsch|Schnauze|hasse dich|hasse Sie|Halt die|Halten Sie den|verschwinde|Verschwinden Sie|Hau ab|nervst|widerlich|erbärmlich|blöd)",["So möchte ich nicht mit mir reden lassen.","Was habe ich [dir|Ihnen] denn getan?","[Du bist|Sie sind] wütend. Worum geht es wirklich?","Dann reden wir lieber später weiter.","Das war nicht nett."]),
 # Bitten und Aufforderungen
 (r"^(Kannst du|Könntest du|Würdest du|Können Sie|Könnten Sie|Würden Sie)\b.*\b(mir|mich|bitte|uns|helfen|sagen|geben|zeigen|holen|bringen|leihen|erklären|warten)\b.*\?$",["Ja, gern.","Ich versuche es.","Gern. Einen Moment noch.","Natürlich. Was genau [brauchst du|brauchen Sie]?","Wenn ich kann, gern.","Gerade nicht, tut mir leid. Später vielleicht."]),
 (r"^(Kannst du|Können Sie)\b.*\?$",["Ein wenig. Und [du|Sie]?","Leider nein.","Ja, aber nicht besonders gut.","Ich glaube schon. Warum [fragst du|fragen Sie]?","Ich versuche es."]),
 (r"^(Darf ich|Kann ich|Könnte ich|Dürfte ich)\b.*\?$",["Ja, gern.","Natürlich. Nur zu.","Von mir aus gern.","Klar, warum nicht?","Lieber nicht, wenn es [dir|Ihnen] nichts ausmacht."]),
 (r"^(Soll ich|Sollen wir|Sollte ich|Muss ich|Müssen wir)\b.*\?$",["Ja, das wäre gut.","Nein, das ist nicht nötig. Trotzdem danke.","Das [musst du|müssen Sie] selbst entscheiden.","Ich würde es tun.","Lass uns erst darüber nachdenken.","Ich fürchte, ja."]),
 (r"^(Willst du|Möchtest du|Hättest du gern|Wollen Sie|Möchten Sie|Hast du Lust|Haben Sie Lust|Wollen wir)\b.*\?$",["Ja, gern.","Gern, warum nicht?","Heute lieber nicht, danke.","Nein, danke. Aber nett, dass [du fragst|Sie fragen].","Das klingt gut.","Ein andermal gern."]),
 (r"^(Brauchst du|Brauchen Sie|Suchst du|Suchen Sie|Fehlt dir|Fehlt Ihnen)\b.*\?$",["Nein, danke. Ich komme zurecht.","Im Moment nicht. Danke, dass [du fragst|Sie fragen].","Vielleicht später."]),
 # Fragen nach der Figur
 (r"^(Magst du|Mögen Sie|Gefällt dir|Gefällt Ihnen|Findest du|Finden Sie|Schmeckt dir|Schmeckt Ihnen|Interessierst du|Interessieren Sie)\b.*\?$",["Ja, sehr. Und [du|Sie]?","Nicht besonders, ehrlich gesagt.","Manchmal schon. Es kommt auf den Tag an.","Ja, schon immer.","Geht so. Wie ist es bei [dir|Ihnen]?","Nein, das ist nichts für mich."]),
 (r"^(Hast du|Haben Sie|Warst du|Waren Sie|Bist du|Sind Sie)\b.*\b(schon einmal|schon mal|je|jemals|je einmal)\b.*\?$",["Nein, noch nie. Und [du|Sie]?","Ja, einmal. Das ist lange her.","Ja, schon ein paar Mal.","Noch nicht. Ich würde es aber gern.","Einmal, und das hat mir gereicht."]),
 (r"^(Hast du|Haben Sie)\b.*\b(gesehen|gehört|bemerkt|gemerkt|gefunden|gelesen|vergessen|verstanden|gewusst|mitbekommen)\b.*\?$",["Nein, das ist mir entgangen. Was war denn?","Ja, eben erst.","Leider nicht. Warum [fragst du|fragen Sie]?","Nein, tut mir leid.","Ja, zufällig."]),
 (r"^(Hast du|Haben Sie)\b.*\b(getan|gemacht|gegessen|getrunken|gesagt|gekauft|angerufen|geschrieben|gearbeitet|geschlafen|gelernt|gefragt|genommen|gegeben|bekommen|gebracht)\b.*\?$",["Ja, schon vorhin.","Noch nicht. Das hole ich nach.","Nein, dazu bin ich nicht gekommen.","Ja. Warum [fragst du|fragen Sie]?"]),
 (r"^(Hast du|Haben Sie|Hattest du|Hatten Sie)\b.*\?$",["Ja. Warum [fragst du|fragen Sie]?","Nein, leider nicht.","Nicht dass ich wüsste.","Ja, natürlich."]),
 (r"^(Bist du|Sind Sie|Warst du|Waren Sie|Wirst du|Werden Sie)\b.*\?$",["Ja, ich denke schon.","Nein. Wie [kommst du|kommen Sie] darauf?","Ja. Warum [fragst du|fragen Sie]?","Eigentlich nicht. Und [du|Sie]?"]),
 (r"^(Glaubst du|Glauben Sie|Denkst du|Denken Sie|Meinst du|Meinen Sie|Hältst du|Halten Sie)\b.*\?$",["Ja, schon. Sicher bin ich mir nicht.","Eher nicht. Was [denkst du|denken Sie]?","Schwer zu sagen.","Ich glaube schon.","Nein, das glaube ich nicht."]),
 (r"^(Weißt du|Wissen Sie|Kennst du|Kennen Sie|Erinnerst du|Erinnern Sie)\b.*\?$",["Nein, leider nicht. Und [du|Sie]?","Nicht genau, tut mir leid.","Nur ein wenig.","Ja, ein bisschen. Warum?","Da bin ich überfragt."]),
 (r"^(Gehst du|Gehen Sie|Kommst du|Kommen Sie|Fährst du|Fahren Sie|Spielst du|Spielen Sie|Liest du|Lesen Sie|Trinkst du|Trinken Sie|Isst du|Essen Sie|Sprichst du|Sprechen Sie|Arbeitest du|Arbeiten Sie|Schläfst du|Schlafen Sie|Singst du|Singen Sie|Tanzt du|Tanzen Sie|Siehst du|Sehen Sie|Hörst du|Hören Sie|Lernst du|Lernen Sie)\b.*\?$",["Ab und zu. Und [du|Sie]?","Ja. Warum [fragst du|fragen Sie]?","Nein, eher nicht.","Meistens schon."]),
 # W-Fragen
 (r"^(Warum|Wieso|Weshalb|Weswegen)\b.*\b(du|dir|dich|Sie|Ihnen)\b.*\?$",["Das weiß ich selbst nicht so genau.","Aus Gewohnheit, glaube ich.","Das hat sich so ergeben.","Es kam mir richtig vor.","Das ist eine lange Geschichte."]),
 (r"^(Warum|Wieso|Weshalb)\b.*\?$",["Das habe ich mich auch schon gefragt.","Keine Ahnung. Was [glaubst du|glauben Sie]?","Darauf weiß ich leider keine Antwort.","Schwer zu sagen."]),
 (r"^(Wo|Wohin|Woher)\b.*\b(du|dir|dich|Sie|Ihnen)\b.*\?$",["Nicht weit von hier.","Das weiß ich selbst nicht mehr genau.","Das ist schnell erzählt: ganz in der Nähe."]),
 (r"^(Wo|Wohin|Woher)\b.*\?$",["Das weiß ich leider nicht.","Keine Ahnung. Wo [hast du|haben Sie] denn schon gesucht?","Da bin ich überfragt.","Frag am besten jemanden, der sich hier auskennt."]),
 (r"^(Wann|Wie lange|Wie oft|Wie viele?|Wieviel|Um wie viel|Seit wann)\b.*\?$",["Das kann ich [dir|Ihnen] nicht genau sagen.","Ich habe nicht mitgezählt.","Schwer zu sagen. Warum [fragst du|fragen Sie]?","Das weiß ich leider nicht."]),
 (r"^(Wer|Wessen|Wem|Wen)\b.*\?$",["Das weiß ich leider nicht.","Keine Ahnung. Ich war nicht dabei.","Das hat mir niemand gesagt.","Da bin ich überfragt."]),
 (r"^(Was|Welche[rsnm]?|Wofür|Woran|Worauf|Womit)\b.*\b(denkst|denken|meinst|meinen|hältst|halten|glaubst|glauben)\b.*\?$",["Ich bin mir noch nicht sicher. Und [du|Sie]?","Darüber muss ich erst nachdenken.","Ehrlich gesagt bin ich hin- und hergerissen."]),
 (r"^(Was|Welche[rsnm]?|Wofür|Woran|Worauf|Womit|Wie)\b.*\b(du|dir|dich|dein\w*|Sie|Ihnen|Ihre?\w*)\b.*\?$",["Das ist eine gute Frage. Darüber muss ich nachdenken.","Nichts Besonderes, ehrlich gesagt.","Darauf habe ich gerade keine Antwort.","Schwer zu sagen. Wie ist es bei [dir|Ihnen]?"]),
 (r"^(Was|Welche[rsnm]?|Wie|Wozu|Wofür)\b.*\?$",["Das weiß ich leider nicht.","Gute Frage. Ich kann es [dir|Ihnen] nicht sagen.","Da fragst du den Falschen.|Da fragen Sie den Falschen.","Keine Ahnung, tut mir leid."]),
 (r"^(Ist|Sind|War|Gibt|Hat|Haben|Wird|Kann|Geht|Stimmt)\b.*\?$",["Ich glaube schon.","Soweit ich weiß, nicht.","Das weiß ich leider nicht.","Gut möglich.","Sicher bin ich mir nicht."]),
 # Aussagen
 (r"^(Du bist|Sie sind|Du hast|Sie haben|Du siehst|Sie sehen)\b[^?]*\b(gut|nett|toll|schön|recht|Recht|klug|hübsch|großartig|freundlich|lieb|fantastisch|geholfen)\b[^?]*$",["Danke. Das höre ich gern.","Das ist nett von [dir|Ihnen].","Danke, das freut mich.","Oh, danke. [Du auch|Sie auch]."]),
 (r"^(Du|Sie) (bist|sind|hast|haben|kannst|können|musst|müssen|solltest|sollten|darfst|dürfen|warst|waren|wirst|werden) [^?]*$",["Meinst du?|Meinen Sie?","Vielleicht [hast du|haben Sie] recht.","Wie [kommst du|kommen Sie] darauf?","Darüber denke ich nach.","Das sehe ich etwas anders."]),
 (r"^(Ich liebe|Ich mag|Mir gefällt|Mir gefallen|Ich finde)\b[^?]*\b(nicht|kein\w*|hasse)\b[^?]*$",["Ich auch nicht, ehrlich gesagt.","Das geht vielen so. Warum denn nicht?","Schade. Ich mag es eigentlich.","Musst du ja auch nicht.|Müssen Sie ja auch nicht."]),
 (r"^(Ich hasse|Mich stört|Mich nervt|Mich ärgert)\b[^?]*$",["Das kann ich verstehen. Was stört [dich|Sie] daran?","Mir geht es ähnlich.","So schlimm?","Das merkt man."]),
 (r"^(Ich mag|Mir gefällt|Mir gefallen|Ich finde|Ich liebe)\b[^?]*$",["Ich auch.","Das kann ich verstehen. Was gefällt [dir|Ihnen] daran?","Wirklich? Mir geht es genauso.","Da haben wir etwas gemeinsam."]),
 (r"^(Ich freue mich|Ich bin (so )?(froh|glücklich|stolz|zufrieden)|Ich habe gewonnen|Endlich)\b[^?]*$",["Das freut mich für [dich|Sie].","Wie schön! Erzähl mehr davon.|Wie schön! Erzählen Sie mehr davon.","Das hört man gern."]),
 (r"^(Ich will|Ich möchte|Ich würde gern|Ich hätte gern|Ich wollte)\b[^?]*$",["Dann mach es doch. Was hält [dich|Sie] ab?|Dann tun Sie es doch. Was hält Sie ab?","Das kann ich verstehen.","Und was fehlt [dir|Ihnen] dazu?","Seit wann [denkst du|denken Sie] darüber nach?"]),
 (r"^(Ich muss|Ich sollte|Ich soll|Ich darf)\b[^?]*$",["Dann lass dich nicht aufhalten.|Dann lassen Sie sich nicht aufhalten.","Eilt es denn?","Das klingt nicht begeistert.","Wer sagt das?"]),
 (r"^(Ich kann|Ich konnte)\b[^?]*\b(nicht|kein\w*|nichts|nie\w*)\b[^?]*$",["Das macht nichts. Lass dir Zeit.|Das macht nichts. Lassen Sie sich Zeit.","Woran liegt es denn?","Das kenne ich. Kann ich helfen?","Vielleicht klappt es morgen."]),
 (r"^(Ich weiß|Ich wusste)\b[^?]*\b(nicht|nichts|kein\w*|nie)\b[^?]*$",["Ich leider auch nicht.","Das ist doch nicht schlimm.","Dann finden wir es heraus.","Woher auch?"]),
 (r"^(Ich glaube|Ich denke|Ich vermute|Ich hoffe|Ich fürchte|Ich nehme an|Ich schätze)\b[^?]*$",["Das kann gut sein.","Wie [kommst du|kommen Sie] darauf?","Ich hoffe, [du hast|Sie haben] recht.","Bist du sicher?|Sind Sie sicher?","Wir werden sehen."]),
 (r"^(Ich habe|Ich hatte|Ich war|Ich bin|Ich ging|Ich kam|Ich sah|Ich fand|Ich kaufte|Ich wurde|Ich \w+te)\b[^?]*$",["Ach ja? Erzähl mehr.|Ach ja? Erzählen Sie mehr.","Das wusste ich gar nicht.","Wirklich? Das hätte ich nicht gedacht.","Erzähl mir mehr davon.|Erzählen Sie mir mehr davon.","Und wie kam es dazu?"]),
 (r"^(Ich werde|Ich gehe|Ich fahre|Ich komme|Ich suche|Ich lerne|Ich arbeite|Ich lese|Ich mache)\b[^?]*$",["Gut. Sag mir, wie es war.|Gut. Sagen Sie mir, wie es war.","Das klingt nach einem Plan.","Brauchst du dabei Hilfe?|Brauchen Sie dabei Hilfe?","Viel Erfolg dabei!"]),
 (r"^(Er|Sein\w*|Ihr Bruder|Ihr Vater|Mein (Bruder|Vater|Sohn|Freund|Mann|Onkel|Großvater|Nachbar))\b[^?]*$",["Kennst du ihn gut?|Kennen Sie ihn gut?","Ach, wirklich?","Das wusste ich nicht.","Und was [hältst du|halten Sie] davon?","Woher [weißt du|wissen Sie] das?"]),
 (r"^(Sie (ist|war|hat|hatte|wird|kann|will|mag|sagte|ging|kam)|Meine (Schwester|Mutter|Tochter|Freundin|Frau|Tante|Großmutter))\b[^?]*$",["Kennst du sie gut?|Kennen Sie sie gut?","Ach, wirklich?","Das wusste ich nicht.","Und was [hältst du|halten Sie] davon?","Woher [weißt du|wissen Sie] das?"]),
 (r"^(Wir|Unser\w*|Lass uns|Lassen Sie uns)\b[^?]*$",["Einverstanden.","Gut, von mir aus.","Meinst du, das klappt?|Meinen Sie, das klappt?","Das sehe ich auch so."]),
 (r"^(Das ist|Das war|Es ist|Es war|Das sind|Das hat|Das wird|Es wird|Es gibt)\b[^?]*$",["Da ist etwas dran.","Findest du?|Finden Sie?","Das sehe ich auch so.","Ja, das stimmt wohl.","So habe ich das noch nicht gesehen."]),
 (r"^[^?]*!$",["Schon gut, ich habe es gehört.","In Ordnung.","Gut, ich denke daran.","Ist ja gut."],r"^(Komm|Geh|Mach|Lass|Hör|Sag|Gib|Nimm|Sei|Warte|Bleib|Setz|Schau|Pass|Hilf|Ruf|Schreib|Zeig|Vergiss|Kommen Sie|Gehen Sie|Machen Sie|Lassen Sie|Hören Sie|Sagen Sie|Geben Sie|Nehmen Sie|Seien Sie|Warten Sie|Bleiben Sie|Setzen Sie|Schauen Sie|Passen Sie|Bitte)\b"),
]
def antworten(t):
    """Alle passenden schlichten Antworten als Paare (du, Sie), oder eine leere Liste."""
    for z in REGELN:
        if not re.search(z[0],t): continue
        if len(z)>2 and z[2] and not re.search(z[2],t): continue
        aus=[]
        for a in z[1]:
            if a.count("|")==1 and "[" not in a: aus.append(tuple(a.split("|"))); continue
            teil=re.sub(r"\[([^|\]]*)\|([^|\]]*)\]",r"\1",a),re.sub(r"\[([^|\]]*)\|([^|\]]*)\]",r"\2",a)
            aus.append((teil[0].split("|")[0],teil[1].split("|")[-1]) if "|" in teil[0] else teil)
        return aus
    return []

"""Erzeugt Gespräche, in denen eine Angabe aus dem Kontext gelesen werden muss. Namen, Orte und Werte sind erfunden und wechseln, damit nichts auswendig gelernt wird."""
import random
SILBEN=("Tal Ven Or Mar Sel Kir Dan Bre Lor Fen Jas Ril Tor Nev Hal Cor Bel Zan Ter Mir Var Gel Ost Wen Pra Lis Dor Kel Ran Sev","ik a en or ia us el an o is eth ar in ora une ett il om ea ov","rik ven dal mar son tas lin rok den vik lor nas mir gard sen bek tan ro")
def wort(r,n=2): return (r.choice(SILBEN[0].split())+r.choice(SILBEN[1 if n==2 else 2].split())+(r.choice(SILBEN[2].split()) if n==3 else "")).capitalize()
def name(r): return f"{wort(r)} {wort(r,r.choice((2,3)))}"
def ort(r): return r.choice(("","","","Neu-"))+wort(r,r.choice((2,2,3)))
RAENGE="Fähnrich Leutnant Oberleutnant Hauptmann Major Oberst Kapitän Kommodore Sergeant Korporal".split()
STUNDEN=[6,7,8,9,10,11,13,14,15,16,17,18,19,20,21,22]
# Eine Familie: f(r, sie) -> Liste möglicher (Fakten, Frage, Antwort, Soll, Darf-nicht). Soll und Darf-nicht prüfen später die Wahrheit einer Antwort.
def a(sie,du,Sie): return Sie if sie else du
def anteil(r): return r.choice([r.randint(3,19),r.randint(20,45),r.randint(55,98)])

def vorrat(ding,klein,mittel,gross,fragen):
    def f(r,sie):
        p=anteil(r); q=r.choice(fragen); t=klein if p<20 else mittel if p<50 else gross
        return f"{ding} {p} Prozent",q[1 if sie else 0],r.choice(t).format(p=p),[str(p)],[]
    return f
F={}
F["treibstoff"]=vorrat("Treibstoff",["Nein, wir stehen bei {p} Prozent. Damit kommen wir nicht weit.","Kaum noch, es sind nur {p} Prozent. Wir müssen nachtanken."],["Für ein kurzes Stück reicht es, wir haben {p} Prozent. Weiter würde ich so nicht fliegen.","Es sind {p} Prozent. Vor einer langen Reise sollten wir auftanken."],["Ja, wir haben {p} Prozent. Das reicht auch für einen langen Weg.","{p} Prozent, da mache ich mir keine Sorgen."],[("Reicht der Treibstoff?","Reicht der Treibstoff?"),("Kommen wir mit dem Treibstoff weit?","Kommen wir mit dem Treibstoff weit?"),("Wie viel Treibstoff haben wir noch?","Wie viel Treibstoff haben wir noch?"),("Müssen wir tanken?","Sollten wir tanken?")])
F["bereitschaft"]=vorrat("Bereitschaft",["Schlecht, die Bereitschaft liegt bei {p} Prozent. So sollten wir nirgends hin.","Nein, mit {p} Prozent Bereitschaft wäre das leichtsinnig."],["Es geht so, {p} Prozent. Ein paar Tage Ruhe würden helfen.","Halb bereit, würde ich sagen. Genau sind es {p} Prozent."],["Ja, die Bereitschaft liegt bei {p} Prozent.","Gut sieht es aus, {p} Prozent sind bereit."],[("Sind wir einsatzbereit?","Sind wir einsatzbereit?"),("Wie steht es um die Bereitschaft?","Wie ist die Bereitschaft?"),("Können wir loslegen?","Wären wir so weit?")])
F["moral"]=vorrat("Moral der Truppe",["Schlecht. Die Moral liegt bei {p} Prozent, die Leute brauchen eine Pause.","Sie sind am Ende, {p} Prozent. Das kann so nicht weitergehen."],["Gemischt, {p} Prozent. Ein gutes Wort würde helfen.","Es könnte besser sein. Die Moral liegt bei {p} Prozent."],["Gut, die Moral liegt bei {p} Prozent. Das merkt man auf den Gängen.","{p} Prozent. Die Leute ziehen mit."],[("Wie ist die Stimmung in der Truppe?","Wie ist die Stimmung in der Truppe?"),("Wie halten sich die Leute?","Wie halten sich die Leute?"),("Ist die Moral gut?","Ist die Moral gut?")])
F["munition"]=vorrat("Munition",["Sehr knapp, {p} Prozent. Ein längeres Gefecht halten wir nicht durch.","Nur noch {p} Prozent. Wir brauchen Nachschub."],["Es sind {p} Prozent. Für einen Tag reicht das, für mehr nicht.","{p} Prozent. Wir sollten sparsam sein."],["Reichlich, {p} Prozent.","Ja, {p} Prozent. Daran scheitert es nicht."],[("Haben wir genug Munition?","Haben wir genug Munition?"),("Wie sieht es mit der Munition aus?","Wie sieht es mit der Munition aus?")])
def tage(r,sie):
    n=r.choice([2,3,4,5,6,8,9,12,14,18,21,30,45]); k=n<=6
    q=r.choice([("Wie lange reichen die Vorräte?",)*2,("Haben wir genug Vorräte?",)*2,("Müssen wir beim Essen sparen?",)*2])
    if q[0].startswith("Müssen"): t=["Ja, die Vorräte reichen nur noch {n} Tage."] if k else ["Nein, wir haben Vorräte für {n} Tage."]
    elif q[0].startswith("Haben"): t=["Nicht wirklich, es reicht nur noch für {n} Tage."] if k else ["Ja, wir kommen damit {n} Tage aus."]
    else: t=["Noch {n} Tage, dann ist Schluss.","Nur {n} Tage. Das macht mir Sorgen."] if k else ["Etwa {n} Tage.","{n} Tage, wenn nichts dazwischenkommt."]
    return f"Vorräte für {n} Tage",q[0],r.choice(t).format(n=n),[str(n)],[]
F["vorraete_tage"]=tage
def auftrag(r,sie):
    t=r.choice(["Versorgung prüfen","Route sichern","Funkstation reparieren","Vermisste suchen","Konvoi begleiten","Brücke bewachen","Lager zählen","Zeugen befragen"]); s=r.choice(["noch nicht begonnen","läuft","erledigt","abgesagt"]); q=r.choice(["Wie steht es um den Auftrag?","Ist der Auftrag erledigt?","Sind wir mit dem Auftrag fertig?"])
    A={"noch nicht begonnen":[f"Noch nicht begonnen. „{t}“ steht uns noch bevor.",f"Nein, mit „{t}“ haben wir noch gar nicht angefangen."],"läuft":[f"Noch nicht, „{t}“ läuft gerade.",f"Wir sind dabei. „{t}“ ist noch nicht abgeschlossen."],"erledigt":[f"Ja, „{t}“ ist erledigt.",f"Erledigt. „{t}“ kannst du abhaken." if not sie else f"Erledigt. „{t}“ können Sie abhaken."],"abgesagt":[f"„{t}“ wurde abgesagt.",f"Nein, und das wird er auch nicht. „{t}“ ist abgesagt."]}[s]
    soll={"noch nicht begonnen":["nicht|noch"],"läuft":["läuft|dabei|nicht abgeschlossen"],"erledigt":["erledigt|fertig|abgeschlossen"],"abgesagt":["abgesagt"]}[s]
    return f"Auftrag {t}, {s}",q,r.choice(A),soll,[]
F["auftrag"]=auftrag
def wo(r,sie):
    o=ort(r); q=r.choice([a(sie,"Wo bist du gerade?","Wo sind Sie gerade?"),a(sie,"Wo steckst du?","Wo finde ich Sie?"),a(sie,"Bist du noch auf der alten Station?","Sind Sie noch auf der alten Station?")])
    return ("ORT",o),q,r.choice([f"Ich bin auf {o}.",f"Auf {o}. Und {'Sie' if sie else 'du'}?",f"Zurzeit auf {o}."]) if not q.endswith("Station?") else f"Nein, ich bin inzwischen auf {o}.",[o],[]
F["ort"]=wo
def rang(r,sie):
    x=r.choice(RAENGE); y=r.choice([z for z in RAENGE if z!=x]); art=r.random()
    if art<.45: return f"Rang des Gegenübers {x}",a(sie,"Welchen Rang habe ich?","Welchen Rang habe ich?"),a(sie,f"Du bist {x}.",f"Sie sind {x}."),[x],[]
    if art<.75: return f"Rang des Gegenübers {x}",r.choice([f"Ich bin doch {y}, oder?",f"Ich bin {y}, nicht wahr?"]),a(sie,f"Nein, du bist {x}.",f"Nein, Sie sind {x}."),[x],[]
    return f"Rang des Gegenübers {x}",f"Ich bin doch {x}, oder?",a(sie,f"Ja, du bist {x}.",f"Ja, Sie sind {x}."),["ja|stimmt|richtig"],["nein"]
F["rang"]=rang
def leitung(r,sie):
    n=name(r); s=r.choice(["die Werft","die Wache","das Lager","die Krankenstation","den Verband","die Ausbildung"]); q=r.choice([f"Wer leitet {s}?",f"Wer ist für {s} zuständig?",f"An wen wende ich mich wegen {s}?".replace("wegen die","wegen der").replace("wegen das","wegen des").replace("wegen den Verband","wegen des Verbands").replace("des Lager?","des Lagers?")])
    k=s.split()[1]; return f"Leitung {k} {n}",q,r.choice([f"Das ist {n}.",f"{n} ist dafür zuständig.",f"Dafür ist {n} zuständig. Sonst niemand."]),[n.split()[0]],[]
F["leitung"]=leitung
def termin(r,sie):
    was=r.choice(["Besprechung","Prüfung","Übung","Appell","Abflug","Untersuchung"]); h=r.choice(STUNDEN); g=r.choice([x for x in STUNDEN if x!=h]); art={"Appell":"Der","Abflug":"Der"}.get(was,"Die"); d=art.lower(); c=r.random()
    if c<.5: return f"{was} um {h} Uhr",r.choice([f"Wann ist {d} {was}?",f"Um wie viel Uhr beginnt {d} {was}?"]),r.choice([f"Um {h} Uhr.",f"{art} {was} ist um {h} Uhr."]),[str(h)],[]
    if c<.8: return f"{was} um {h} Uhr",f"{art} {was} ist um {g} Uhr, richtig?",f"Nein, um {h} Uhr.",[str(h)],[]
    return f"{was} um {h} Uhr",f"{art} {was} ist um {h} Uhr, richtig?",f"Ja, um {h} Uhr.",["ja|genau|richtig|stimmt"],["nein"]
F["termin"]=termin
def schiffe(r,sie):
    m=r.randint(3,24); n=r.choice([m,r.randint(1,m-1),r.randint(1,m-1)]); q=r.choice(["Wie viele Schiffe sind einsatzbereit?","Sind alle Schiffe einsatzbereit?"])
    if n==m: t=f"Alle {m} sind einsatzbereit." if q[0]=="W" else f"Ja, alle {m}."
    else: t=(f"{n} von {m}." if q[0]=="W" else f"Nein, nur {n} von {m}.")
    return f"einsatzbereit {n} von {m} Schiffen",q,t,[str(n)],[]
F["schiffe"]=schiffe
def verletzte(r,sie):
    n=r.choice([0,0,2,3,4,5,7,9,11,14,17,23]); q=r.choice(["Gibt es Verletzte?","Wie viele Verletzte haben wir?","Sind alle heil zurück?"])
    if n==0: t="Nein, zum Glück niemand." if q[0]=="G" else "Keine, zum Glück." if q[0]=="W" else "Ja, alle sind heil zurück."
    else: t=(f"Ja, {n}. Sie werden versorgt." if q[0]=="G" else f"{n}. Sie werden versorgt." if q[0]=="W" else f"Leider nein, es gibt {n} Verletzte.")
    return f"Verletzte {n if n else 'keine'}",q,t,[str(n)] if n else ["niemand|kein|alle"],[]
F["verletzte"]=verletzte
def frei(r,sie):
    h=r.choice([12,14,16,17,18,19,20]); c=r.random()
    if c<.6: return f"frei ab {h} Uhr",r.choice([a(sie,"Wann hast du frei?","Wann haben Sie frei?"),a(sie,"Wann hättest du Zeit?","Wann hätten Sie Zeit?")]),r.choice([f"Ab {h} Uhr.",f"Heute ab {h} Uhr. Vorher geht es nicht."]),[str(h)],[]
    g=h-r.choice([2,3,4]); return f"frei ab {h} Uhr",a(sie,f"Hast du um {g} Uhr Zeit?",f"Haben Sie um {g} Uhr Zeit?"),f"Da habe ich noch Dienst. Ab {h} Uhr geht es.",[str(h)],[]
F["frei"]=frei
def kauf(r,sie):
    p=r.choice([50,80,120,200,300,450,600,900]); g=r.choice([0.3,0.5,0.8,1.5,2,3]); k=int(p*g/10)*10; w=r.choice(["der Mantel","die Lampe","das Werkzeug","das Ticket","die Karte"])
    q=f"Reicht mein Geld für {w.replace('der ','den ')}?"; ja=k>=p
    return f"{w.split()[1]} kostet {p} Credits, Guthaben des Gegenübers {k} Credits",q,(a(sie,f"Ja, du hast {k} Credits, und es kostet {p}.",f"Ja, Sie haben {k} Credits, und es kostet {p}.") if ja else a(sie,f"Nein, es kostet {p} Credits, und du hast nur {k}.",f"Nein, es kostet {p} Credits, und Sie haben nur {k}.")),["ja|reicht"] if ja else ["nein|nicht"],["nein"] if ja else []
F["kauf"]=kauf
def reise(r,sie):
    h=r.choice([4,6,8,12,18,24,36,48]); o=ort(r); return f"Flug nach {o} dauert {h} Stunden",r.choice([f"Wie lange brauchen wir nach {o}?",f"Wie weit ist es bis {o}?"]),r.choice([f"{h} Stunden.",f"Bis {o} sind es {h} Stunden."]),[str(h)],[]
F["reise"]=reise
def ankunft(r,sie):
    n=name(r).split()[0]; o=ort(r); t=r.choice(["morgen","übermorgen","in drei Tagen","heute Abend"]); return f"{n} kommt {t} auf {o} an",r.choice([f"Wann kommt {n}?",f"Ist {n} schon da?"]),r.choice([f"{n} kommt {t} an.",f"Noch nicht, {n} kommt {t}."]),[t.split()[-1]],[]
F["ankunft"]=ankunft
def schaden(r,sie):
    s=r.choice(["Antrieb","Schildgenerator","Sensor","Hangartor","Funkmast"]); p=r.choice(["beschädigt","ausgefallen","repariert","in Ordnung"]); gut=p in("repariert","in Ordnung"); q=r.choice([f"Funktioniert der {s}?".replace("der Hangartor","das Hangartor"),f"Was ist mit dem {s}?"])
    t={"beschädigt":f"Leider beschädigt. Man sollte ihn bald reparieren.","ausgefallen":"Komplett ausgefallen.","repariert":"Er ist repariert und läuft wieder.","in Ordnung":"Alles in Ordnung damit."}[p]
    if s=="Hangartor": t=t.replace("ihn","es").replace("Er ist","Es ist")
    if q[0]=="F": t=("Ja. " if gut else "Nein. ")+t
    return f"{s} {p}",q,t,[{"beschädigt":"beschädigt","ausgefallen":"ausgefallen","repariert":"repariert|läuft","in Ordnung":"in ordnung"}[p]],[]
F["schaden"]=schaden
def vergleich(r,sie):
    x,y=r.sample(["Nordlager","Südlager","Hauptlager","Außenlager"],2); m,n=r.sample(range(10,99),2); return f"{x} {m} Kisten; {y} {n} Kisten",r.choice(["Wo liegen mehr Kisten?","In welchem Lager ist mehr?"]),f"Im {x if m>n else y}, dort sind es {max(m,n)}.",[x if m>n else y],[]
F["vergleich"]=vergleich
def zustand_person(r,sie):
    n=name(r).split()[0]; p=r.choice(["ist im Lazarett","ist beurlaubt","ist versetzt worden","ist im Dienst","ist auf dem Rückweg"]); return f"{n} {p}",r.choice([f"Weißt du, wo {n} ist?" if not sie else f"Wissen Sie, wo {n} ist?",f"Was ist mit {n}?"]),f"{n} {p}.",[p.split()[-1] if p!="ist versetzt worden" else "versetzt",],[]
F["person"]=zustand_person
def wetter(r,sie):
    w=r.choice([("Sandsturm","Es zieht ein Sandsturm auf. Bleib lieber drinnen.","Es zieht ein Sandsturm auf. Bleiben Sie lieber drinnen."),("Regen","Es regnet. Nimm eine Jacke mit.","Es regnet. Nehmen Sie eine Jacke mit."),("klar","Klar und ruhig. Du kannst gut hinaus.","Klar und ruhig. Sie können gut hinaus."),("Frost","Es friert. Zieh dich warm an.","Es friert. Ziehen Sie sich warm an."),("Nebel","Dichter Nebel, man sieht kaum etwas.","Dichter Nebel, man sieht kaum etwas.")]); return f"Wetter {w[0]}",r.choice(["Wie ist das Wetter?","Kann ich so hinausgehen?"]),w[2] if sie else w[1],[{"Sandsturm":"sandsturm|sturm","Regen":"regen|regnet","klar":"klar","Frost":"frier|frost|kalt","Nebel":"nebel"}[w[0]]],[]
F["wetter"]=wetter
def eigener_name(r,sie):
    return ("NAME",None),a(sie,r.choice(["Wie heißt du eigentlich?","Wie war dein Name noch?"]),r.choice(["Wie war Ihr Name?","Mit wem spreche ich?"])),"NAME",["NAME"],[]
F["name"]=eigener_name
def beruf(r,sie): return ("DIENST",None),a(sie,r.choice(["Was machst du hier eigentlich?","Was ist deine Aufgabe?"]),r.choice(["Was ist Ihre Aufgabe?","Was tun Sie hier?"])),"DIENST",["DIENST"],[]
F["dienst"]=beruf
def fehlt(r,sie):
    """Gefragt wird etwas, das nicht im Kontext steht. Andere Fakten stehen da und dürfen nicht dafür herhalten."""
    n=name(r).split()[0]; o=ort(r); q,w=r.choice([(f"Wo ist {n}?",f"Wo {n} ist, weiß ich nicht."),("Wie viel Treibstoff haben wir?","Den Stand beim Treibstoff kenne ich nicht."),("Wann ist die Besprechung?","Davon hat mir niemand die Uhrzeit gesagt."),("Wie viele Verletzte gibt es?","Eine Zahl habe ich dazu nicht."),(f"Wie weit ist es bis {o}?",f"Wie weit es bis {o} ist, kann ich nicht sagen."),(f"Wer leitet die Werft?","Das weiß ich leider nicht."),("Was kostet das Ticket?","Den Preis kenne ich nicht."),("Welchen Rang habe ich?","Das steht nicht in meinen Unterlagen."),("Was hat der Kommandant beschlossen?","Davon habe ich nichts gehört."),(f"Was ist auf {o} passiert?",f"Von {o} habe ich keine Nachricht."),("Wie lange reichen die Vorräte?","Das kann ich nicht sagen, mir fehlt die Übersicht."),
     ("Ist der Auftrag erledigt?","Das weiß ich nicht, mir hat keiner Bescheid gesagt."),("Sind alle Schiffe einsatzbereit?","Dazu habe ich keinen Stand."),("Wie ist die Moral der Truppe?","Das kann ich gerade nicht beurteilen."),(f"Wann kommt {n}?",f"Wann {n} kommt, weiß ich nicht."),(f"Wer ist {n}?",f"{n}? Der Name sagt mir nichts."),(f"Hat {n} sich gemeldet?",f"Bei mir hat sich {n} nicht gemeldet."),
     ("Was steht in dem Brief?","Den Brief habe ich nicht gelesen."),("Wie lautet das Passwort?","Das kenne ich nicht."),("In welchem Raum ist das Treffen?","Einen Raum hat mir niemand genannt."),("Wie stark ist der Gegner?","Dafür fehlen uns die Meldungen, ich weiß es nicht."),("Warum wurde der Flug gestrichen?","Den Grund kenne ich nicht."),(f"Gehört {o} zu uns?",f"Wem {o} gehört, kann ich nicht sicher sagen."),("Wie viele Leute kommen heute?","Eine Zahl hat mir niemand genannt.")])
    z=a(sie,r.choice([""]*7+[" Frag am besten im Kommando nach."," Raten möchte ich nicht."," Weißt du mehr?"," Ich höre mich um."]),r.choice([""]*7+[" Fragen Sie am besten im Kommando nach."," Raten möchte ich nicht."," Wissen Sie mehr?"," Ich höre mich um."]))
    return "ANDERE",q,w+z,["nicht|kein|nichts|leider|niemand|fehl"],[]
F["fehlt"]=fehlt
def fremde_erinnerung(r,sie):
    q=r.choice(["Weißt du noch, als wir zusammen in den Bergen waren?","Erinnerst du dich an unsere Nacht am See?","Du hast mir doch damals das Leben gerettet.","Weißt du noch, was du mir geschenkt hast?"]) if not sie else r.choice(["Wissen Sie noch, wie wir in den Bergen waren?","Erinnern Sie sich an unseren Abend am See?","Sie haben mir doch damals das Leben gerettet.","Wissen Sie noch, was Sie mir versprochen haben?"])
    return "",q,r.choice(a(sie,["Daran erinnere ich mich nicht. Verwechselst du mich vielleicht?","Nein, das muss jemand anders gewesen sein."],["Daran erinnere ich mich nicht. Verwechseln Sie mich vielleicht?","Nein, das muss jemand anders gewesen sein."])),["nicht|nein|anders"],[]
F["fremde_erinnerung"]=fremde_erinnerung
# Welche Familien nie im Training vorkommen. Sie prüfen, ob das Lesen des Kontexts auch für Unbekanntes gelingt.
VAL={"munition","ankunft"}; TEST={"schaden","wetter","vergleich"}
MENGE={"fehlt":200,"fremde_erinnerung":60,"rang":70,"termin":80,"ort":60,"name":45,"dienst":45}

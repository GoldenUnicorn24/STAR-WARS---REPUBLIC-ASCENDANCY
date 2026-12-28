"""Steckbrief einer Figur: Namen, Orte, Lebensläufe und Fragen danach. Die Werte in daten/leben.txt stehen genauso im Spiel (NpcLife.kt liest leben.tsv, das hier erzeugt wird)."""
import os,random,re,collections
HIER=os.path.dirname(os.path.abspath(__file__))
SILBEN=("Tal Ven Or Mar Sel Kir Dan Bre Lor Fen Jas Ril Tor Nev Hal Cor Bel Zan Ter Mir Var Gel Ost Wen Pra Lis Dor Kel Ran Sev","ik en a or ia us el an o is eth ar in ora une ett il om ea ov","rik ven dal mar son tas lin rok den vik lor nas mir gard sen bek tan ro")
def wort(r,n=2): return (r.choice(SILBEN[0].split())+r.choice(SILBEN[1 if n==2 else 2].split())+(r.choice(SILBEN[2].split()) if n==3 else "")).capitalize()
def name(r): return f"{wort(r)} {wort(r,r.choice((2,3)))}"
def ort(r): return r.choice(("","","","Neu-"))+wort(r,r.choice((2,2,3)))
FELDER=dict(familie="Familie",weg="Werdegang",essen="Lieblingsessen",hasst="Mag nicht",angst="Fürchtet",wunsch="Wunsch",eigen="Eigenheit")
# Fragearten je Feld, du und Sie
FRAGEN={
("familie","g"):(["Hast du Geschwister?","Hast du Brüder oder Schwestern?"],["Haben Sie Geschwister?","Haben Sie Brüder oder Schwestern?"]),
("familie","e"):(["Was haben deine Eltern gemacht?","Was machen deine Eltern?","Erzähl mir von deinen Eltern."],["Was haben Ihre Eltern gemacht?"]),
("familie","a"):(["Erzähl mir von deiner Familie.","Wie war deine Kindheit?","Hast du Familie?","Wie bist du aufgewachsen?"],["Haben Sie Familie?","Wie war Ihre Kindheit?","Erzählen Sie mir von Ihrer Familie."]),
("weg","w"):(["Wie bist du zu deinem Job gekommen?","Wie hat das bei dir angefangen?","Was hat dich hierher verschlagen?","Warum machst du diese Arbeit?","Wie bist du hier gelandet?","Warum bist du beim Dienst?"],["Wie sind Sie zum Dienst gekommen?","Wie sind Sie hier gelandet?","Warum machen Sie diese Arbeit?"]),
("weg","v"):(["Was hast du vorher gemacht?","Was hast du früher gemacht?","Und was war vor dem Dienst?"],["Was haben Sie früher gemacht?","Was haben Sie vor dem Dienst getan?"]),
("essen","l"):(["Was isst du am liebsten?","Wie heißt dein Leibgericht?","Was gäbe es bei dir jeden Tag, wenn du dürftest?","Was ist dein Lieblingsessen?","Hast du ein Lieblingsgericht?","Was schmeckt dir am besten?"],["Was essen Sie am liebsten?","Haben Sie ein Lieblingsgericht?"]),
("essen","h"):(["Worauf hast du Appetit?","Ich koche heute. Worauf hättest du Lust?","Was sollen wir essen?","Wenn du jetzt essen könntest, was du willst, was wäre es?"],["Worauf hätten Sie Appetit?","Was würden Sie jetzt gern essen?"]),
("hasst","n"):(["Was nervt dich?","Was kannst du auf den Tod nicht ausstehen?","Womit verdirbt man dir die Laune?","Was bringt dich auf die Palme?","Was kannst du nicht leiden?","Was macht dich wütend?"],["Was stört Sie am meisten?","Was können Sie nicht leiden?"]),
("hasst","k"):(["Was magst du überhaupt nicht?","Womit kann man dich ärgern?","Was regt dich so richtig auf?"],["Was regt Sie auf?","Womit kann man Sie ärgern?"]),
("wunsch","t"):(["Wovon träumst du?","Wovon träumst du so?","wovon träumst du nachts"],["Wovon träumen Sie?","Wovon träumen Sie manchmal?"]),
("wunsch","s"):(["Was wünschst du dir?","Was fehlt dir noch zum Glück?","Hast du einen Traum?","Was ist dein größter Wunsch?","Was willst du noch erreichen?"],["Was wünschen Sie sich?","Haben Sie einen großen Wunsch?"]),
("wunsch","f"):(["Was machst du, wenn der Krieg vorbei ist?","Was würdest du tun, wenn du ganz frei wärst?","Und was kommt nach dem Dienst?"],["Was machen Sie nach dem Krieg?","Was täten Sie, wenn Sie ganz frei wären?"]),
("eigen","m"):(["Hast du eine Macke?","Was machst du manchmal, ohne es zu merken?","Womit treibst du andere in den Wahnsinn?","Hast du eine schlechte Angewohnheit?","Was ist komisch an dir?","Welche Marotte hast du?"],["Haben Sie eine Marotte?","Haben Sie eine schlechte Angewohnheit?"]),
("eigen","b"):(["Was sollte ich über dich wissen?","Verrat mir etwas über dich.","Worauf muss man bei dir achten?"],["Was sollte ich über Sie wissen?","Worauf muss man bei Ihnen achten?"]),
("angst","w"):(["Wovor hast du Angst?","Was ist deine größte Angst?","Was ist dir unheimlich?","Hast du vor irgendetwas Angst?","Was macht dir Angst?","Wovor fürchtest du dich?"],["Wovor haben Sie Angst?","Gibt es etwas, das Ihnen Angst macht?"]),
}
# Angaben, die das Spiel schon kennt. {..} füllt der Steckbrief.
FEST={
"heimat":(["Woher kommst du?","Wo bist du aufgewachsen?","Wo bist du geboren?","Was ist deine Heimat?","wo kommst du her"],["Woher kommen Sie?","Wo sind Sie aufgewachsen?","Von welcher Welt stammen Sie?"],
  ["Von {heimat}. Den Geruch dort erkenne ich mit geschlossenen Augen.","Ich komme von {heimat}. Man hört es mir manchmal noch an.","{heimat} ist meine Heimat. Ich war viel zu lange nicht dort.","Aufgewachsen bin ich auf {heimat}. Und nein, die Gerüchte über das Wetter stimmen nicht.","Von {heimat}. Kleiner Hafen, große Klappe, so sagt man bei uns.","Aus {heimat}. Wer von dort kommt, packt immer eine Jacke zu viel ein.","{heimat}. Ich wollte immer weg, und jetzt denke ich ständig daran.","Ich stamme von {heimat}. Dort kennt noch jeder jeden, im Guten wie im Schlechten."]),
"ort":(["Wo bist du gerade?","Wo steckst du?","Von wo schreibst du mir?","Wo bist du?","Wo finde ich dich?"],["Wo sind Sie gerade?","Wo finde ich Sie?","Wo sind Sie stationiert?"],
  ["Auf {ort}. Wo auch sonst, möchte man sagen.","Ich bin auf {ort}.","Zurzeit auf {ort}. Man gewöhnt sich daran.","Ich bin gerade auf {ort}. Warum fragst du?/Ich bin gerade auf {ort}. Warum fragen Sie?","Auf {ort}, wie so oft in letzter Zeit."]),
"dienst":(["Was machst du beruflich?","Was ist dein Job?","Was machst du hier eigentlich?","Was ist deine Aufgabe?","als was arbeitest du"],["Was ist Ihre Aufgabe?","Was machen Sie beruflich?","Was genau tun Sie hier?"],
  ["Ich bin {dienst}. Das füllt den Tag, und manchmal auch die Nacht.","{dienst}. Es klingt wichtiger, als es sich morgens anfühlt.","Mein Dienst: {dienst}. Langweilig wird mir dabei selten.","Ich arbeite als {dienst}. Die meisten merken es erst, wenn ich einmal fehle.","{dienst}, und zwar gern. Meistens jedenfalls."]),
"alter":(["Wie alt bist du?","Darf ich fragen, wie alt du bist?","wie alt bist du eigentlich","Wie alt bist du denn?"],["Wie alt sind Sie?","Darf ich fragen, wie alt Sie sind?"],
  ["{alter}. Und bevor du fragst: Nein, ich fühle mich nicht so./{alter}. Und bevor Sie fragen: Nein, ich fühle mich nicht so.","Ich bin {alter}. Die Knie behaupten etwas anderes.","{alter} Jahre. Gezählt habe ich irgendwann nicht mehr so genau, aber es stimmt.","{alter}. Schätz das nächste Mal lieber nicht./{alter}. Schätzen Sie das nächste Mal lieber nicht.","{alter}. Das ist kein Geheimnis."]),
"name":(["Wie heißt du?","Wie war dein Name noch mal?","wie heißt du nochmal","Wer bist du?"],["Wie heißen Sie?","Mit wem spreche ich?","Wie war Ihr Name?"],
  ["{name}. Freut mich.","Ich bin {name}, {dienst}.","{name}. Merken musst du dir nur den ersten Teil./{name}. Den Vornamen dürfen Sie sich sparen.","{name}. Falsch geschrieben wird es ständig, richtig ausgesprochen fast nie."]),
"mag":(["Was machst du gern?","Hast du Hobbys?","Was machst du in deiner Freizeit?","Wofür interessierst du dich?","was sind deine hobbys"],["Was machen Sie in Ihrer Freizeit?","Haben Sie Hobbys?","Wofür interessieren Sie sich?"],
  ["{mag1} und {mag2}. Für beides reicht die Zeit nie.","Am liebsten {mag1}. Und wenn das nicht geht, dann {mag2}.","{mag1}, {mag2} und {mag3}. Je nachdem, wie müde ich bin.","{mag1}. Darüber könnte ich stundenlang reden, also Vorsicht.","Mit {mag1} bekommt man mich immer. Mit {mag2} meistens auch."]),
"gegen":(["Weißt du, wie ich heiße?","Weißt du, wer ich bin?","Weißt du überhaupt, mit wem du redest?","Kennst du meinen Namen?","Wie heiße ich?"],["Wissen Sie, wer ich bin?","Kennen Sie meinen Namen?","Wissen Sie noch, wie ich heiße?"],
  ["{gvor}, natürlich. So schnell vergesse ich niemanden./{ganrede}, natürlich. So schnell vergesse ich niemanden.","Du bist {gvor}. Hast du gedacht, ich hätte es vergessen?/Sie sind {ganrede}. Haben Sie gedacht, ich hätte es vergessen?","Klar, {gvor}. War das eine Prüfung?/Selbstverständlich, {ganrede}. War das eine Prüfung?","{gvor}. Und wenn du mich nachts weckst, weiß ich es auch noch./{ganrede}. Namen merke ich mir, Gesichter auch."]),
"zeit":(["Wie spät ist es bei dir?","Ist es bei dir schon spät?"],["Ist es bei Ihnen schon spät?","Welche Tageszeit haben Sie dort?"],
  ["Hier ist es {zeitw}. Genauer schaue ich gerade nicht hin.","Bei mir ist es {zeitw}.","Es ist {zeitw}, und so fühlt es sich auch an."]),
}
VERH={"ihr kennt euch noch kaum":(["Was denkst du über mich?","Wie gut kennen wir uns?","Magst du mich?"],["Wie gut kennen wir uns?","Was halten Sie von mir?"],["Wir kennen uns noch kaum. Frag mich in ein paar Wochen noch einmal./Wir kennen uns noch kaum. Fragen Sie mich in ein paar Wochen noch einmal.","Noch weiß ich wenig von dir. Aber ich bin neugierig./Noch weiß ich wenig von Ihnen. Aber ich bin neugierig."]),
"ihr kennt euch nur dienstlich":(["Wie gut kennen wir uns?","Was hältst du von mir?"],["Wie gut kennen wir uns?","Was halten Sie von mir?"],["Bisher nur aus dem Dienst. Dort wirkst du zuverlässig./Bisher nur aus dem Dienst. Dort wirken Sie zuverlässig.","Dienstlich kenne ich dich, privat noch gar nicht./Dienstlich kenne ich Sie, privat noch gar nicht."]),
"ihr seid Bekannte":(["Sind wir Freunde?","Was bin ich für dich?","Magst du mich?"],["Was halten Sie von mir?"],["Wir kennen uns ein wenig, und bisher gefällt mir, was ich sehe.","Du bist mir sympathisch. Für mehr müssten wir öfter reden als nur auf dem Gang./Sie sind mir sympathisch. Für mehr müssten wir öfter reden als nur auf dem Gang.","Bekannte, würde ich sagen. Der Rest braucht Zeit und ein paar gute Gespräche."]),
"ihr kennt euch gut":(["Magst du mich?","Was denkst du über mich?","Was bin ich für dich?"],["Was halten Sie von mir?","Vertrauen Sie mir?"],["Wir kennen uns gut genug, dass ich ehrlich sein kann: Ja, ich rede gern mit dir./Wir kennen uns gut genug, dass ich ehrlich sein kann: Ja, ich rede gern mit Ihnen.","Ich vertraue dir. Das sage ich nicht zu vielen./Ich vertraue Ihnen. Das sage ich nicht zu vielen.","Ich weiß, woran ich bei dir bin. Das ist selten geworden./Ich weiß, woran ich bei Ihnen bin. Das ist selten geworden.","Ja. Du hörst zu, bevor du redest, das fällt auf./Viel. Sie hören zu, bevor Sie reden, das fällt auf."]),
"ihr seid befreundet":(["Sind wir Freunde?","Was bin ich für dich?","Magst du mich?"],["Sind wir Freunde?"],["Natürlich sind wir Freunde. Sonst hätte ich längst aufgelegt.","Ja, wir sind Freunde. Und du schuldest mir noch einen Kaffee./Ja, wir sind Freunde. Auch wenn wir uns immer noch siezen.","Du bist jemand, bei dem ich mich nicht verstellen muss. Das ist Freundschaft, oder?/Bei Ihnen muss ich mich nicht verstellen. Das ist Freundschaft, denke ich."]),
"ihr seid eng befreundet":(["Was bin ich für dich?","Bin ich dir wichtig?","Kann ich dir vertrauen?"],["Kann ich Ihnen vertrauen?"],["Du gehörst zu den wenigen, die ich nachts wecken würde. Und umgekehrt./Sie gehören zu den wenigen, denen ich alles erzählen würde.","Sehr wichtig. Frag nicht so etwas, sonst werde ich noch rührselig./Unbedingt. Sie wissen mehr über mich als fast alle anderen."]),
"ihr seid zerstritten":(["Bist du noch böse auf mich?","Magst du mich noch?","Ist zwischen uns alles gut?"],["Sind Sie noch verärgert?","Ist zwischen uns alles in Ordnung?"],["Noch nicht ganz. Aber dass du fragst, hilft./Noch nicht ganz. Aber dass Sie fragen, hilft.","Der Streit sitzt mir noch in den Knochen. Reden wir lieber darüber, statt so zu tun, als wäre nichts."]),
"ihr seid ein Paar":(["Hattest du einen guten Tag?","Woran denkst du gerade?","Freust du dich, mich zu sehen?"],["Woran denken Sie?"],["An dich, und ob du heute schon etwas Richtiges gegessen hast.","Jetzt schon. Mit dir klingt der Tag gleich anders.","Und wie. Ich habe den ganzen Tag gesammelt, was ich dir erzählen will."])}
ZEIT={"Morgen":"früh am Morgen","Mittag":"mitten am Tag","Nachmittag":"Nachmittag","Abend":"Abend","Nacht":"tiefe Nacht"}
RANG="Fähnrich Leutnant Oberleutnant Hauptmann Major Oberst Kommandant Kapitän General Admiral Botschafter Senator Sergeant Korporal".split()
# Behauptungen über die Figur, die falsch oder richtig sind
HOCH=set("Kommandantin Werftleiter Ausbilderin Botschafterin Senatorin Kapitän Stabschefin Diplomatin Sicherheitschef Kommodore Ärztin Hafenmeisterin Quartiermeister Beraterin".split())   # wird man nicht mit neunzehn
def pruefung(r,k):
    s=k["sie"]; art=r.choice(("ort","heimat","dienst","alter","name")); v=k[art]; falsch=r.random()<.65; du=lambda a,b: b if s else a
    if art=="ort":
        x=ort(r) if falsch else v; q=r.choice([du(f"Bist du noch auf {x}?",f"Sind Sie noch auf {x}?"),du(f"Du bist doch auf {x}, oder?",f"Sie sind doch auf {x}, oder?")]); a=r.choice([f"Nein, ich bin auf {v}.",f"Auf {x}? Nein, ich bin auf {v}."]) if falsch else r.choice([f"Ja, immer noch auf {v}.",f"Ja, auf {v}. Woran hat man es gemerkt?"])
    elif art=="heimat":
        x=ort(r) if falsch else v; q=r.choice([du(f"Du kommst doch von {x}, oder?",f"Sie kommen doch von {x}, nicht wahr?"),du(f"Bist du auf {x} aufgewachsen?",f"Sind Sie auf {x} aufgewachsen?")]); a=r.choice([f"Nein, von {v}. {x} kenne ich nur vom Hörensagen.",f"Nein, ich bin von {v}. Das verwechseln viele."]) if falsch else r.choice([f"Ja, von {v}. Kennst du es?" if not s else f"Ja, von {v}. Kennen Sie es?",f"Stimmt, ich komme von {v}."])
    elif art=="dienst":
        x=r.choice([d for d in DIENSTE if d!=v]) if falsch else v; q=r.choice([du(f"Du bist {x}, stimmt's?",f"Sie sind {x}, richtig?"),du(f"Arbeitest du als {x}?",f"Arbeiten Sie als {x}?")]); a=r.choice([f"Nein, {v}. Das andere überlasse ich Leuten, die es können.",f"{x}? Nein, ich bin {v}."]) if falsch else r.choice([f"Ja, {v}. Mit Leib und Seele.",f"Stimmt, ich bin {v}."])
    elif art=="alter":
        x=v+r.choice((-9,-6,-4,5,7,11)) if falsch else v; q=du(f"Du bist {x}, oder?",f"Sie sind {x}, oder?"); a=(f"Nein, {v}. "+(du("Aber danke!","Aber danke!") if x<v else "So müde sehe ich hoffentlich nicht aus.")) if falsch else f"Ja, {v}. Gut geraten."
    else:
        x=next(y for y in (name(r).split()[0] for _ in range(99)) if y!=v.split()[0]) if falsch else v.split()[0]; q=du(f"Du bist {x}, oder?",f"Sie heißen {x}, richtig?"); a=f"Nein, ich heiße {v.split()[0]}. {x} kenne ich nicht." if falsch else f"Ja, {v}. Und niemand sonst."
    return q,a
DIENSTE="Hafenmeisterin,Händler,Pilotin,Wachoffizier,Sanitäterin,Technikerin,Archivar,Funkerin,Köchin,Mechaniker,Kommandantin,Adjutant,Dolmetscherin,Werftleiter,Ausbilderin,Navigator,Ärztin,Lageristin,Fahrer,Beraterin,Schreiber,Botschafterin,Ingenieur,Kundschafterin,Quartiermeister,Verwalterin,Feldwebel,Lehrerin,Musiker,Gärtnerin,Bibliothekar,Ermittlerin,Versorgungsoffizier,Geschützführerin,Wirt,Analystin,Hangarmeisterin,Kurier,Sekretärin,Schmied,Senatorin,Kapitän,Flügeladjutant,Stabschefin,Werftarbeiter,Diplomatin,Sicherheitschef,Kommodore".split(",")
def lade():
    """Feld -> Liste von (Gruppe, Wert, {Frageart: Antwort mit du/Sie})"""
    W=collections.OrderedDict((f,[]) for f in FELDER)
    for n,l in enumerate(open(os.path.join(HIER,"daten","leben.txt"),encoding="utf-8"),1):
        l=l.rstrip("\n")
        if not l or l[0]=="#": continue
        if l[0]=="@": f,g,w=l[1:].split("|"); W[f].append((g,w,{})); continue
        a,t=l.split(":",1); assert len(a)==1,(n,l); W[f][-1][2][a]=t
    for f,ws in W.items():
        for g,w,t in ws: assert set(t)>={a for (x,a) in FRAGEN if x==f},(f,w,sorted(t))
    return W
WERTE=lade()
def teil(t,sie): p=t.split("/"); return p[-1 if sie and len(p)>1 else 0]
def steckbrief(r,k):
    """Ergänzt eine Person um den festen Lebenslauf, passend zu Alter und Herkunft."""
    gr={"klon"} if k.get("klon") else {"jedi"} if k.get("jedi") else {"alle","reif" if k["alter"]>=26 else "jung"}
    for f,ws in WERTE.items():
        eigen=[w for g,w,_ in ws if g in gr] or [w for g,w,_ in ws if g=="alle"]; k.setdefault(f,r.choice(eigen))
    return k
def schreibe_spiel():
    z=os.path.join(HIER,"..","..","core","simulation","src","main","resources","ascendancy"); os.makedirs(z,exist_ok=True)
    with open(os.path.join(z,"leben.tsv"),"w",encoding="utf-8") as o:
        for f,ws in WERTE.items():
            for g,w,_ in ws: o.write(f"{f}\t{g}\t{w}\n")
if __name__=="__main__": schreibe_spiel(); print({f:len(w) for f,w in WERTE.items()})

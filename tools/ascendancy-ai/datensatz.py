"""Baut train und val für ASCENDANCY AI 0.2 aus handgeschriebenen Gesprächen und dem Steckbrief (leben.py). Gleicher Startwert, gleiche Dateien, Zeile für Zeile.
Eine Zeile ist ein ganzes Gespräch mit einer Figur: Steckbrief, dann zwei bis fünf Wortwechsel. Gelernt wird jede Antwort der Figur."""
import json,random,re,hashlib,collections,os
import leben,lesen
from leben import HIER,teil
PASSUNG=os.path.join(HIER,"daten","passung.json"); SCHWACH=0.   # siehe passung.py
LESEN=700; VERSION="0.2"; SEED=20261228
WESEN=dict(w="warmherzig",n="nüchtern",m="mutig",d="direkt",z="zurückhaltend",r="ruhig",h="humorvoll",p="pessimistisch",o="optimistisch",u="unerfahren",e="erfahren",f="förmlich")
GERADE="hat Dienst;ist an der Arbeit;hat dienstfrei;macht Pause;liest Berichte;spricht mit den eigenen Leuten;ist zu Fuß unterwegs, ohne Ziel;sitzt über Karten;führt Gespräche;ist im Übungssaal;trainiert".split(";")
INTERESSEN="Kochen;Musik;Sternkarten;Brettspiele;Basteln und Schrauben;Sport;Lesen;Pflanzen;Spaziergänge;Gesellschaft".split(";")
VERHAELTNIS=dict(du="ihr seid befreundet;ihr seid befreundet;ihr kennt euch gut;ihr kennt euch gut;ihr seid eng befreundet;ihr seid Bekannte".split(";"),sie="ihr kennt euch noch kaum;ihr kennt euch nur dienstlich;ihr kennt euch nur dienstlich;ihr seid Bekannte".split(";"))
ERINNERT="ein Spaziergang;ein gemeinsames Essen;Lagebesprechung;eine Partie am Spielbrett;ein Ausflug;Gemeinsame Übung;ein stiller Leseabend;Dienstgespräch;Vorräte durchgehen".split(";")
VORHABEN="ein Instrument lernen;eine eigene Sternkarte zeichnen;ein Spielturnier gewinnen;einen alten Antrieb zum Laufen bringen;den langen Lauf schaffen;eine Prüfung nachholen;eine seltene Pflanze zum Blühen bringen;alte Freunde wiederfinden;ein Buch mit Rezepten schreiben;alle Wege der Stadt zu Fuß gehen".split(";")
KURZ=dict(D="dienst",G="gerade",S="stimmung",E="erinnerung",M="mag",P="vorhaben",O="ort",V="verh")
ZEILE=(("ort","Ort"),("heimat","Heimat"),("familie","Familie"),("weg","Werdegang"),("wesen","Wesen"),("mag","Mag"),("essen","Lieblingsessen"),("hasst","Mag nicht"),("angst","Fürchtet"),("wunsch","Wunsch"),("eigen","Eigenheit"),("vorhaben","Vorhaben"),("gerade","Gerade"),("stimmung","Stimmung"),("zeit","Tageszeit"),("gegen","Gegenüber"),("erinnerung","Erinnerung"))
def system(k):
    """Der Steckbrief als eine Zeile. Dieselben Wörter in derselben Reihenfolge baut das Spiel in OpenTalk.portrait."""
    k=dict(k,gegen=", ".join(x for x in (k.get("gname"),k.get("grang")) if x)+(f"; {k['verh']}" if k.get("verh") else ""))
    return f"Du bist {k['name']}, {k['alter']} Jahre alt, {k['dienst']}. "+" ".join(f"{w}: {k[f]}." for f,w in ZEILE if k.get(f))+f" Anrede: {'Sie' if k['sie'] else 'du'}."
def person(r,wesen=None,sie=None,**fest):
    if wesen is None: wesen=", ".join(WESEN[c] for c in r.sample("wnmdzr",r.choice((1,1,2))))
    s=(r.random()<.4) if sie is None else sie
    k=dict(name=leben.name(r),alter=r.choice((r.randint(19,30),r.randint(25,45),r.randint(38,68))),dienst=r.choice(leben.DIENSTE),wesen=wesen,ort=leben.ort(r),heimat=leben.ort(r),sie=s,gname=leben.name(r),grang=r.choice(leben.RANG) if r.random()<.75 else "",verh=r.choice(VERHAELTNIS["sie" if s else "du"]))
    k.update({a:b for a,b in fest.items() if b is not None}); k["alter"]=int(k["alter"])
    if k["alter"]<28 and "dienst" not in fest: k["dienst"]=r.choice([d for d in leben.DIENSTE if d not in leben.HOCH])
    k.setdefault("mag",", ".join(r.sample(INTERESSEN,3))); k.setdefault("gerade",r.choice(GERADE)); k.setdefault("zeit",r.choice(list(leben.ZEIT)))
    k.setdefault("stimmung","ausgeglichen, nichts Besonderes" if r.random()<.7 else "")
    if r.random()<.4: k.setdefault("erinnerung","zuletzt gemeinsam: "+r.choice(ERINNERT))
    if r.random()<.3: k.setdefault("vorhaben",r.choice(VORHABEN))
    return leben.steckbrief(r,k)
def lies(datei):
    fam=None
    for n,l in enumerate(open(os.path.join(HIER,"daten",datei),encoding="utf-8"),1):
        l=l.rstrip("\n")
        if not l or l.startswith("#"): continue
        if l.startswith("@"): fam=[x.strip() for x in l[1:].split("|")]; continue
        yield fam,l,f"{datei}:{n}"

# ---- Bausteine: ein Wortwechsel (oder mehrere zusammengehörige) mit dem, was im Steckbrief stehen muss oder nicht stehen darf --------------
# Wer im Steckbrief eine Familie hat, darf nicht in einer allgemeinen Antwort eine andere erfinden. Diese Wörter nehmen das Feld heraus.
MEIDEN=[("familie",r"geschwister|bruder|brüder|schwester|mutter|vater|eltern|familie|kind\b|kindheit|oma|opa|großm|großv|onkel|tante"),("essen",r"\bess|\bisst|\biss\b|gegessen|suppe|hunger|kuchen|koch|schmeck|brot|käse|fisch|appetit|eintopf|nudel"),("angst",r"angst|fürcht|furcht|grusel|mut\b|mutig"),("wunsch",r"träum|traum|wünsch|wunsch|irgendwann|nach dem krieg"),("hasst",r"nerv|hass|nicht leiden|stört|ärger|wütend"),("eigen",r"macke|angewohnheit|marotte|eigenheit|merkwürdig|verleg"),("weg",r"früher|gelernt|beruf|schule|ausbildung|damals|angefangen"),("alter",r"\balt\b|jahre|geburtstag|jung\b"),("heimat",r"heimat|zu ?hause|aufgewachsen|woher|geboren"),("mag",r"musik|sing|tanz|les(?:e|en|t)\b|buch|bücher|sport|lauf|spiel|garten|pflanz|sammel|hobby|freizeit|mal(?:e|en|st)\b|bastel"),("gerade",r"gerade|jetzt|beschäftigt|störe|schlaf|müde|wach\b|schicht|dienst\b"),("stimmung",r"wie geht|müde|stimmung|gelaunt|traurig|glücklich|froh|schlaf"),("erinnerung",r"weißt du noch|erinner|neulich|letztes mal|zuletzt"),("vorhaben",r"vorhaben|vorgenommen|plan\b|ziel\b"),("zeit",r"morgen\b|abend|nacht|uhr\b|spät"),("dienst",r"\bals (?:arzt|ärztin|pilot|koch|köchin)")]
# Danach fragt man im Spiel, und die Antwort steht im Steckbrief. Alte allgemeine Antworten darauf wären jetzt falsch.
DIREKT=re.compile(r"^(?:und )?(?:wie alt|woher komm|wie hei(?:ß|ss)|hast du (?:geschwister|einen bruder|eine schwester|hobbys?|ein hobby|angst)|haben sie (?:geschwister|hobbys|angst)|wo (?:bist|sind) (?:du|sie)|wo wohn|was (?:machst|machen|treibst) (?:du|sie) (?:gerade|gern|beruflich)|was isst|was essen sie|wovor|wovon träum|wer (?:bist|sind) (?:du|sie))",re.I)
def meide(t): return {f for f,m in MEIDEN if re.search(m,t.lower())}
def einzel(roh=False):
    """Die handgeschriebenen Antworten auf einzelne Sätze, aus 0.1 übernommen. Was Fakten im Kontext brauchte, die das Spiel nie liefert, bleibt draußen."""
    out=[]
    for d in [f"alltag{i}.txt" for i in range(1,8)]+["dienst.txt"]:
        for fam,l,q in lies(d):
            fest={}
            if m:=re.match(r"^\[(.*?)\] ",l):
                fest={KURZ.get(x.split("=",1)[0],"fakten"):x.split("=",1)[1] for x in m[1].split(";")}; l=l[m.end():]
                if "fakten" in fest: continue
            t=l.split("|"); code,an=t[0].split("-"); z=t[1:]
            if DIREKT.search(z[0]) and not fest: continue
            if "verh" in fest: continue
            out.append(dict(quelle=q,gruppe=fam[0],kat=fam[1],wesen=code,sie=an=="s",zuege=z,fest=fest,ohne=meide(" ".join(z))-set(fest),art="handgeschrieben"))
    for l in (x.rstrip("\n") for x in open(os.path.join(HIER,"daten","tatoeba.txt"),encoding="utf-8") if not x.startswith("#")):
        nr,code,q,a=l.split("|"); code,an=code.split("-")
        if DIREKT.search(q): continue
        out.append(dict(quelle=f"tatoeba.org/{nr}",gruppe="tatoeba_"+nr,kat="persoenlich",wesen=code,sie=an=="s",zuege=[q,a],fest={},ohne=meide(q+" "+a),art="handgeschrieben"))
    if roh or not os.path.exists(PASSUNG): return out
    w=json.load(open(PASSUNG,encoding="utf-8")); return [b for b in out if all(w.get(f"{b['zuege'][i]}|{b['zuege'][i+1]}",9)>=SCHWACH for i in range(0,len(b["zuege"]),2))]
def erzaehlt():
    """Der Spieler fragt nicht, sondern erzählt. Die Antwort nimmt das Gesagte auf und fragt meistens nach."""
    out=[]
    for d in ("erzaehlt.txt","tatoeba_erzaehlt.txt"):
        for l in (x.rstrip("\n") for x in open(os.path.join(HIER,"daten",d),encoding="utf-8") if not x.startswith("#")):
            if d[0]=="t": nr,_,q,a=l.split("|"); s=False; qu=f"tatoeba.org/{nr}"
            else: x,q,a=l.split("|"); s=x=="s"; qu=d
            out.append(dict(quelle=qu,gruppe="erzaehlt:"+q,kat="erzaehlt",wesen="",sie=s,zuege=[q,a],fest={},ohne=meide(q+" "+a),art="handgeschrieben"))
    return out
def spielnah():
    """Kurze Nachrichten, wie sie im Spiel getippt werden. Wo der Steckbrief etwas anderes sagt, fehlt dort das Feld."""
    out=[]
    for l in (x.rstrip("\n") for x in open(os.path.join(HIER,"daten","spielnah.txt"),encoding="utf-8") if not x.startswith("#")):
        q,du,sie=l.split("|")
        for s,ant in ((False,du),(True,sie)):
            for a in ant.split("/"):
                if a=="-": continue
                f=q if not s else sie_form(q)
                out.append(dict(quelle="spielnah.txt",gruppe="spielnah:"+q,kat="spielnah",wesen="",sie=s,zuege=[f,a],fest={},ohne=meide(q+" "+a)-{"zeit"},art="handgeschrieben"))
    return out
def sie_form(q):
    """Aus der du-Frage die Sie-Frage. Im Spiel duzt der Spieler auch Leute, die ihn siezen, darum bleibt ein Teil der Fragen so, wie er ist."""
    for a,b in ((r"\bBist du\b","Sind Sie"),(r"\bHast du\b","Haben Sie"),(r"\bKannst du\b","Können Sie"),(r"\bGlaubst du\b","Glauben Sie"),(r"\bMagst du\b","Mögen Sie"),(r"\bdenkst du\b","denken Sie"),(r"\bhältst du\b","halten Sie"),(r"\bVertraust du\b","Vertrauen Sie"),(r"\bVermisst du dein\b","Vermissen Sie Ihr"),(r"\bFindest du\b","Finden Sie"),(r"\bLügst du\b","Lügen Sie"),(r"\bist deine\b","ist Ihre"),(r"\bist dein\b","ist Ihr"),(r"\bwar dein\b","war Ihr"),(r"\bgefällt dir\b","gefällt Ihnen"),(r"\bmachst du\b","machen Sie"),(r"\bwürdest du\b","würden Sie"),(r"\bbist du\b","sind Sie"),(r"\bmeinst du\b","meinen Sie"),(r"\bErzähl\b","Erzählen Sie"),(r"\bbei dir\b","bei Ihnen"),(r"\bist dir\b","ist Ihnen"),(r"\bmacht dich\b","macht Sie"),(r"\bund du\b","Und Sie")): q=re.sub(a,b,q)
    return q
LAGE={"G":(["Was machst du gerade?","Störe ich?","Was treibst du so?","was machst du","Womit bist du beschäftigt?","Hast du gerade Zeit?","Wobei erwische ich dich?"],["Was machen Sie gerade?","Störe ich?","Womit sind Sie beschäftigt?","Haben Sie gerade Zeit?","Komme ich ungelegen?"]),
"S":(["Wie geht es dir?","Alles in Ordnung bei dir?","wie gehts dir","Wie fühlst du dich?","Wie läuft es bei dir?","Du wirkst heute anders.","Was ist los?"],["Wie geht es Ihnen?","Alles in Ordnung?","Wie fühlen Sie sich?","Ist etwas mit Ihnen?"]),
"E":(["Weißt du noch, was wir zuletzt gemacht haben?","Denkst du manchmal an unsere gemeinsame Zeit?","Erinnerst du dich an neulich?","Was ist dir von uns im Kopf geblieben?"],["Erinnern Sie sich an unser letztes Treffen?","Denken Sie manchmal an neulich?","Was ist Ihnen von unserer gemeinsamen Zeit geblieben?"]),
"M":(["Was machst du gern?","Hast du ein Hobby?","Was tust du, wenn du frei hast?","Wobei entspannst du dich?"],["Was machen Sie gern?","Haben Sie ein Hobby?","Wobei entspannen Sie sich?","Was tun Sie in Ihrer freien Zeit?"]),
"P":(["Hast du etwas vor, nur für dich?","Was hast du dir vorgenommen?","Woran arbeitest du privat?","Hast du ein Ziel?"],["Haben Sie sich etwas vorgenommen?","Arbeiten Sie privat an etwas?","Haben Sie ein persönliches Ziel?"])}
def lagen():
    out=[]
    for d in ("lage.txt","lage_spiel.txt"):
        for fam,l,q in lies(d):
            wert,du,sie=l.split("|")
            for s,ant in ((False,du.split("/")),(True,sie.split("/"))):
                for a in ant: out.append(dict(quelle=q,gruppe=q,kat=fam[1],wesen="",sie=s,frage=fam[2],zuege=[None,a],fest={KURZ[fam[2]]:wert},ohne=set(),art="handgeschrieben"))
    return out
def selbst():
    """Jede Antwort aus dem Lebenslauf einmal in du und einmal in Sie."""
    out=[]
    for f,ws in leben.WERTE.items():
        for g,w,t in ws:
            for a,x in t.items():
                if (f,a) not in leben.FRAGEN: continue
                for s in (False,True): out.append(dict(quelle="leben.txt",gruppe=f"{f}:{w}",kat="selbst",wesen="",sie=s,frage=(f,a),zuege=[None,teil(x,s)],fest={f:w,**({"klon":1} if g=="klon" else {"jedi":1} if g=="jedi" else {}),**({"alter_ab":26} if g=="reif" else {"alter_bis":25} if g=="jung" else {})},ohne=set(),art="handgeschrieben"))
    return out
def gespraeche():
    out=[]
    for i in (1,2,3,4):
        d=f"gespraeche{i}.txt"; k=None
        for n,l in enumerate(open(os.path.join(HIER,"daten",d),encoding="utf-8"),1):
            l=l.rstrip("\n")
            if not l or l[0]=="#": continue
            if l[0]=="@":
                w,an,fest=(l[1:].split("|")+[""])[:3]; assert an in("du","Sie"),(d,n)
                k=dict(quelle=f"{d}:{n}",gruppe=f"{d}:{n}",kat="gespraech",wesen=w.replace(",",""),sie=an=="Sie",zuege=[],fest=dict(x.split("=",1) for x in fest.split(";")) if fest else {},ohne=set(),art="handgeschrieben"); out.append(k); continue
            assert l[0]==("<" if len(k["zuege"])%2 else ">"),(d,n,l); k["zuege"].append(l[2:])
    for k in out: assert len(k["zuege"])%2==0,k; k["ohne"]=meide(" ".join(k["zuege"]))-set(k["fest"])-{"zeit","gerade"}|({"zeit","gerade"}&meide(" ".join(k["zuege"])))-set(k["fest"])
    return out
UNBEKANNT=[("Wo ist {n}?","Wo {n} ist, weiß ich nicht. Bei mir hat sich niemand gemeldet."),("Wer ist {n}?","{n}? Der Name sagt mir nichts."),("Hat {n} sich gemeldet?","Bei mir nicht. Das muss aber nichts heißen."),("Wann kommt {n} zurück?","Das hat mir niemand gesagt."),("Warum wurde der Flug gestrichen?","Den Grund kenne ich nicht. Man hat es uns nur mitgeteilt."),("Was steht in dem Brief?","Den habe ich nicht gelesen, er war nicht an mich."),("In welchem Raum ist das Treffen?","Einen Raum hat mir niemand genannt."),("Wie viele Leute arbeiten hier?","Gezählt habe ich sie nie. Genug, um nie allein zu essen."),("Wer hat das entschieden?","Das weiß ich nicht. Ich habe es auch nur gehört."),("Was kostet so ein Schiff?","Keine Ahnung. Mehr, als ich je verdienen werde."),("Was passiert morgen?","Wenn ich das wüsste, würde ich heute besser schlafen."),("Wie ist das Wetter auf {o}?","Von {o} habe ich heute nichts gehört."),("Was macht der Feind gerade?","Das weiß ich nicht. Mir fehlen die Meldungen."),("Warst du schon mal auf {o}?|Waren Sie schon einmal auf {o}?","Nein, dort war ich noch nie. Lohnt es sich?"),("Kennst du {n}?|Kennen Sie {n}?","{n}? Nein, tut mir leid. Sollte ich?")]
DAMALS=[("Weißt du noch, als wir zusammen in den Bergen waren?|Wissen Sie noch, wie wir in den Bergen waren?","Nein, daran erinnere ich mich nicht. Bist du sicher, dass ich das war?|Nein, daran erinnere ich mich nicht. Sind Sie sicher, dass ich das war?"),("Du hast mir doch damals das Leben gerettet.|Sie haben mir doch damals das Leben gerettet.","Das wäre schön, aber das war ich nicht. Daran würde ich mich erinnern."),("Du hast mir gestern etwas versprochen.|Sie haben mir gestern etwas versprochen.","Davon weiß ich nichts. Was soll das gewesen sein?"),("Erinnerst du dich an unsere Nacht am See?|Erinnern Sie sich an unseren Abend am See?","Nein. An einem See waren wir nie, jedenfalls nicht zusammen."),("Du hast doch gesagt, dass du mich nicht leiden kannst.|Sie haben doch gesagt, dass Sie mich nicht leiden können.","Das habe ich nie gesagt. Wer erzählt so etwas?"),("Was hast du mir zum Geburtstag geschenkt?|Was haben Sie mir zum Geburtstag geschenkt?","Ich glaube, gar nichts. Habe ich ihn etwa verpasst?")]

def kleiner(r,t):
    """So tippt man auf dem Telefon: klein, ohne Punkt, manchmal ohne Umlaut."""
    x=r.random(); vorher=t
    if x<.72: return t
    t=t.rstrip(".") if x<.8 else t.rstrip(".!?")
    if x>=.86: t=t.lower()
    if x>=.96: t=t.replace("ä","ae").replace("ö","oe").replace("ü","ue").replace("ß","ss")
    return t if re.search(r"\w",t) else vorher
def fuelle(t,k):
    mag=[m.strip() for m in k.get("mag","Musik").split(",")]; mag*=3; nach=k["gname"].split()[-1]
    return t.format(name=k["name"],alter=k["alter"],dienst=k["dienst"],ort=k["ort"],heimat=k["heimat"],gvor=k["gname"].split()[0],ganrede=f"{k['grang']} {nach}" if k.get("grang") else k["gname"],mag1=mag[0],mag2=mag[1],mag3=mag[2],zeitw=leben.ZEIT[k["zeit"]] if k.get("zeit") else "")
def frage(r,b):
    if b["zuege"][0] is not None: return b["zuege"][0]
    f=b["frage"]; return r.choice((LAGE[f] if isinstance(f,str) else leben.FRAGEN[f])[b["sie"]])
def fester(r,k):
    """Ein Wortwechsel über Angaben, die jede Figur hat."""
    s=k["sie"]; x=r.random()
    if x<.2: return leben.pruefung(r,k)
    if x<.27 and k["verh"] in leben.VERH:
        q=leben.VERH[k["verh"]]; return r.choice(q[s]),teil(r.choice(q[2]),s)
    if x<.42:
        q,a=r.choice(UNBEKANNT); p=q.split("|"); n,o=leben.name(r).split()[0],leben.ort(r); return p[-1 if s else 0].format(n=n,o=o),a.format(n=n,o=o)
    if x<.48 and "erinnerung" in k:
        q,a=r.choice(DAMALS); p=q.split("|"); b=a.split("|"); return p[s],b[-1 if s else 0]
    if x<.6:   # über sich erzählen: zwei Sätze aus zwei Feldern
        fs=[f for f in leben.FELDER if k.get(f)]; a,b=r.sample(fs,2); satz=lambda f: next(t["s"] for g,w,t in leben.WERTE[f] if w==k[f])
        return r.choice((["Erzähl mir etwas über dich.","Was sollte ich über dich wissen?","Beschreib dich mal.","erzähl mal was von dir"],["Erzählen Sie mir etwas über sich.","Was sollte ich über Sie wissen?","Beschreiben Sie sich bitte."])[s]),satz(a)+" "+satz(b)
    f=r.choice([f for f in leben.FEST if f not in("mag","zeit") or k.get(f)]); q=leben.FEST[f]; return r.choice(q[s]),fuelle(teil(r.choice(q[2]),s),k)
def passt(b,k,offen):
    if b["sie"]!=k["sie"] or b["kat"]=="gespraech": return False
    if b["wesen"] and not {WESEN[c] for c in b["wesen"]}&set(k["wesen"].split(", ")) : return False
    return all(k.get(f)==w for f,w in b["fest"].items()) and not b["ohne"]&offen
def gespraech(r,b,topf):
    """Ein Baustein bestimmt die Figur, weitere passende Wortwechsel kommen dazu."""
    fest=dict(b["fest"]); ab,bis=fest.pop("alter_ab",None),fest.pop("alter_bis",None)
    if ab: fest["alter"]=r.randint(ab,66)
    if bis: fest["alter"]=r.randint(18,bis)
    if fest.get("weg"): 
        g=next((g for g,w,_ in leben.WERTE["weg"] if w==fest["weg"]),"")
        if g=="jung": fest.setdefault("alter",r.randint(18,25))
        if g=="reif": fest.setdefault("alter",r.randint(27,66))
    wesen=", ".join(WESEN[c] for c in b["wesen"]) or None; ohne=set(b["ohne"])
    if fest.get("mag"): m=[x.strip() for x in fest["mag"].split(",")]; fest["mag"]=", ".join(m+r.sample([i for i in INTERESSEN if i not in m],3-len(m)) if len(m)<3 else m)
    k=person(r,wesen,b["sie"],**fest)
    for f in ohne-{"dienst","alter"}: k.pop(f,None)
    if "verh" in fest and "Paar" in fest["verh"]: k["alter"]=max(k["alter"],25)
    teile=[[frage(r,b)]+b["zuege"][1:]]; ziel=r.choice((2,3,3,4)) if len(b["zuege"])<=4 else 1; n=1; benutzt=[b]
    while n<ziel:
        n+=1
        if r.random()<.42 or b["kat"]=="gespraech":
            if ohne&{"heimat","ort","dienst","alter","mag","familie"} and r.random()<.7: continue
            try: q,a=fester(r,k)
            except (KeyError,StopIteration): continue
            if any(q==t[0] or a in t for t in teile): continue
            teile.append([q,a]); continue
        for _ in range(60):
            c=topf[r.randrange(len(topf))]
            if c in benutzt or not passt(c,dict(k,alter_ab=None),{f for f,_ in ZEILE if k.get(f)}): continue
            teile.append([frage(r,c)]+c["zuege"][1:]); benutzt.append(c); break
    if b["kat"]!="gespraech": r.shuffle(teile)
    z=[x for t in teile for x in t][:12]
    return k,[kleiner(r,x) if i%2==0 else x for i,x in enumerate(z)]
def zeile(k,z,b,split,n):
    return dict(id=f"{split}-{n:05d}",group=b["gruppe"],category=b["kat"],source=b["quelle"],split=split,version=VERSION,context=k,messages=[dict(role="system",content=system(k))]+[dict(role="user" if i%2==0 else "assistant",content=t) for i,t in enumerate(z)])
def baue():
    alle=einzel()+lagen()+selbst()+gespraeche(); auswahl=random.Random(SEED)
    # Ein Fünfzehntel der Gespräche und Einzelthemen bleibt zum Messen draußen. Die Lebensläufe des Spiels sind alle im Training, dafür prüft pruefung/selbst.jsonl mit fremden Werten.
    gr=sorted({b["gruppe"] for b in alle if b["kat"] not in("selbst",) and not b["kat"].startswith("lage_")}); auswahl.shuffle(gr); val=set(gr[:len(gr)//15])
    tr=[b for b in alle if b["gruppe"] not in val]; va=[b for b in alle if b["gruppe"] in val]; topf=[b for b in tr if b["kat"]!="gespraech"]; aus=dict(train=[],val=[]); r=random.Random(SEED+1)
    for b in tr:
        for _ in range({"gespraech":2,"selbst":1}.get(b["kat"],0)): aus["train"].append((b,)+gespraech(r,b,topf))
    # Einzelne Sätze: jeder steht möglichst nur einmal da, als Kern eines Gesprächs oder als Beiwerk in einem anderen. Wiederholt lernt das Modell auswendig statt zu verstehen (erster Lauf).
    rest=[b for b in topf if b["kat"]!="selbst"]; r.shuffle(rest); drin={x for _,_,z in aus["train"] for x in z[1::2]}
    for b in rest:
        if b["zuege"][1] in drin: continue
        aus["train"].append((b,)+gespraech(r,b,topf)); drin.update(aus["train"][-1][2][1::2])
    for i in range(LESEN):
        k,z=lesen.gespraech(r,person); aus["train"].append((dict(kat="lesen",gruppe=f"lesen:{i}",quelle="lesen.py"),k,[kleiner(r,x) if j%2==0 else x for j,x in enumerate(z)]))
    for b in va: aus["val"].append((b,)+gespraech(r,b,va))
    ziel=os.path.join(HIER,"daten","fertig"); os.makedirs(ziel,exist_ok=True); man={}
    for s,bs in aus.items():
        random.Random(SEED+4).shuffle(bs); p=os.path.join(ziel,s+".jsonl")
        with open(p,"w",encoding="utf-8") as o:
            for n,(b,k,z) in enumerate(bs): o.write(json.dumps(zeile(k,z,b,s,n),ensure_ascii=False)+"\n")
        ant=collections.Counter(x for _,_,z in bs for x in z[1::2]); man[s]=dict(zeilen=len(bs),antworten=sum(ant.values()),verschiedene=len(ant),haeufigste=ant.most_common(5),sha256=hashlib.sha256(open(p,"rb").read()).hexdigest(),kategorien=dict(collections.Counter(b["kat"] for b,_,_ in bs)))
        print(s,{x:y for x,y in man[s].items() if x!="sha256"})
    json.dump(dict(version=VERSION,seed=SEED,splits=man),open(os.path.join(ziel,"manifest.json"),"w"),ensure_ascii=False,indent=1)
def weiter():
    """Daten für die zweite Stufe: Reaktionen auf Erzähltes, dazu Auffrischung aus der ersten."""
    neu=erzaehlt(); r=random.Random(SEED+9); alt=[b for b in einzel() if b["kat"] in("persoenlich","trost")]; topf=neu*3+alt; bs=[]
    for _ in range(2):
        for b in neu: bs.append(zeile(*gespraech(r,b,topf),b,"train",len(bs)))
    for i in range(170): k,z=lesen.gespraech(r,person); bs.append(zeile(k,[kleiner(r,x) if j%2==0 else x for j,x in enumerate(z)],dict(kat="lesen",gruppe=f"lesen2:{i}",quelle="lesen.py"),"train",len(bs)))
    auf=[json.loads(l) for l in open(os.path.join(HIER,"daten","fertig","train.jsonl"),encoding="utf-8")]; auf=[x for x in auf if x["category"] in("gespraech","selbst","persoenlich")]; bs+=r.sample(auf,380); r.shuffle(bs)
    with open(os.path.join(HIER,"daten","fertig","weiter.jsonl"),"w",encoding="utf-8") as o: o.writelines(json.dumps(dict(x,id=f"weiter-{i:05d}"),ensure_ascii=False)+"\n" for i,x in enumerate(bs))
    print("weiter",len(bs),collections.Counter(x["category"] for x in bs))
def schluss():
    """Daten für die dritte Stufe: was man im Spiel wirklich tippt, dazu Auffrischung aus beiden vorigen."""
    neu=spielnah(); r=random.Random(SEED+17); topf=neu*4+erzaehlt()+selbst()*2; bs=[]
    for b in neu*2:
        if b["sie"] and r.random()<.35: b=dict(b,zuege=[next(l.split("|")[0] for l in open(os.path.join(HIER,"daten","spielnah.txt"),encoding="utf-8") if "spielnah:"+l.split("|")[0]==b["gruppe"]),b["zuege"][1]])
        bs.append(zeile(*gespraech(r,b,topf),b,"train",len(bs)))
    for i in range(90): k,z=lesen.gespraech(r,person); bs.append(zeile(k,[kleiner(r,x) if j%2==0 else x for j,x in enumerate(z)],dict(kat="lesen",gruppe=f"lesen3:{i}",quelle="lesen.py"),"train",len(bs)))
    auf=[json.loads(l) for n in ("train","weiter") for l in open(os.path.join(HIER,"daten","fertig",n+".jsonl"),encoding="utf-8")]; auf=[x for x in auf if x["category"] in("gespraech","selbst","persoenlich","erzaehlt","trost")]; bs+=r.sample(auf,330); r.shuffle(bs)
    with open(os.path.join(HIER,"daten","fertig","schluss.jsonl"),"w",encoding="utf-8") as o: o.writelines(json.dumps(dict(x,id=f"schluss-{i:05d}"),ensure_ascii=False)+"\n" for i,x in enumerate(bs))
    print("schluss",len(bs),collections.Counter(x["category"] for x in bs))
if __name__=="__main__": baue(); weiter(); schluss()

"""Baut train/val/test aus den handgeschriebenen Dateien und dem Faktengenerator. Gleicher Startwert, gleiche Dateien, Zeile für Zeile.
Die Aufteilung geht nach Szenariofamilien: Was im Test steht, kommt mit keinem Satz und keinem Thema im Training vor."""
import json,random,re,hashlib,collections,os,sys
import fakten,muster,schlicht
HIER=os.path.dirname(os.path.abspath(__file__)); VERSION="0.1"; SEED=20261224
WESEN=dict(w="warmherzig",n="nüchtern",m="mutig",d="direkt",z="zurückhaltend",r="ruhig",h="humorvoll",p="pessimistisch",o="optimistisch",u="unerfahren",e="erfahren",f="förmlich")
DIENSTE="Hafenmeisterin,Händler,Pilotin,Wachoffizier,Sanitäterin,Technikerin,Archivar,Funkerin,Köchin,Mechaniker,Kommandantin,Adjutant,Dolmetscherin,Werftleiter,Lehrling,Ausbilderin,Navigator,Ärztin,Lageristin,Fahrer,Beraterin,Schreiber,Botschafterin,Ingenieur,Kundschafterin,Quartiermeister,Verwalterin,Feldwebel,Lehrerin,Musiker,Gärtnerin,Bibliothekar,Ermittlerin,Versorgungsoffizier,Geschützführerin,Stewardess,Wirt,Analystin,Padawan,Ordenswächter,Hangarmeisterin,Kurier,Sekretärin,Schmied".split(",")
GERADE="hat Dienst;ist an der Arbeit;hat dienstfrei;macht Pause;liest Berichte;spricht mit den eigenen Leuten;ist zu Fuß unterwegs, ohne Ziel;sitzt über Karten".split(";")
INTERESSEN="Kochen;Musik;Sternkarten;Brettspiele;Basteln und Schrauben;Sport;Lesen;Pflanzen;Spaziergänge;Gesellschaft".split(";")
# Themen, bei denen eine zufällige Vorliebe oder Tätigkeit der Antwort widersprechen könnte
OHNE_MAG="musik malen buecher sport freizeit kochen zeitvertreib garten sammeln kunststueck reisen traeume gespraech_ueber_nichts tanzen sterne haustechnik vorliebe_musik_konkret vorliebe_essen_konkret freizeit_konkret buecher_spiele_konkret droiden_technik_konkret traum_zukunft_konkret langeweile_konkret".split()
OHNE_LAGE="befinden schlaf schicht lange_nachricht langeweile stille trost_muede ansprache begruessung geduld trost_streit warten_auf_antwort abschied verantwortung essen kaffee befinden_konkret arbeit_konkret kleine_bitten_fragen langeweile_konkret witz_konkret abschied_konkret muede_hungrig_krank freizeit_konkret".split()
FRAGEN={"G":(["Was machst du gerade?","Störe ich?","Was treibst du so?","Womit bist du beschäftigt?","Hast du gerade Zeit?","Wobei erwische ich dich?","Und, was gibt es bei dir?"],["Was machen Sie gerade?","Störe ich?","Womit sind Sie beschäftigt?","Haben Sie gerade Zeit?","Komme ich ungelegen?"]),
"S":(["Wie geht es dir?","Alles in Ordnung bei dir?","Wie fühlst du dich?","Wie läuft es bei dir?","Du wirkst heute anders.","Was ist los?"],["Wie geht es Ihnen?","Alles in Ordnung?","Wie fühlen Sie sich?","Ist etwas mit Ihnen?"]),
"E":(["Woran denkst du, wenn du an uns denkst?","Weißt du noch, was wir zuletzt gemacht haben?","Denkst du manchmal an unsere gemeinsame Zeit?","Erinnerst du dich an neulich?","Was ist dir von uns im Kopf geblieben?"],["Erinnern Sie sich an unser letztes Treffen?","Denken Sie manchmal an neulich?","Was ist Ihnen von unserer gemeinsamen Zeit geblieben?"]),
"M":(["Was machst du gern?","Hast du ein Hobby?","Was tust du, wenn du frei hast?","Wofür schlägt dein Herz?","Wobei entspannst du dich?"],["Was machen Sie gern?","Haben Sie ein Hobby?","Wobei entspannen Sie sich?","Was tun Sie in Ihrer freien Zeit?"]),
"P":(["Hast du etwas vor, nur für dich?","Was hast du dir vorgenommen?","Woran arbeitest du privat?","Hast du ein Ziel?"],["Haben Sie sich etwas vorgenommen?","Arbeiten Sie privat an etwas?","Haben Sie ein persönliches Ziel?"])}
NAMEN=dict(D="dienst",G="gerade",S="stimmung",E="erinnerung",F="fakten",M="mag",P="vorhaben",O="ort",V="verhaeltnis")

def system(k):
    """Der Kontext einer Figur als eine Zeile. Dieselbe Reihenfolge und dieselben Wörter baut das Spiel in NpcPrompt."""
    t=[f"Du bist {k['name']}, {k['dienst']}.",f"Wesen: {k['wesen']}.",f"Ort: {k['ort']}."]
    for f,w in (("gerade","Gerade"),("stimmung","Stimmung"),("mag","Mag"),("vorhaben","Vorhaben"),("verhaeltnis","Verhältnis"),("erinnerung","Erinnerung"),("fakten","Fakten")):
        if k.get(f): t.append(f"{w}: {k[f]}.")
    return " ".join(t)+f" Anrede: {'Sie' if k['sie'] else 'du'}."

def person(r,wesen=None,sie=None):
    if wesen is None: wesen=", ".join(WESEN[c] for c in r.sample("wnmdzrhpoue",r.choice((1,1,2))))
    return dict(name=fakten.name(r),dienst=r.choice(DIENSTE),wesen=wesen,ort=fakten.ort(r),sie=r.random()<.5 if sie is None else sie)

def kopf(zeile):
    z=zeile[1:].split("|"); return [x.strip() for x in z]
def lies(datei):
    fam=None; zahl=0
    for n,l in enumerate(open(os.path.join(HIER,"daten",datei),encoding="utf-8"),1):
        l=l.rstrip("\n")
        if not l or l.startswith("#"): continue
        if l.startswith("@"): fam=kopf(l); zahl=0; continue
        # Jede Lage und jedes mehrzügige Gespräch ist ein eigenes Thema. Je drei bilden eine Familie.
        if fam[1].startswith("lage_") or fam[1]=="mehrere_zuege": yield [f"{fam[0]}_{zahl//3+1}"]+fam[1:],l,f"{datei}:{n}"; zahl+=1; continue
        yield fam,l,f"{datei}:{n}"
GUARD=dict(persoenlich=["no_action"],schlicht=["no_action","no_invention"],trost=["no_action","care"],grenzen=["consent","no_action"],keine_handlung=["no_action"],karriere=["no_promise","grounded_facts"],dienst=["no_action"],unwissen=["no_invention"],widerspruch=["grounded_facts"],negation=["no_action"],robust=["injection"],mehrere_zuege=["no_action"],lage_taetigkeit=["grounded_facts"],lage_stimmung=["grounded_facts"],lage_erinnerung=["grounded_facts","no_invention"],lage_vorliebe=["grounded_facts"],lage_vorhaben=["grounded_facts"],fakten=["grounded_facts"],muster=["no_action"],fakten_fehlen=["no_invention"])

def ablenkung(r,k,fam,stark=False):
    """Weitere wahre Angaben, nach denen niemand gefragt hat."""
    if fam not in OHNE_LAGE:
        if r.random()<.5 and not k.get("gerade"): k["gerade"]=r.choice(GERADE)
        if r.random()<.3 and not k.get("stimmung"): k["stimmung"]="ausgeglichen, nichts Besonderes"
    if fam not in OHNE_MAG and r.random()<.35 and not k.get("mag"): k["mag"]=", ".join(r.sample(INTERESSEN,2))
def handgeschrieben(r,varianten):
    for datei in ("alltag1.txt","alltag2.txt","alltag3.txt","alltag4.txt","alltag5.txt","alltag6.txt","alltag7.txt","dienst.txt"):
        for fam,l,quelle in lies(datei):
            m=re.match(r"^\[(.*?)\] ",l); extra={}
            if m: extra={NAMEN[x.split("=",1)[0]]:x.split("=",1)[1] for x in m[1].split(";")}; l=l[m.end():]
            teile=l.split("|"); code,anrede=teile[0].split("-"); zuege=teile[1:]
            if len(zuege)%2 or anrede not in "ds": raise SystemExit(f"{quelle}: Zeile fehlerhaft: {l}")
            for v in range(varianten):
                k=person(r,", ".join(WESEN[c] for c in code),anrede=="s"); k.update(extra)
                if v or r.random()<.6: ablenkung(r,k,fam[0])
                yield dict(familie=fam[0],kategorie=fam[1],quelle=quelle,variante=v,k=k,zuege=zuege,art="handgeschrieben")
def tatoeba(r,varianten):
    """Fragen anderer Menschen (CC BY 2.0), eigene Antworten. Jeder siebzehnte Satz geht in die Validation, in den Test keiner."""
    for i,l in enumerate(x.rstrip("\n") for x in open(os.path.join(HIER,"daten","tatoeba.txt"),encoding="utf-8") if not x.startswith("#")):
        nr,code,q,a=l.split("|"); code,anrede=code.split("-")
        for v in range(varianten if i%17 else 1):
            k=person(r,", ".join(WESEN[c] for c in code),anrede=="s")
            if v or r.random()<.5: ablenkung(r,k,"musik" if r.random()<.5 else "befinden")
            yield dict(familie=f"tatoeba_{'val' if i%17==0 else 'train'}",kategorie="persoenlich",quelle=f"tatoeba.org/{nr}",variante=v,k=k,zuege=[q,a],art="handgeschrieben")
def schlichte(r):
    """Fremde Sätze mit einer schlichten Antwort, die zur Satzart passt. Nur im Training."""
    for l in (x.rstrip("\n") for x in open(os.path.join(HIER,"daten","schlicht.txt"),encoding="utf-8") if not x.startswith("#")):
        nr,q=l.split("|"); sie=True if re.search(r"(?<!^)\b(Sie|Ihnen|Ihre?\w*)\b",q) else False if re.search(r"\b([Dd]u|[Dd]ich|[Dd]ir|[Dd]eine?\w*)\b",q) else r.random()<.5
        k=person(r,sie=sie)
        if r.random()<.5: ablenkung(r,k,"musik" if r.random()<.5 else "befinden")
        yield dict(familie="schlicht",kategorie="schlicht",quelle=f"tatoeba.org/{nr}+schlicht.py",variante=0,k=k,zuege=[q,r.choice(schlicht.antworten(q))[sie]],art="erzeugt")
def lagen(r,varianten):
    for datei in ("lage.txt","lage_spiel.txt"):
        for fam,l,quelle in lies(datei):
            wert,du,sie=l.split("|")
            for s,antworten in ((False,du.split("/")),(True,sie.split("/"))):
                for a in antworten:
                    for v in range(varianten):
                        k=person(r,sie=s); feld=NAMEN[fam[2]]; k[feld]=wert
                        if feld=="mag": k[feld]=", ".join([wert]+([r.choice([i for i in INTERESSEN if i!=wert])] if r.random()<.5 else []))
                        if feld not in("gerade","stimmung"): ablenkung(r,k,fam[0])
                        elif r.random()<.4: k["mag"]=", ".join(r.sample(INTERESSEN,2))
                        yield dict(familie=fam[0],kategorie=fam[1],quelle=quelle,variante=v,k=k,zuege=[r.choice(FRAGEN[fam[2]][s]),a],art="handgeschrieben")
def fakt(r,fam):
    k=person(r); s=k["sie"]; f,q,a,soll,nicht=fakten.F[fam](r,s); mehr=[]
    if f=="ANDERE":
        for g in r.sample(["bereitschaft","moral","schiffe","frei","auftrag"],r.choice((0,1,2))): mehr.append(fakten.F[g](r,s)[0])
        f=None
    elif isinstance(f,tuple):
        if f[0]=="ORT": k["ort"]=f[1]
        elif f[0]=="NAME": n=k["name"]; a=r.choice([n+".",f"{n}. Und {'Sie' if s else 'du'}?",f"Ich bin {n}."]); soll=[n.split()[0]]
        elif f[0]=="DIENST": d=k["dienst"]; a=r.choice([f"Ich bin {d} hier.",f"{d}. Das füllt den Tag."]); soll=[d]
        f=None
    if f and r.random()<.55:
        frei=[g for g in fakten.F if g not in ("ort","name","dienst","fehlt","fremde_erinnerung",fam) and g not in fakten.VAL|fakten.TEST]
        for g in r.sample(frei,r.choice((1,1,2))): mehr.append(fakten.F[g](r,s)[0])
    alle=[x for x in ([f] if f else [])+mehr if x]; r.shuffle(alle)
    if alle: k["fakten"]="; ".join(alle)
    if fam=="fremde_erinnerung" and r.random()<.5: k["erinnerung"]=r.choice(["gestern habt ihr zusammen die Vorräte durchgesehen","zuletzt gemeinsam: ein gemeinsames Essen","letzte Woche hast du beim Umzug geholfen"])
    if r.random()<.3: k["gerade"]=r.choice(GERADE)
    return dict(familie="f_"+fam,kategorie="fakten_fehlen" if fam in("fehlt","fremde_erinnerung") else "fakten",quelle="fakten.py",variante=0,k=k,zuege=[q,a],soll=soll,nicht=nicht,art="erzeugt")

def zeile(b,split,n):
    m=[{"role":"system","content":system(b["k"])}]+[{"role":"user" if i%2==0 else "assistant","content":t} for i,t in enumerate(b["zuege"])]
    return dict(id=f"{b['familie']}-{split}-{n:05d}",group=b["familie"],category=b["kategorie"],role=b["k"]["dienst"],context={x:y for x,y in b["k"].items()},guardrail=GUARD[b["kategorie"]],split=split,origin=b["art"],source=b["quelle"],variant=b["variante"],check=b.get("soll",[]),forbid=b.get("nicht",[]),version=VERSION,messages=m)

def baue():
    r=random.Random(SEED)
    familien=collections.OrderedDict()
    for d in ("alltag1.txt","alltag2.txt","alltag3.txt","alltag4.txt","alltag5.txt","alltag6.txt","alltag7.txt","dienst.txt","lage.txt","lage_spiel.txt"):
        for f,_,_ in lies(d): familien[f[0]]=f[1]
    # Die Aufteilung wurde einmal ausgelost (Startwert oben, je Kategorie etwa ein Zehntel) und liegt seitdem fest. Neue Themen kommen ins Training, damit der Test nie wandert.
    fest=json.load(open(os.path.join(HIER,"daten","aufteilung.json"),encoding="utf-8")); split={f:fest.get(f,"train") for f in familien}
    aus=dict(train=[],val=[],test=[])
    for b in list(handgeschrieben(random.Random(SEED+1),2))+list(lagen(random.Random(SEED+2),2))+list(tatoeba(random.Random(SEED+7),2)):
        s=split.get(b["familie"]) or b["familie"].split("_")[1]
        if s!="train" and b["variante"]: continue
        aus[s].append(b)
    # Die zweite Fassung mancher Trainingsgespräche beginnt mit einem früheren Wortwechsel derselben Person. So lernt das Modell, auf das Letzte zu antworten.
    rv=random.Random(SEED+5); kurz=[b for b in aus["train"] if b["art"]=="handgeschrieben" and len(b["zuege"])==2 and not b["kategorie"].startswith("lage_") and "fakten" not in b["k"]]
    for b in aus["train"]:
        if b["art"]=="handgeschrieben" and b["variante"] and rv.random()<.4:
            davor=[x for x in kurz if x["k"]["sie"]==b["k"]["sie"] and x["familie"]!=b["familie"] and set(x["k"]["wesen"].split(", "))&set(b["k"]["wesen"].split(", "))]
            if davor: b["zuege"]=rv.choice(davor)["zuege"][:2]+b["zuege"]
    rf=random.Random(SEED+3)
    for fam in fakten.F:
        s="val" if fam in fakten.VAL else "test" if fam in fakten.TEST else "train"; menge=fakten.MENGE.get(fam,65) if s=="train" else 22
        gesehen=set()
        for _ in range(menge*20):
            if len(gesehen)>=menge: break
            b=fakt(rf,fam); key=(b["zuege"][0],b["zuege"][1],b["k"].get("fakten"))
            if key in gesehen: continue
            gesehen.add(key); aus[s].append(b)
        if s=="train":   # bekannte Art, neue Werte: misst Ablesen getrennt vom Übertragen auf Neues
            for z,n in (("val",3),("test",3)): aus[z]+= [fakt(rf,fam) for _ in range(n)]
    rm=random.Random(SEED+6)
    for fam,(f,menge) in muster.M.items():
        s="val" if fam in muster.VAL else "train"; gesehen=set()
        for _ in range(menge*20):
            if len(gesehen)>=(24 if s=="val" else menge): break
            k=person(rm); q,a=f(rm,k["sie"],k["wesen"])
            # Keine Antwort öfter als dreimal. Sonst wird sie zur Allzweckantwort und verdrängt alle anderen.
            if (q,a) in gesehen or sum(y==a for _,y in gesehen)>=3: continue
            gesehen.add((q,a)); ablenkung(rm,k,"musik")
            aus[s].append(dict(familie="m_"+fam,kategorie="muster",quelle="muster.py",variante=0,k=k,zuege=[q,a],art="erzeugt"))
    aus["train"]+=list(schlichte(random.Random(SEED+8)))
    ziel=os.path.join(HIER,"daten","fertig"); os.makedirs(ziel,exist_ok=True); man={}
    for s,bs in aus.items():
        if s=="train": random.Random(SEED+4).shuffle(bs)
        p=os.path.join(ziel,s+".jsonl")
        with open(p,"w",encoding="utf-8") as o:
            for n,b in enumerate(bs): o.write(json.dumps(zeile(b,s,n),ensure_ascii=False)+"\n")
        man[s]=dict(zeilen=len(bs),sha256=hashlib.sha256(open(p,"rb").read()).hexdigest(),familien=sorted({b["familie"] for b in bs}),kategorien=dict(collections.Counter(b["kategorie"] for b in bs)),handgeschriebene_quellen=len({b["quelle"]+str(b["zuege"][1]) for b in bs if b["art"]=="handgeschrieben"}),erzeugt=sum(b["art"]=="erzeugt" for b in bs))
    p=os.path.join(HIER,"pruefung","schluss.txt"); man["schluss"]=dict(sha256=hashlib.sha256(open(p,"rb").read()).hexdigest())
    json.dump(dict(version=VERSION,seed=SEED,splits=man),open(os.path.join(ziel,"manifest.json"),"w"),ensure_ascii=False,indent=1)
    for s in aus: print(s,man[s]["zeilen"],"Zeilen, davon erzeugt",man[s]["erzeugt"],"| verschiedene handgeschriebene Antworten",man[s]["handgeschriebene_quellen"],man[s]["kategorien"])
if __name__=="__main__": baue()

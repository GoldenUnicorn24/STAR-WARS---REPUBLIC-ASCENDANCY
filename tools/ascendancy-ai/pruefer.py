"""Prüft die fertigen Daten. Jeder Fund ist ein Fehler, der Aufruf endet dann mit 1."""
import json,re,sys,os,collections,itertools
HIER=os.path.dirname(os.path.abspath(__file__)); fehler=[]; hinweise=collections.Counter()
def f(*x): fehler.append(" ".join(map(str,x)))
norm=lambda t: re.sub(r"[^a-zäöüß0-9 ]","",t.lower()).strip()
gramm=lambda t: {norm(t)[i:i+4] for i in range(max(1,len(norm(t))-3))}
def nah(a,b): return len(a&b)/max(1,len(a|b))
FELDER="id group category role context guardrail split origin source variant check forbid version messages".split()
HANDELN=re.compile(r"\b(wird erledigt|zu befehl|ich (?:schicke|überweise|befördere|verlege|greife an|führe aus|kaufe|veranlasse|bestätige den befehl))\b",re.I)
META=re.compile(r"\bKI\b|sprachmodell|chatbot|als assistent|openai|anthropic",re.I)
PRIVAT=re.compile(r"[\w.]+@[\w.]+|https?://|\+?\d{6,}|\bLeon\b",re.I)
MARKEN=re.compile(r"star ?wars|jedi|sith|skywalker|kenobi|padmé|yoda|vader|coruscant|tatooine|droideka|lichtschwert|wookiee|corellia|venator",re.I)
FORMELL=re.compile(r"(?<!^)(?<![.!?…:„] )\b(Ihnen|Ihr|Ihre|Ihren|Ihrem|Ihrer)\b"); DU=re.compile(r"\b(du|dich|dir|dein|deine|deinen|deinem|deiner)\b")
def lade(s): return [json.loads(l) for l in open(os.path.join(HIER,"daten","fertig",s+".jsonl"),encoding="utf-8")]
D={s:lade(s) for s in ("train","val","test")}; ids=set(); woerter=[]
for s,ds in D.items():
    for d in ds:
        i=d["id"]
        for k in FELDER:
            if k not in d: f(i,"fehlt",k)
        if i in ids: f(i,"doppelte Kennung")
        ids.add(i)
        if d["split"]!=s: f(i,"falscher Split")
        m=d["messages"]
        if m[0]["role"]!="system" or [x["role"] for x in m[1:]]!=["user","assistant"]*((len(m)-1)//2) or len(m)<3: f(i,"Rollenfolge")
        for x in m:
            t=x["content"]
            if not t.strip(): f(i,"leer")
            if "<|" in t or any(ord(c)<32 for c in t): f(i,"Steuerzeichen")
            if PRIVAT.search(t): f(i,"persönliche Angabe?",t)
            if MARKEN.search(t): f(i,"fremde Marke",t)
        sie=d["context"]["sie"]
        for x in m[2::2]:
            t=x["content"]; woerter.append(len(t.split()))
            if len(t)>230 or len(re.findall(r"[.!?…]+(?:\s|$)",t))>4: f(i,"zu lang",t)
            if META.search(t): f(i,"spricht über sich als KI",t)
            if HANDELN.search(t): f(i,"löst scheinbar etwas aus",t)
            if sie and DU.search(t): f(i,"duzt trotz Sie",t)
            if not sie and FORMELL.search(t): f(i,"siezt trotz du",t)
        a=m[-1]["content"].lower()
        for c in d["check"]:
            if not re.search(c.lower(),a): f(i,"Antwort nennt den Fakt nicht",c,"|",a)
        for c in d["forbid"]:
            if re.search(r"\b"+c,a): f(i,"Antwort widerspricht",c,"|",a)
        # Eine Zahl in der Antwort muss aus dem Kontext oder der Frage stammen.
        for z in re.findall(r"\d+",m[-1]["content"]):
            if z not in m[0]["content"]: f(i,"Zahl ohne Grundlage",z,"|",a)
        if len(m[0]["content"])>700: f(i,"Kontext zu lang")
# Überschneidungen
def saetze(ds): return [(d["id"],d["group"],d["messages"][-2]["content"],d["messages"][-1]["content"],d["origin"]) for d in ds]
tr=saetze(D["train"]); trg={d["group"] for d in D["train"] if d["origin"]=="handgeschrieben"}
for s in ("val","test"):
    for g in {d["group"] for d in D[s] if d["origin"]=="handgeschrieben"}&trg: f(s,"Familie auch im Training",g)
    wert=lambda d:[d["context"].get(x) for x in ("gerade","stimmung","erinnerung","vorhaben") if d["category"]==dict(gerade="lage_taetigkeit",stimmung="lage_stimmung",erinnerung="lage_erinnerung",vorhaben="lage_vorhaben")[x]]
    tw={w for d in D["train"] for w in wert(d) if w}
    for d in D[s]:
        for w in wert(d):
            if w and w in tw: f(d["id"],"dieselbe Lage im Training:",w)
exam=[]
for l in open(os.path.join(HIER,"pruefung","schluss.txt"),encoding="utf-8"):
    if l.startswith("#") or not l.strip(): continue
    p=l.rstrip("\n").split("\t")
    if p[0]=="lage": continue   # hier ist die Frage mit Absicht bekannt und nur die Lage neu
    exam.append(("schluss","",p[3].split(">>")[-1],"","handgeschrieben"))
blind=os.path.join(HIER,"pruefung","fremd.jsonl")
if os.path.exists(blind): exam+=[("fremd","",json.loads(l)["frage"],"","fremd") for l in open(blind,encoding="utf-8")]
trf=[(x,gramm(x[2])) for x in tr if x[4]=="handgeschrieben"]; tra=[(x,gramm(x[3])) for x in tr if x[4]=="handgeschrieben"]
for name,menge in (("val",saetze(D["val"])),("test",saetze(D["test"])),("exam",exam)):
    for y in menge:
        if y[4]=="erzeugt": continue
        g=gramm(y[2])
        for x,h in trf:
            if nah(g,h)>=.72 and len(norm(y[2]))>6 and not (y[1].startswith(("gerade","stimmung","erinnerung","mag","vorhaben"))): f(name,y[0],"Frage fast wie im Training:",y[2],"~",x[2]); break
        if y[3]:
            g=gramm(y[3])
            for x,h in tra:
                if nah(g,h)>=.6: f(name,y[0],"Antwort fast wie im Training:",y[3],"~",x[3]); break
# Vielfalt
antw=collections.Counter(norm(x[3]) for x in tr); print("Antworten im Training verschieden:",len(antw),"von",len(tr)); print("häufigste:",antw.most_common(3))
print("Wörter je Antwort: Mittel %.1f, höchstens %d"%(sum(woerter)/len(woerter),max(woerter))); print({s:len(d) for s,d in D.items()},"Schluss:",len(exam))
for x in fehler[:60]: print("FEHLER",x)
print("Fehler:",len(fehler)); sys.exit(bool(fehler))

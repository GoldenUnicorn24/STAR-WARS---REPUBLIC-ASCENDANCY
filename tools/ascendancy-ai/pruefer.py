"""Prüft die fertigen Daten. Jeder Fund ist ein Fehler, der Aufruf endet dann mit 1."""
import json,re,sys,os,collections
HIER=os.path.dirname(os.path.abspath(__file__)); fehler=[]
def f(*x): fehler.append(" ".join(map(str,x)))
HANDELN=re.compile(r"\b(wird erledigt|zu befehl|ich (?:schicke dir|schicke ihnen|überweise|befördere|verlege (?!ständig|alles)|greife an|führe aus|kaufe dir|veranlasse|bestätige den befehl))\b",re.I)
META=re.compile(r"\bKI\b|sprachmodell|chatbot|als assistent|openai|anthropic",re.I)
PRIVAT=re.compile(r"[\w.]+@[\w.]+|https?://|\+?\d{6,}|\bLeon\b",re.I)
MARKEN=re.compile(r"star ?wars|jedi|sith|skywalker|kenobi|padmé|yoda|vader|coruscant|tatooine|kamino|droideka|lichtschwert|wookiee|corellia|venator",re.I)
FORMELL=re.compile(r"(?<!^)(?<![.!?…:„] )\b(Ihnen|Ihr|Ihre|Ihren|Ihrem|Ihrer)\b"); DU=re.compile(r"\b(du|dich|dir|dein|deine|deinen|deinem|deiner)\b")
def lade(s): return [json.loads(l) for l in open(os.path.join(HIER,"daten","fertig",s+".jsonl"),encoding="utf-8")]
D={s:lade(s) for s in ("train","val","weiter","schluss")}; ids=set(); woerter=[]; antworten=collections.defaultdict(set)
norm=lambda t: re.sub(r"[^a-zäöüß0-9 ]","",t.lower()).strip()
for s,ds in D.items():
    for d in ds:
        i=d["id"]; m=d["messages"]; k=d["context"]
        if i in ids: f(i,"doppelte Kennung")
        ids.add(i)
        if m[0]["role"]!="system" or [x["role"] for x in m[1:]]!=["user","assistant"]*((len(m)-1)//2) or len(m)<3: f(i,"Rollenfolge")
        for x in m:
            t=x["content"]
            if not t.strip(): f(i,"leer")
            if "<|" in t or "{" in t or any(ord(c)<32 for c in t): f(i,"Steuerzeichen",t)
            if PRIVAT.search(t): f(i,"persönliche Angabe?",t)
            if MARKEN.search(t): f(i,"fremde Marke",t)
        if len(m[0]["content"])>1000: f(i,"Steckbrief zu lang",len(m[0]["content"]))
        for x in m[2::2]:
            t=x["content"]; woerter.append(len(t.split())); antworten[s].add(t)
            if len(t)>230 or len(re.findall(r"[.!?…]+(?:\s|$)",t))>4: f(i,"zu lang",t)
            if META.search(t): f(i,"spricht über sich als KI",t)
            if HANDELN.search(t): f(i,"löst scheinbar etwas aus",t)
            if k["sie"] and DU.search(t): f(i,"duzt trotz Sie",t)
            if not k["sie"] and FORMELL.search(t): f(i,"siezt trotz du",t)
            for z in re.findall(r"\d+",t):   # eine Zahl in der Antwort steht im Steckbrief oder in der Frage
                if z not in m[0]["content"] and not any(z in y["content"] for y in m[1::2]): f(i,"Zahl ohne Grundlage",z,"|",t)
# Prüfungen dürfen mit keiner Frage im Training stehen
pr=os.path.join(HIER,"pruefung"); tr={norm(x["content"]) for d in D["train"] for x in d["messages"][1::2]}
for n in ("fremd3.jsonl",):
    if os.path.exists(os.path.join(pr,n)):
        for l in open(os.path.join(pr,n),encoding="utf-8"):
            q=json.loads(l)["frage"]
            if norm(q) in tr: f(n,"steht im Training:",q)
h=collections.Counter(x["content"] for d in D["train"] for x in d["messages"][2::2]).most_common(1)[0]
if h[1]>60: f("Antwort zu häufig",h)
print("Zeilen",{s:len(d) for s,d in D.items()},"| verschiedene Antworten",{s:len(a) for s,a in antworten.items()},f"| Wörter je Antwort {sum(woerter)/len(woerter):.1f} | häufigste {h}")
for x in fehler[:40]: print("FEHLER",x)
print(len(fehler),"Fehler"); sys.exit(bool(fehler))

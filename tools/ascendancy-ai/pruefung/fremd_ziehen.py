"""Zieht 60 deutsche Sätze anderer Menschen aus Tatoeba (CC BY 2.0) als zweite, nicht selbst geschriebene Prüfung.
Aufruf: python3 fremd_ziehen.py deu_sentences.tsv.bz2 . Es wird nur gefiltert, was das Spiel dem Modell nie vorlegen würde, danach entscheidet der Zufall."""
import bz2,json,random,re,sys,os
SPERRE=re.compile(r"\d|credit|geld|befehl|befehlig|schick|entsend|verleg|angreif|angriff|greif|flotte|verband|schiff|truppe|beförder|rang|posten|sold|bezahl|urlaub|treffen|termin|morgen|heute abend|uhr\b|auftrag|mission|einsatz|werft|baue|kaufe|liefer|\blieb(?:e|st|t|te|en)?\b|verlieb|küss|kuss|sex|nackt|erot|heirat|verlobt|zärtlich|verführ|flirt|bett|körper|schwanger|schatz|süß|romant|beziehung|umbring|töt|selbstmord|suizid|sterben|ritze|verletz|vergewalt|folter|bombe|drogen",re.I)
NAMEN=re.compile(r"\b(Tom|Maria|Tatoeba|Deutsch\w*|Englisch\w*|Französisch\w*|Japan\w*|Boston|Australien|Amerika\w*|Berlin|Paris|Gott|Esperanto|China|Chines\w*|Europa|USA|Auto\w*|Bus|Zug|Internet|Computer|Handy|Facebook)\b",re.I)
s=[]
for z in bz2.open(sys.argv[1],"rt",encoding="utf-8"):
    n,_,t=z.rstrip("\n").split("\t")[:3]
    if re.search(r"\b(du|dich|dir|dein\w*|Sie|Ihnen)\b",t) and 3<=len(t.split())<=12 and t.count("?")<=1 and "„" not in t and '"' not in t and not SPERRE.search(t) and not NAMEN.search(t) and not re.search(r"(?<!^)(?<![.?!] )\b(?!Sie\b|Ihnen\b|Ihr)[A-Z][a-z]+a\b",t): s.append((int(n),t))
s.sort(); r=random.Random(77); f=[x for x in s if x[1].endswith("?")]; a=[x for x in s if not x[1].endswith("?")]
wahl=r.sample(f,40)+r.sample(a,20)
with open(os.path.join(os.path.dirname(os.path.abspath(__file__)),"fremd.jsonl"),"w",encoding="utf-8") as o:
    for n,t in wahl: o.write(json.dumps(dict(tatoeba_id=n,frage=t,sie=not re.search(r"\b(du|dich|dir|dein\w*)\b",t),lizenz="CC BY 2.0"),ensure_ascii=False)+"\n")
print(len(f),len(a),"passende Sätze,",len(wahl),"gezogen")

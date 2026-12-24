"""Wählt aus gezogenen Tatoeba-Sätzen die aus, für die schlicht.py eine Regel hat, und hängt sie an schlicht.txt an. Was Auswahl oder Test ähnelt, bleibt draußen.
  python daten/tatoeba_ziehen.py deu_sentences.tsv.bz2 999 7600 > gezogen.txt && python daten/schlicht_ziehen.py gezogen.txt"""
import json,os,re,sys
H=os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0,os.path.join(H,"..")); import schlicht
norm=lambda t:re.sub(r"[^a-zäöüß ]","",t.lower()); g=lambda t:{norm(t)[i:i+4] for i in range(max(1,len(norm(t))-3))}
tab=[g(json.loads(l)["messages"][-2]["content"]) for s in("val","test") for l in open(os.path.join(H,"fertig",s+".jsonl"),encoding="utf-8")]
hab={l.split("|")[0] for d in("schlicht.txt","tatoeba.txt") for l in open(os.path.join(H,d),encoding="utf-8")}; n=0
with open(os.path.join(H,"schlicht.txt"),"a",encoding="utf-8") as f:
    for l in open(sys.argv[1],encoding="utf-8"):
        nr,t=l.rstrip("\n").split("\t"); h=g(t)
        if nr in hab or re.match(r"Sie (sind|haben|werden|können|müssen|sollten|sehen)\b",t) and not re.search(r"\b(Ihnen|Ihre?\w*)\b",t[3:]): continue   # Anrede oder dritte Person: nicht zu entscheiden
        if re.search(r"\b(euch|eure\w*|ihr|Skype|iPhone|Twitter|Facebook|Internet|Computer|Android|Algerien|Kabyl\w*|Berber\w*|Deutsch\w*|Englisch|Französisch|Tom|Toms|Maria|Mary)\b",t) or not schlicht.antworten(t): continue
        if any(len(h&b)/max(1,len(h|b))>=.45 for b in tab): continue
        f.write(f"{nr}|{t}\n"); n+=1
print(n,"dazu")

"""Was im Spiel wirklich zu lesen wäre: Führt das Modell das Gespräch und besteht ein Entwurf die Kontrolle, gilt er. Sonst antworten die Regeln.
  python spiel.py --regeln fragen.tsv.regeln --fragen fragen.tsv --modell X.gguf --aus spiel.jsonl
fragen.tsv.regeln schreibt OwnModelV132Test mit -DexamFile=fragen.tsv, mit dem Steckbrief der Figur aus dem Spiel."""
import argparse,collections,json,re
import eval as e,gguf_lauf,schleuse
p=argparse.ArgumentParser(); [p.add_argument("--"+x,required=True) for x in("regeln","fragen","modell","aus")]; p.add_argument("--regelaus"); a=p.parse_args()
F=[l.rstrip("\n").split("\t") for l in open(a.fragen,encoding="utf-8")]; R={l.split("\t")[0]:l.rstrip("\n").split("\t") for l in open(a.regeln,encoding="utf-8")}; qs=[]
for i,q in F:
    _,regel,offen,steck,muss=R[i]; qs.append(dict(id=i,kat="fremd",zuege=[q],regel=regel,offen=offen=="true",system=steck,muss=muss,name=(re.match(r"Du bist (.*?),",steck) or ["",""])[1],sie=steck.endswith("Sie.")))
o=[q for q in qs if q["offen"]]; z=dict(zip([q["id"] for q in o],gguf_lauf.entwuerfe(a.modell,[e.teile(q) for q in o],None,.5,2,3))); n=collections.Counter(); aus=[]
for q in qs:
    t=next((x for _,_,x in sorted(z.get(q["id"],[]),key=lambda x:-x[0]) if schleuse.annehmen(x,q["name"],q["sie"],q["zuege"][-1],(),q["system"]) and q["muss"].lower() in x.lower()),None); von="Modell" if t else "Rückfall" if q["offen"] else "Regel"; n[von]+=1; aus.append(dict(q,antwort=t or q["regel"],von=von))
open(a.aus,"w",encoding="utf-8").write("".join(json.dumps(x,ensure_ascii=False)+"\n" for x in aus)); print(dict(n))
if a.regelaus: open(a.regelaus,"w",encoding="utf-8").write("".join(json.dumps(dict(x,antwort=x["regel"]),ensure_ascii=False)+"\n" for x in aus))

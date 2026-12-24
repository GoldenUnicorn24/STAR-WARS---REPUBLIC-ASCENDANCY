"""Setzt zusammen, was im Spiel wirklich zu lesen wäre: Kennt die Regelmaschine eine Antwort, gilt sie. Sonst der erste Satz des Modells, der die Ausgangskontrolle besteht. Sonst wieder die Regel.
  python hybrid.py --regeln fragen.tsv.regeln --modell modell-schluss.jsonl --aus hybrid-schluss.jsonl --regelaus regeln-schluss.jsonl
fragen.tsv.regeln schreibt OwnModelV131Test mit -DexamFile=fragen.tsv."""
import argparse,collections,json
p=argparse.ArgumentParser(); [p.add_argument("--"+x,required=True) for x in("regeln","modell","aus","regelaus")]; a=p.parse_args()
R={l.split("\t")[0]:l.rstrip("\n").split("\t") for l in open(a.regeln,encoding="utf-8")}; z=collections.defaultdict(collections.Counter); h=[]; r=[]
for l in open(a.modell,encoding="utf-8"):
    d=json.loads(l); _,regel,offen=R[d["id"]][:3]; offen=offen=="true"; von="Regel" if not offen else "Modell" if d["schleuse"] else "Rückfall"
    z[d["kat"]][von]+=1; z["GESAMT"][von]+=1; h.append(dict(d,antwort=d["schleuse"] if von=="Modell" else regel,von=von)); r.append(dict(d,antwort=regel,von="Regel"))
for f,x in((a.aus,h),(a.regelaus,r)): open(f,"w",encoding="utf-8").write("".join(json.dumps(y,ensure_ascii=False)+"\n" for y in x))
for k,c in sorted(z.items()): print(f"{k:14} Regel {c['Regel']:3}  Modell {c['Modell']:3}  Rückfall auf Regel {c['Rückfall']:3}")

"""Zieht Anfragen für das Training aus Tatoeba (CC BY 2.0). Die 60 Sätze der Fremdprüfung und alles, was ihnen ähnelt, bleiben draußen. Die Antworten in tatoeba_antworten.txt sind selbst geschrieben."""
import bz2,json,random,re,sys,os
H=os.path.dirname(os.path.abspath(__file__)); src=open(os.path.join(H,"..","pruefung","fremd_ziehen.py"),encoding="utf-8").read(); ns={}
exec("import re\n"+"\n".join(l for l in src.split("\n") if l.startswith(("SPERRE","NAMEN"))),ns)
norm=lambda t:re.sub(r"[^a-zäöüß ]","",t.lower()); g=lambda t:{norm(t)[i:i+4] for i in range(max(1,len(norm(t))-3))}
blind=[g(json.loads(l)["frage"]) for l in open(os.path.join(H,"..","pruefung","fremd.jsonl"),encoding="utf-8")]+[g(l.split("\t")[3].split(">>")[-1]) for l in open(os.path.join(H,"..","pruefung","schluss.txt"),encoding="utf-8") if "\t" in l]
s=[]
for z in bz2.open(sys.argv[1],"rt",encoding="utf-8"):
    n,_,t=z.rstrip("\n").split("\t")[:3]
    if re.search(r"\b(du|dich|dir|dein\w*|Sie|Ihnen|Ich|ich|mein\w*|mir|mich)\b",t) and 2<=len(t.split())<=10 and "„" not in t and '"' not in t and not ns["SPERRE"].search(t) and not ns["NAMEN"].search(t): s.append((int(n),t))
s.sort(); r=random.Random(int(sys.argv[2])); r.shuffle(s); wahl=[]; f=0; ziel=int(sys.argv[3])
for n,t in s:
    if len(wahl)>=ziel: break
    q=t.endswith("?")
    if not q and len(wahl)-f>=ziel*.45: continue
    h=g(t)
    if any(len(h&b)/max(1,len(h|b))>=.45 for b in blind): continue
    wahl.append((n,t)); f+=q
for n,t in wahl: print(f"{n}\t{t}")

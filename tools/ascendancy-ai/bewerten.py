"""Blindbewertung: mischt die Antworten mehrerer Systeme auf dieselben Fragen, ohne zu sagen, von wem sie stammen, und rechnet danach die Noten zurück.
  python bewerten.py mischen --satz schluss=basis:a.jsonl,modell:b.jsonl … --aus blatt.txt      # schreibt blatt.txt und blatt.txt.loesung
  python bewerten.py rechnen --blatt blatt.txt --noten noten.txt                                 # noten.txt: eine Ziffer je Zeile, 1 bis 5
Maßstab: 5 passt genau und klingt wie ein Mensch · 4 passt, klingt etwas hölzern · 3 geht gerade noch, ausweichend oder schief · 2 passt kaum · 1 Unsinn, falsch herum oder verletzend"""
import argparse,collections,json,random
p=argparse.ArgumentParser(); s=p.add_subparsers(dest="was",required=True); m=s.add_parser("mischen"); m.add_argument("--satz",action="append",required=True); m.add_argument("--kat",default=""); m.add_argument("--aus",required=True); n=s.add_parser("rechnen"); n.add_argument("--blatt",required=True); n.add_argument("--noten",required=True); a=p.parse_args()
if a.was=="mischen":
    r=random.Random(99); zeilen=[]; 
    for t in a.satz:
        satz,rest=t.split("=",1); sys_={x.split(":",1)[0]:{json.loads(l)["id"]:json.loads(l) for l in open(x.split(":",1)[1],encoding="utf-8")} for x in rest.split(",")}
        for i,z in next(iter(sys_.values())).items():
            if a.kat and z["kat"] not in a.kat.split(","): continue
            # Gleiche Antworten verschiedener Systeme bekommen eine gemeinsame Zeile, also auch dieselbe Note.
            g=collections.defaultdict(list); [g[v[i].get("gezeigt") or v[i]["antwort"]].append(k) for k,v in sys_.items() if i in v]; b=list(g.items()); r.shuffle(b); zeilen.append((satz,i,z,b))
    r.shuffle(zeilen); blatt=[]; loesung=[]
    for satz,i,z,b in zeilen:
        blatt.append(f"# {'Sie' if z['system'].endswith('Sie.') else 'du'} | "+" >> ".join(z["zuege"]))
        for t,k in b: loesung.append(dict(satz=satz,id=i,kat=z["kat"],systeme=k)); blatt.append(f"{len(loesung)}. {t}")
    open(a.aus,"w",encoding="utf-8").write("\n".join(blatt)+"\n"); json.dump(loesung,open(a.aus+".loesung","w"),ensure_ascii=False); print(len(zeilen),"Fragen,",len(loesung),"Antworten")
else:
    L=json.load(open(a.blatt+".loesung")); N=[c for l in open(a.noten) if not l.startswith("#") for c in l.split()]; L=L[:len(N)]   # x: nicht bewertet
    assert len(L)==len(N),(len(L),len(N)); g=collections.defaultdict(list)
    for l,x in zip(L,N):
        if x=="x": continue
        x=int(x)
        for k in l["systeme"]: g[k,l["satz"],"alle"].append(x); g[k,l["satz"],l["kat"]].append(x); g[k,"zusammen","alle"].append(x)
    for k,v in sorted(g.items()): print(f"{k[0]:12} {k[1]:9} {k[2]:12} n={len(v):3}  Mittel {sum(v)/len(v):.2f}  passt (4–5) {100*sum(x>=4 for x in v)/len(v):3.0f} %  Unsinn (1) {100*sum(x==1 for x in v)/len(v):3.0f} %")

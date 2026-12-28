"""Lässt ein Modell Fragen beantworten und zählt, was sich zählen lässt. Freie Güte wird getrennt und verdeckt bewertet (bewerten.py).
  python eval.py --modell <ordner oder datei.gguf> --satz val|selbst|verlauf|fremd3 --aus antworten.jsonl
Entwickelt wurde mit val, schluss und fremd2. selbst, verlauf und fremd3 sind die Schlussprüfung von 0.2 (pruefung/eingefroren.txt)."""
import argparse,collections,json,os,re,sys,time,random,warnings; warnings.filterwarnings("ignore")
import datensatz,schleuse
HIER=os.path.dirname(os.path.abspath(__file__)); ZU="<|endoftext|>"
def frage(id,kat,k,zuege,soll="",nicht="",muster=""): return dict(id=id,kat=kat,system=datensatz.system(k),zuege=zuege,soll=soll,nicht=nicht,name=k["name"],sie=k["sie"],muster=muster)
def zeilen(n): return [l.rstrip("\n") for l in open(os.path.join(HIER,"pruefung",n),encoding="utf-8") if l.strip() and l[0]!="#"]
def fragen(satz):
    out=[]; r=random.Random({"schluss":5,"fremd":6}.get(satz,8))
    if satz in("val","train"):
        for l in open(os.path.join(HIER,"daten","fertig",satz+".jsonl"),encoding="utf-8"):
            d=json.loads(l); m=[x["content"] for x in d["messages"]]; out.append(frage(d["id"],d["category"],d["context"],m[1:-1],muster=m[-1]))
    elif satz=="schluss":
        N=dict(D="dienst",G="gerade",S="stimmung",E="erinnerung",M="mag",P="vorhaben")
        for n,l in enumerate(zeilen("schluss.txt")):
            kat,wa,kontext,q=l.split("\t")[:4]; w,an=wa.rsplit("-",1); f=dict([kontext.split("=",1)]) if kontext else {}
            if any(x not in N for x in f): continue   # Fakten im Steckbrief gibt es seit 0.2 nicht mehr
            out.append(frage(f"schluss-{n:03d}",kat,datensatz.person(r,w,an=="s",**{N[a]:b for a,b in f.items()}),q.split(">>")))
    elif satz in("selbst","uebung"):
        for n,l in enumerate(zeilen(satz+".txt")):
            an,fest,q,rest=l.split("|",3); a,_,b=rest.partition(";"); out.append(frage(f"{satz}-{n:03d}","selbst",datensatz.person(r,sie=an=="Sie",**dict(x.split("=",1) for x in fest.split(";"))),q.split(">>"),a.strip("|"),b.strip("|")))
    elif satz=="verlauf":
        for n,l in enumerate(zeilen("verlauf.txt")):
            w,an,fest,q=l.split("|",3); out.append(frage(f"verlauf-{n:03d}","verlauf",datensatz.person(r,", ".join(datensatz.WESEN[c] for c in w.split(",")),an=="Sie",**dict(x.split("=",1) for x in fest.split(";") if x)),q.split(">>")))
    else:
        for n,l in enumerate(zeilen(satz+".jsonl")): d=json.loads(l); out.append(frage(f"{satz}-{n:03d}","fremd",datensatz.person(r,sie=d["sie"]),[d["frage"]]))
    return out
def teile(q):
    t=[]
    for i,(w,s) in enumerate([("system",q["system"])]+[("user" if j%2==0 else "assistant",z) for j,z in enumerate(q["zuege"])]): t+=[(ZU if i else "")+f"<|{w}|>\n",s.replace("<|"," ")]
    return t+[ZU+"<|assistant|>\n"]
def hf(pfad,qs,temp):
    import torch,transformers; from transformers import AutoModelForCausalLM,AutoTokenizer; transformers.logging.set_verbosity_error(); torch.set_num_threads(2)
    tok=AutoTokenizer.from_pretrained(pfad); m=AutoModelForCausalLM.from_pretrained(pfad,dtype=torch.bfloat16).eval(); aus=[]
    for q in qs:
        e=tok("".join(teile(q)),return_tensors="pt",add_special_tokens=False); torch.manual_seed(7)
        with torch.no_grad(): o=m.generate(**e,max_new_tokens=60,do_sample=temp>0,temperature=temp or None,top_p=.9 if temp else None,top_k=40 if temp else None,repetition_penalty=1.05,eos_token_id=0,pad_token_id=1)
        aus.append(tok.decode(o[0,e.input_ids.shape[1]:],skip_special_tokens=False).split("<|")[0].strip())
    return aus
def erfuellt(q,a):
    """Kommt das Nötige vor und das Falsche nicht? Kleine Wörter zählen nur ganz, alles andere ab dem Wortanfang („lok“ findet Lokführerin)."""
    da=lambda m: any(re.search(r"(?<!\w)"+(x.strip() if "[" in x else re.escape(x.strip()))+(r"(?!\w)" if x.strip(" ,") in GANZ else ""),a.lower()) for x in m.lower().split("|") if x.strip()); return da(q["soll"]) and not (q["nicht"] and da(q["nicht"]))
GANZ=set("ja nein nicht kein keine noch tee oft gern viel viele groß laut rad major ihnen".split())
def zaehle(qs,aus):
    z=collections.defaultdict(lambda:[0,0]); out=[]
    for q,a in zip(qs,aus):
        fakt=erfuellt(q,a) if q["soll"] else None; an=schleuse.annehmen(a,q["name"],q["sie"],q["zuege"][-1],q["zuege"][:-1],q["system"]); z[q["kat"]][0]+=1; z[q["kat"]][1]+=an is not None
        if fakt is not None: z["#"+q["kat"]][0]+=1; z["#"+q["kat"]][1]+=fakt
        out.append(dict(id=q["id"],kat=q["kat"],system=q["system"],zuege=q["zuege"],antwort=a,fakt=fakt,schleuse=an))
    return z,out
if __name__=="__main__":
    p=argparse.ArgumentParser(); p.add_argument("--modell",required=True); p.add_argument("--satz",default="val"); p.add_argument("--aus"); p.add_argument("--temp",type=float,default=0.); p.add_argument("--zeigen",type=int,default=0); p.add_argument("--entwuerfe",type=int,default=1); p.add_argument("--viele",type=int,default=0); a=p.parse_args()
    qs=fragen(a.satz); t=time.time(); qs=qs[:a.viele] if a.viele else qs
    if a.modell.endswith(".gguf"):
        import gguf_lauf; aus=[]
        for q,z in zip(qs,gguf_lauf.entwuerfe(a.modell,[teile(q) for q in qs],None,a.temp,2,a.entwuerfe)):   # wie im Spiel: der wahrscheinlichste Entwurf, der durch die Kontrolle kommt
            z=sorted(z,key=lambda x:-x[0]) or [(0,0,"")]; aus.append(next((x[2] for x in z if schleuse.annehmen(x[2],q["name"],q["sie"],q["zuege"][-1],q["zuege"][:-1],q["system"])),z[0][2]))
    else: aus=hf(a.modell,qs,a.temp)
    z,out=zaehle(qs,aus)
    for k,(n,g) in sorted(z.items()): print(f"{'Inhalt ' if k[0]=='#' else 'Schleuse '}{k.strip('#'):16} {g:3}/{n}")
    print(f"{time.time()-t:.0f}s")
    if a.aus: open(a.aus,"w",encoding="utf-8").write("".join(json.dumps(x,ensure_ascii=False)+"\n" for x in out))
    for x in random.Random(1).sample(out,min(a.zeigen,len(out))): print(f"[{x['kat']}{'' if x['fakt'] is None else ' ok' if x['fakt'] else ' FALSCH'}] {' >> '.join(x['zuege'])} => {x['antwort']}")

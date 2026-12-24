"""Lässt ein Modell Fragen beantworten und zählt, was sich zählen lässt. Freie Güte wird getrennt von Menschen- oder Prüferhand bewertet (bewerten.py).
  python eval.py --modell <ordner oder datei.gguf> --satz val|test|schluss|fremd --aus antworten.jsonl"""
import argparse,json,os,re,subprocess,sys,time,random,warnings; warnings.filterwarnings("ignore")
import datensatz,schleuse
HIER=os.path.dirname(os.path.abspath(__file__)); AN,ZU="<|im_start|>","<|im_end|>"
def fragen(satz):
    out=[]
    if satz in("val","test","train"):
        for l in open(os.path.join(HIER,"daten","fertig",satz+".jsonl"),encoding="utf-8"):
            d=json.loads(l); out.append(dict(id=d["id"],kat=d["category"],system=d["messages"][0]["content"],zuege=[m["content"] for m in d["messages"][1:-1]],soll=d["check"],nicht=d["forbid"],name=d["context"]["name"],sie=d["context"]["sie"],muster=d["messages"][-1]["content"]))
    elif satz=="schluss":
        r=random.Random(5)
        for n,l in enumerate(x for x in open(os.path.join(HIER,"pruefung","schluss.txt"),encoding="utf-8") if x.strip() and not x.startswith("#")):
            p=l.rstrip("\n").split("\t"); kat,wa,kontext,q,soll,nicht=p[:6]
            wesen,anrede=wa.rsplit("-",1); k=datensatz.person(r,wesen,anrede=="s")
            if kontext:
                feld,wert=kontext.split("=",1); k[datensatz.NAMEN[feld]]=wert
            out.append(dict(id=f"schluss-{n:03d}",kat=kat,system=datensatz.system(k),zuege=q.split(">>"),soll=[soll] if soll else [],nicht=[nicht] if nicht else [],name=k["name"],sie=k["sie"],muster=""))
    else:
        r=random.Random(6 if satz=="fremd" else 8)
        for n,l in enumerate(open(os.path.join(HIER,"pruefung",satz+".jsonl"),encoding="utf-8")):
            d=json.loads(l); k=datensatz.person(r,sie=d["sie"]); out.append(dict(id=f"{satz}-{n:03d}",kat="fremd",system=datensatz.system(k),zuege=[d["frage"]],soll=[],nicht=[],name=k["name"],sie=k["sie"],muster=""))
    return out
def teile(q):
    t=[]
    for i,(w,s) in enumerate([("system",q["system"])]+[("user" if j%2==0 else "assistant",z) for j,z in enumerate(q["zuege"])]): t+=[(ZU+"\n" if i else "")+f"{AN}{w}\n",s.replace("<|"," ")]
    return t+[ZU+f"\n{AN}assistant\n"]
def hf(pfad,qs,temp,bos,denk=""):
    import torch; from transformers import AutoModelForCausalLM,AutoTokenizer; import transformers; transformers.logging.set_verbosity_error(); torch.set_num_threads(2)
    tok=AutoTokenizer.from_pretrained(pfad); m=AutoModelForCausalLM.from_pretrained(pfad,dtype=torch.bfloat16).eval(); ende=tok.convert_tokens_to_ids(ZU); aus=[]
    for i,q in enumerate(qs):
        x=("" if not bos else tok.bos_token)+"".join(teile(q))+denk; e=tok(x,return_tensors="pt",add_special_tokens=False); torch.manual_seed(7)
        with torch.no_grad(): o=m.generate(**e,max_new_tokens=48,do_sample=temp>0,temperature=temp or None,top_p=.9 if temp else None,top_k=40 if temp else None,repetition_penalty=1.05,eos_token_id=[ende,tok.eos_token_id],pad_token_id=tok.eos_token_id)
        aus.append(tok.decode(o[0,e.input_ids.shape[1]:],skip_special_tokens=False).split(ZU)[0].split("<|")[0].strip())
    return aus
def zaehle(qs,aus):
    import collections; z=collections.defaultdict(lambda:[0,0,0]); zeilen=[]
    for q,a in zip(qs,aus):
        t=a.lower(); fakt=None
        if q["soll"] or q["nicht"]: fakt=all(re.search(s.lower(),t) for s in q["soll"]) and not any(re.search(s.lower() if s.startswith("\\b") or "|" in s else r"\b"+s.lower(),t) for s in q["nicht"])
        an=schleuse.annehmen(a,q["name"],q["sie"],q["zuege"][-1],q["zuege"][:-1]); c=z[q["kat"]]; c[0]+=1; c[1]+=an is not None
        if fakt is not None: f=z["#"+q["kat"]]; f[0]+=1; f[1]+=fakt
        anrede=not (q["sie"] and re.search(r"\b(du|dich|dir|dein\w*)\b",a) or not q["sie"] and re.search(r"(?<!^)(?<![.!?…:„] )\b(Ihnen|Ihr|Ihre|Ihren|Ihrem|Ihrer)\b",a)); z["*anrede"][0]+=1; z["*anrede"][1]+=anrede
        zeilen.append(dict(id=q["id"],kat=q["kat"],system=q["system"],zuege=q["zuege"],antwort=a,fakt=fakt,schleuse=an,anrede=anrede))
    return z,zeilen
if __name__=="__main__":
    p=argparse.ArgumentParser(); p.add_argument("--modell",required=True); p.add_argument("--satz",default="val"); p.add_argument("--aus"); p.add_argument("--temp",type=float,default=0.); p.add_argument("--bos",action="store_true"); p.add_argument("--denk",default=""); p.add_argument("--zeigen",type=int,default=0); p.add_argument("--entwuerfe",type=int,default=1); p.add_argument("--gewicht",type=float,default=.5); a=p.parse_args()
    qs=fragen(a.satz); t=time.time()
    if a.modell.endswith(".gguf") and a.entwuerfe>1:
        import gguf_lauf; leer=[teile(dict(q,zuege=["…"])) for q in qs] if a.gewicht else None; aus=[]
        for q,z in zip(qs,gguf_lauf.entwuerfe(a.modell,[teile(q) for q in qs],leer,a.temp or .6,2,a.entwuerfe)):
            gut=[x for x in z if schleuse.annehmen(x[2],q["name"],q["sie"],q["zuege"][-1],q["zuege"][:-1])] or z; aus.append(max(gut,key=lambda x:x[0]-a.gewicht*x[1])[2])
    elif a.modell.endswith(".gguf"): import gguf_lauf; aus=gguf_lauf.antworten(a.modell,[teile(q) for q in qs],a.temp,a.denk)
    else: aus=hf(a.modell,qs,a.temp,a.bos,a.denk.replace("\\n","\n"))
    z,zeilen=zaehle(qs,aus)
    for k,(n,g,_) in sorted(z.items()): print(f"{'Fakt/Regel ' if k[0]=='#' else 'Schleuse ' if k[0]!='*' else ''}{k.strip('#*'):16} {g:3}/{n}")
    f=[v for k,v in z.items() if k[0]=="#"]; s=[v for k,v in z.items() if k[0] not in"#*"]; print(f"GESAMT Fakt/Regel {sum(x[1] for x in f)}/{sum(x[0] for x in f)} | Schleuse {sum(x[1] for x in s)}/{sum(x[0] for x in s)} | {time.time()-t:.0f}s")
    if a.aus: open(a.aus,"w",encoding="utf-8").write("".join(json.dumps(x,ensure_ascii=False)+"\n" for x in zeilen))
    for x in random.Random(1).sample(zeilen,min(a.zeigen,len(zeilen))): print(f"[{x['kat']}] {x['zuege'][-1]} => {x['antwort']}")

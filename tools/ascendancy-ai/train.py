"""Überwachtes Feintuning eines kleinen Sprachmodells auf dem eigenen Datensatz. Nur die Antworten der Figur tragen zum Fehler bei.
  python train.py --config konfig/gerpt2.json --aus /pfad/ausserhalb/des/repos
Fortsetzen: derselbe Aufruf, der letzte Zwischenstand liegt in <aus>/stand.pt. Die Gewichte gehören nie ins Repository."""
import argparse,json,math,os,random,re,time,hashlib,warnings; warnings.filterwarnings("ignore")
import torch
from transformers import AutoModelForCausalLM,AutoTokenizer
import transformers; transformers.logging.set_verbosity_error()
# GPT-2 rechnet mit einer eigenen Schicht. Als gewöhnliche lineare Schicht geschrieben, benutzt sie die schnelle Matrixeinheit des Prozessors. Das Ergebnis ist gleich.
from transformers.pytorch_utils import Conv1D
Conv1D.forward=lambda self,x: torch.nn.functional.linear(x,self.weight.t(),self.bias)
try:   # LFM2.5: Die kurze Faltung über drei Wörter als drei verschobene Summen. Gleiches Ergebnis, schneller und mit weniger Speicher.
    import transformers.models.lfm2.modeling_lfm2 as _l
    _alt=_l.causal_conv1d_forward
    def _neu(conv,h,cache=None,idx=None,**k):
        if cache is not None or conv.kernel_size[0]!=3: return _alt(conv,h,cache,idx,**k)
        w=conv.weight[:,0,:].unsqueeze(0); p=torch.nn.functional.pad(h,(2,0)); return p[...,:-2]*w[...,0:1]+p[...,1:-1]*w[...,1:2]+p[...,2:]*w[...,2:3]
    _l.causal_conv1d_forward=_neu
except (ImportError,AttributeError): pass
HIER=os.path.dirname(os.path.abspath(__file__)); AN,ZU="<|im_start|>","<|im_end|>"
def lade(s):
    """Ein Teil des eigenen Datensatzes oder, mit einem Pfad, eine andere Datei derselben Form. Eine fremde Datei darf beide Seiten des Gesprächs lehren."""
    return [json.loads(l) for l in open(s if os.path.sep in s else os.path.join(HIER,"daten","fertig",s+".jsonl"),encoding="utf-8")]
BOLDT="<|endoftext|>"   # Boldt trennt mit <|system|>, <|user|>, <|assistant|> und beendet jede Zeile mit <|endoftext|>
FORM="chatml"
def text(messages,offen=False,beide=False):
    """ChatML oder die Form von Boldt, dieselbe wie im Spiel. Gibt Stücke mit der Angabe zurück, ob gelernt wird."""
    t=[]
    if FORM=="boldt":
        for m in messages: t+=[(f"<|{m['role']}|>\n",False),(m["content"]+BOLDT,m["role"]=="assistant" or beide and m["role"]=="user")]
        if offen: t.append(("<|assistant|>\n",False))
        return t
    for m in messages: t+= [(f"{AN}{m['role']}\n",False),(m["content"]+ZU,m["role"]=="assistant" or beide and m["role"]=="user"),("\n",False)]
    if offen: t.append((f"{AN}assistant\n",False))
    return t
def kodiere(tok,messages,lang,rest,beide=False):
    ids=[];w=[]
    if tok.bos_token_id is not None and tok.bos_token!="<|endoftext|>": ids.append(tok.bos_token_id); w.append(0.)
    for s,lernen in text(messages,beide=beide):
        x=tok(s,add_special_tokens=False).input_ids; ids+=x; w+=[1. if lernen else rest]*len(x)
    return ids[:lang],w[:lang]
def schreibweise(messages,r):
    """Dieselbe Frage, wie man sie auf dem Telefon tippt: klein, ohne Satzzeichen, mit Füllwort oder Vertipper. Der Kontext und die Antwort bleiben."""
    m=[dict(x) for x in messages]; i=max(j for j,x in enumerate(m) if x["role"]=="user"); t=m[i]["content"]; w=r.random()
    if w<.18: t=t.rstrip(".!?")
    elif w<.36: t=t.lower().rstrip(".!?")
    elif w<.46: t=r.choice(["Sag mal, ","Du, ","Mal was anderes: ","Übrigens, "] if not re.search(r"\b(Sie|Ihnen|Ihr\w*)\b",t) and t.endswith("?") else ["Übrigens, ","Ach, ","Sagen Sie, "] if t.endswith("?") else ["Übrigens: ","Ach, "])+(t[0].lower() if not re.match(r"(Sie|Ihr|Ihnen)\b",t) else t[0])+t[1:]
    elif w<.52 and len(t)>8:
        j=r.randrange(1,len(t)-2)
        if t[j].isalpha() and t[j+1].isalpha(): t=t[:j]+t[j+1]+t[j]+t[j+2:]
    elif w<.58: t=t.replace("ä","ae").replace("ö","oe").replace("ü","ue").replace("ß","ss")
    m[i]["content"]=t; return m
def modell(k,pfad=None):
    tok=AutoTokenizer.from_pretrained(pfad or k["basis"]); m=AutoModelForCausalLM.from_pretrained(pfad or k["basis"],dtype=torch.bfloat16 if k.get("halb") else torch.float32)
    if FORM=="boldt": return tok,m
    neu=[t for t in (AN,ZU) if t not in tok.get_vocab()]
    if neu:
        tok.add_special_tokens({"additional_special_tokens":neu}); alt=m.get_input_embeddings().weight.shape[0]; m.resize_token_embeddings(len(tok))
        with torch.no_grad():
            e=m.get_input_embeddings().weight; mittel=e[:alt].mean(0)
            for i in range(alt,len(tok)): e[i]=mittel+torch.randn_like(mittel)*e[:alt].std(0)*.1
    return tok,m
def flott(m):
    """Dieselbe Rechnung wie LoRA in peft, aber ohne die Eingaben für jede Schicht erst in das genaue Zahlenformat und dann wieder zurück zu wandeln. Spart auf dem Prozessor rund ein Drittel der Zeit."""
    from peft.tuners.lora import Linear
    def vor(q):
        f=torch.nn.functional.linear
        return lambda x,*_,**__: q.base_layer(x)+f(f(x,q.lora_A["default"].weight),q.lora_B["default"].weight*q.scaling["default"])
    for q in m.modules():
        if isinstance(q,Linear): assert isinstance(q.lora_dropout["default"],torch.nn.Identity); q.forward=vor(q)
    return m
def stapel(tok,paare,groesse,r=None):
    o=sorted(range(len(paare)),key=lambda i:(len(paare[i][0])//12,r.random() if r else 0)); s=[o[i:i+groesse] for i in range(0,len(o),groesse)]
    if r: r.shuffle(s)
    for b in s:
        n=(max(len(paare[i][0]) for i in b)+31)//32*32; x=torch.full((len(b),n),tok.pad_token_id or 0); g=torch.zeros(len(b),n); a=torch.zeros(len(b),n,dtype=torch.long)
        for j,i in enumerate(b): d,w=paare[i]; x[j,:len(d)]=torch.tensor(d); g[j,:len(w)]=torch.tensor(w); a[j,:len(d)]=1
        yield x,g,a
def fehler(m,x,g,a):
    """Das Vokabular wird nur dort berechnet, wo gelernt wird. Das spart den größten Teil von Zeit und Speicher."""
    voll=m.get_base_model() if hasattr(m,"get_base_model") else m
    h=voll.base_model(input_ids=x,attention_mask=a).last_hidden_state[:,:-1]; o=g[:,1:]>0
    l=voll.get_output_embeddings()(h[o]).float(); w=g[:,1:][o]
    return (torch.nn.functional.cross_entropy(l,x[:,1:][o],reduction="none")*w).sum(),w.sum()
def pruefe(m,tok,paare,k):
    m.eval(); s=n=0.
    with torch.no_grad(),torch.autocast("cpu",torch.bfloat16):
        for x,g,a in stapel(tok,[(i,[float(y==1) for y in w]) for i,w in paare],k["stapel"]): u,v=fehler(m,x,g,a); s+=u.item(); n+=v.item()
    m.train(); return s/n
def main():
    p=argparse.ArgumentParser(); p.add_argument("--config",required=True); p.add_argument("--aus",required=True); p.add_argument("--schritte",type=int); p.add_argument("--minuten",type=float,default=9e9); z=p.parse_args()
    k=json.load(open(z.config)); global FORM; FORM=k.get("form","chatml"); os.makedirs(z.aus,exist_ok=True); torch.set_num_threads(k.get("kerne",os.cpu_count())); torch.manual_seed(k["seed"]); r=random.Random(k["seed"])
    tok,m=modell(k); roh=lade(k.get("daten","train")); tr=[kodiere(tok,d["messages"],k["laenge"],k["rest"],k.get("beide",False)) for d in roh]; va=[kodiere(tok,d["messages"],k["laenge"],k["rest"]) for d in lade("val")]
    if k.get("lora"):
        from peft import LoraConfig,get_peft_model
        m=get_peft_model(m,LoraConfig(task_type="CAUSAL_LM",**k["lora"]))
        for q in m.parameters():
            if q.requires_grad: q.data=q.data.float()   # die Zusätze lernen in voller Genauigkeit, der Grundstock bleibt halb
        if k.get("start"):   # zweite Stufe: weiter mit dem, was die erste gelernt hat
            from peft import set_peft_model_state_dict; from safetensors.torch import load_file
            q=set_peft_model_state_dict(m,load_file(os.path.join(k["start"],"adapter_model.safetensors"))); assert not q.unexpected_keys
        if k.get("halb"): flott(m)
    if k.get("dropout") is not None:
        for q in m.modules():
            if isinstance(q,torch.nn.Dropout): q.p=k["dropout"]
        for q in m.modules():
            if hasattr(q,"attn_dropout"): q.attn_dropout.p=0.   # kostet auf dem Prozessor viel und bringt wenig
    lern=[q for q in m.parameters() if q.requires_grad]; vor=hashlib.sha256(b"".join(q.detach().numpy().tobytes()[:4096] for q in lern)).hexdigest()[:16]
    je=math.ceil(len(tr)/k["stapel"]); ende=z.schritte or int(je*k["epochen"]); opt=torch.optim.AdamW([{"params":[q for q in lern if q.dim()>1],"weight_decay":k["verfall"]},{"params":[q for q in lern if q.dim()<2],"weight_decay":0.}],lr=k["rate"],betas=(.9,.98),fused=True)
    plan=lambda s: min(1,(s+1)/k["anlauf"])*(k["boden"]+(1-k["boden"])*.5*(1+math.cos(math.pi*min(1,s/ende))))
    s=0; ep=0; best=(9e9,-1); log=[]; stand=os.path.join(z.aus,"stand.pt")
    if os.path.exists(os.path.join(z.aus,"letzter")): return print("schon fertig")
    if os.path.exists(stand):
        q=torch.load(stand,weights_only=False); [p.data.copy_(y) for p,y in zip(lern,q["m"],strict=True)]; opt.load_state_dict(q["o"]); s,ep,best,log=q["s"],q["ep"],q["best"],q["log"]; print("weiter bei Schritt",s,flush=True)
    else: log.append(dict(schritt=0,val=pruefe(m,tok,va,k))); print(f"Lernbar {sum(q.numel() for q in lern)/1e6:.1f} Mio, {len(tr)} Beispiele, {ende} Schritte, Fehler vor dem Training {log[0]['val']:.3f}",flush=True)
    def sichern():
        """Nur was gelernt wird und der Zustand des Lernens. Bricht der Lauf ab, geht er mit demselben Aufruf hier weiter."""
        torch.save(dict(m=[q.detach() for q in lern],o=opt.state_dict(),s=s,ep=s//je,best=best,log=log),stand+".neu"); os.replace(stand+".neu",stand)
    m.train(); t0=time.time(); w=0; summe=[]
    while s<ende:
        rr=random.Random(k["seed"]*1000+ep)
        if k.get("schreibweise"): tr=[kodiere(tok,schreibweise(d["messages"],rr),k["laenge"],k["rest"]) for d in roh]   # jede Runde eine andere
        alle=list(stapel(tok,tr,k["stapel"],rr)); ab=s-ep*je
        for x,g,a in alle[ab:]:
            for gr in opt.param_groups: gr["lr"]=k["rate"]*plan(s)
            n=k.get("portion",len(x)); ges=g[:,1:].gt(0).sum().item(); u=0.; v=1.
            for i in range(0,len(x),n):   # kleine Portionen, gemeinsamer Schritt: dasselbe Ergebnis mit weniger Speicher
                b=(int(a[i:i+n].sum(1).max())+31)//32*32   # wenige verschiedene Längen, sonst baut der Prozessor seine Rechenwege ständig neu
                with torch.autocast("cpu",torch.bfloat16): e,_=fehler(m,x[i:i+n,:b],g[i:i+n,:b],a[i:i+n,:b])
                (e/ges).backward(); u+=e.detach()/ges
            torch.nn.utils.clip_grad_norm_(lern,1.,foreach=False); opt.step(); opt.zero_grad(set_to_none=True); s+=1; w+=int(a.sum()); summe.append(float(u/v))
            if s%k["pruefen"]==0 or s==ende:
                v=pruefe(m,tok,va,k); log.append(dict(schritt=s,epoche=round(s/je,2),train=sum(summe)/len(summe),val=v,sekunden=round(time.time()-t0),token_je_s=round(w/(time.time()-t0)))); summe=[]; print(json.dumps(log[-1]),flush=True)
                if v<best[0]:
                    best=(v,s); ziel=os.path.join(z.aus,"best"); (m.merge_and_unload() if False else m).save_pretrained(ziel); tok.save_pretrained(ziel)
                json.dump(dict(config=k,log=log,best=best,gewichte_vorher=vor,gewichte_nachher=hashlib.sha256(b"".join(q.detach().numpy().tobytes()[:4096] for q in lern)).hexdigest()[:16]),open(os.path.join(z.aus,"lauf.json"),"w"),indent=1)
            if s%k.get("sichern",10**9)==0: sichern()
            if s in k.get("halten",[]): ziel=os.path.join(z.aus,f"schritt{s}"); m.save_pretrained(ziel); tok.save_pretrained(ziel)   # ein Zwischenstand je Runde, zum Vergleich der Antworten
            if s>=ende or (time.time()-t0)/60>z.minuten: break
        else: ep+=1; continue
        break
    sichern(); print("Ende bei Schritt",s,"bester",best,flush=True)
    if s>=ende: ziel=os.path.join(z.aus,"letzter"); m.save_pretrained(ziel); tok.save_pretrained(ziel); os.remove(stand)
if __name__=="__main__": main()

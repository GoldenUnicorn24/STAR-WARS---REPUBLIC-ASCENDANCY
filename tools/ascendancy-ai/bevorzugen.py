"""Zweite Stufe nach dem Feintuning: Das Modell lernt, die handgeschriebene Antwort seinem eigenen Entwurf vorzuziehen (SPIN, Chen u. a. 2024, mit dem Fehlermaß von DPO).
Kein fremdes Modell ist beteiligt: Die schwächere Seite jedes Paars schreibt das eigene Modell, die bessere steht im Datensatz.
  python bevorzugen.py entwuerfe --gguf modell.gguf --aus paare.jsonl            # nur Trainingsfragen
  SKRIPT=bevorzugen.py ./lauf.sh lernen --basis <ordner> --paare paare.jsonl --aus <ordner>"""
import argparse,json,math,os,random,re,time
import eval as pruef
def worte(s): return set(re.findall(r"\w+",s.lower()))
def entwuerfe(a):
    import gguf_lauf; qs=pruef.fragen("train"); roh=[json.loads(l) for l in open(os.path.join(pruef.HIER,"daten","fertig","train.jsonl"),encoding="utf-8")]; r=random.Random(11)
    hand=[i for i,d in enumerate(roh) if d["origin"]!="erzeugt"]; erz=[i for i,d in enumerate(roh) if d["origin"]=="erzeugt"]; r.shuffle(erz); wahl=hand+erz[:a.erzeugt]; aus=[]; doppelt=0
    for i,z in zip(wahl,gguf_lauf.entwuerfe(a.gguf,[pruef.teile(qs[i]) for i in wahl],None,a.temp,2,a.je)):
        gut=roh[i]["messages"][-1]["content"]; w=worte(gut); anders=[t for _,_,t in z if t and len(w&worte(t))/len(w|worte(t))<.6]
        if not anders: doppelt+=1
        aus+=[dict(id=roh[i]["id"],messages=roh[i]["messages"],schwach=t) for t in anders]
    open(a.aus,"w",encoding="utf-8").write("".join(json.dumps(x,ensure_ascii=False)+"\n" for x in aus)); print(f"{len(aus)} Paare aus {len(wahl)} Fragen, bei {doppelt} war der Entwurf schon die richtige Antwort"); [print(x["messages"][-2]["content"],"=>",x["messages"][-1]["content"],"| statt:",x["schwach"]) for x in r.sample(aus,8)]
def lernen(a):
    import torch,train
    torch.set_num_threads(2); torch.manual_seed(7); r=random.Random(7); tok,m=train.modell({"basis":a.basis}); P=[json.loads(l) for l in open(a.paare,encoding="utf-8")]; va=[train.kodiere(tok,d["messages"],320,0.) for d in train.lade("val")]
    seiten=[train.kodiere(tok,p["messages"][:-1]+[dict(role="assistant",content=t)],320,0.) for p in P for t in (p["messages"][-1]["content"],p["schwach"])]
    for q in m.modules():
        if isinstance(q,torch.nn.Dropout): q.p=0.
    def logp(b):
        x,g,at=feld(b); h=m.base_model(input_ids=x,attention_mask=at).last_hidden_state[:,:-1]; o=g[:,1:]>0; l=m.get_output_embeddings()(h[o]).float(); e=-torch.nn.functional.cross_entropy(l,x[:,1:][o],reduction="none"); reihe=torch.arange(len(b)).unsqueeze(1).expand_as(o)[o]
        return torch.zeros(len(b)).index_add(0,reihe,e),torch.zeros(len(b)).index_add(0,reihe,torch.ones_like(e))
    def feld(b):
        n=(max(len(d) for d,_ in b)+15)//16*16; x=torch.full((len(b),n),tok.pad_token_id or 0); g=torch.zeros(len(b),n); at=torch.zeros(len(b),n,dtype=torch.long)
        for j,(d,w) in enumerate(b): x[j,:len(d)]=torch.tensor(d); g[j,:len(w)]=torch.tensor(w); at[j,:len(d)]=1
        return x,g,at
    o=sorted(range(len(P)),key=lambda i:len(seiten[2*i][0])//16); bl=[o[i:i+a.stapel] for i in range(0,len(o),a.stapel)]; vorher={}
    m.eval()
    with torch.no_grad(),torch.autocast("cpu",torch.bfloat16):
        for b in bl:
            l,_=logp([seiten[2*i+s] for i in b for s in (0,1)])
            for j,i in enumerate(b): vorher[i]=(l[2*j].item(),l[2*j+1].item())
    k=dict(stapel=16); print("Paare",len(P),"Fehler vorher",round(train.pruefe(m,tok,va,k),3),"Anteil richtig herum",round(sum(x>y for x,y in vorher.values())/len(P),3),flush=True)
    lern=list(m.parameters()); opt=torch.optim.AdamW(lern,lr=a.rate,betas=(.9,.98),weight_decay=0.,fused=True); ende=int(len(bl)*a.epochen); s=0; t0=time.time(); log=[]; S=[0.,0.,0.]; m.train(); os.makedirs(a.aus,exist_ok=True)
    while s<ende:
        r.shuffle(bl)
        for b in bl:
            for gr in opt.param_groups: gr["lr"]=a.rate*min(1,(s+1)/20)*(.1+.9*.5*(1+math.cos(math.pi*s/ende)))
            with torch.autocast("cpu",torch.bfloat16): l,n=logp([seiten[2*i+q] for i in b for q in (0,1)])
            v=torch.tensor([vorher[i] for i in b]); d=(l[0::2]-v[:,0])-(l[1::2]-v[:,1]); u=-torch.nn.functional.logsigmoid(a.beta*d).mean(); sft=-(l[0::2].sum()/n[0::2].sum()); (u+a.sft*sft).backward()
            torch.nn.utils.clip_grad_norm_(lern,1.,foreach=False); opt.step(); opt.zero_grad(set_to_none=True); s+=1; S[0]+=u.item(); S[1]+=sft.item(); S[2]+=(d>0).float().mean().item()
            if s%a.pruefen==0 or s==ende:
                log.append(dict(schritt=s,vorzug=S[0]/a.pruefen,sft=S[1]/a.pruefen,besser=S[2]/a.pruefen,val=train.pruefe(m,tok,va,k),sekunden=round(time.time()-t0))); S=[0.,0.,0.]; print(json.dumps(log[-1]),flush=True); json.dump(dict(einstellungen=vars(a),log=log),open(os.path.join(a.aus,"lauf.json"),"w"),indent=1)
            if s in (ende//2,ende): z=os.path.join(a.aus,"halb" if s<ende else "letzter"); m.save_pretrained(z); tok.save_pretrained(z)
            if s>=ende: break
if __name__=="__main__":
    p=argparse.ArgumentParser(); s=p.add_subparsers(dest="was",required=True); e=s.add_parser("entwuerfe"); e.add_argument("--gguf",required=True); e.add_argument("--aus",required=True); e.add_argument("--temp",type=float,default=.8); e.add_argument("--je",type=int,default=1); e.add_argument("--erzeugt",type=int,default=500)
    l=s.add_parser("lernen"); l.add_argument("--basis",required=True); l.add_argument("--paare",required=True); l.add_argument("--aus",required=True); l.add_argument("--rate",type=float,default=1e-5); l.add_argument("--beta",type=float,default=.1); l.add_argument("--sft",type=float,default=.3); l.add_argument("--stapel",type=int,default=8); l.add_argument("--epochen",type=float,default=1.); l.add_argument("--pruefen",type=int,default=50)
    a=p.parse_args(); entwuerfe(a) if a.was=="entwuerfe" else lernen(a)

"""Zweite Stufe nach dem Feintuning: Das Modell lernt, die handgeschriebene Antwort seinem eigenen Entwurf vorzuziehen (SPIN, Chen u. a. 2024, mit dem Fehlermaß von DPO).
Kein fremdes Modell ist beteiligt: Die schwächere Seite jedes Paars schreibt das eigene Modell, die bessere steht im Datensatz.
  python bevorzugen.py entwuerfe --gguf modell.gguf --aus paare.jsonl            # nur Trainingsfragen
  SKRIPT=bevorzugen.py ./lauf.sh lernen --basis <ordner> --paare paare.jsonl --aus <ordner>"""
import argparse,json,math,os,random,re,time
import eval as pruef
def worte(s): return set(re.findall(r"\w+",s.lower()))
def worteschl(t): return " ".join(re.findall(r"\w+",t.lower()))
def entwuerfe(a):
    import gguf_lauf,schlicht; qs=pruef.fragen("train"); roh=[json.loads(l) for l in open(os.path.join(pruef.HIER,"daten","fertig","train.jsonl"),encoding="utf-8")]; r=random.Random(11)
    hand=[i for i,d in enumerate(roh) if d["origin"]!="erzeugt"]; schl=[i for i,d in enumerate(roh) if d["category"]=="schlicht"]; erz=[i for i,d in enumerate(roh) if d["origin"]=="erzeugt" and d["category"]!="schlicht"]; [r.shuffle(x) for x in(hand,schl,erz)]
    wahl=hand[:a.hand]+schl[:a.schlicht]+erz[:a.erzeugt]; aus=[]; doppelt=0
    for i,z in zip(wahl,gguf_lauf.entwuerfe(a.gguf,[pruef.teile(qs[i]) for i in wahl],None,a.temp,2,a.je)):
        gut=roh[i]["messages"][-1]["content"]; w=worte(gut); anders=[t for _,_,t in z if t and len(w&worte(t))/len(w|worte(t))<.6]
        if roh[i]["category"]=="schlicht": passt={worteschl(x) for x in schlicht.antworten(roh[i]["messages"][-2]["content"]) for x in x}; anders=[t for t in anders if worteschl(t) not in passt]   # auch eine andere Antwort derselben Satzart ist richtig
        if not anders: doppelt+=1
        aus+=[dict(id=roh[i]["id"],messages=roh[i]["messages"],schwach=t) for t in anders]
    open(a.aus,"w",encoding="utf-8").write("".join(json.dumps(x,ensure_ascii=False)+"\n" for x in aus)); print(f"{len(aus)} Paare aus {len(wahl)} Fragen, bei {doppelt} war der Entwurf schon die richtige Antwort"); [print(x["messages"][-2]["content"],"=>",x["messages"][-1]["content"],"| statt:",x["schwach"]) for x in r.sample(aus,8)]
def richten(a):
    """Fragen ohne Musterantwort (Tatoeba) und ein Teil der eigenen: Das Modell schreibt mehrere Entwürfe, ein größeres, frei lizenziertes Modell ordnet sie. Bester gegen schlechtesten ergibt ein Paar."""
    import gguf_lauf,datensatz,schleuse
    norm=lambda t:re.sub(r"[^a-zäöüß ]","",t.lower()); weg={norm(q["zuege"][-1]) for s in("val","test","schluss","fremd") for q in pruef.fragen(s)}; r=random.Random(a.seed); qs=[]
    for z in open(a.fragen,encoding="utf-8"):
        n,t=z.rstrip("\n").split("\t")
        if norm(t) in weg: continue
        sie=True if re.search(r"(?<!^)\b(Sie|Ihnen|Ihr\w*)\b",t) else False if re.search(r"\b([Dd]u|[Dd]ich|[Dd]ir|[Dd]ein\w*)\b",t) else r.random()<.5
        k=datensatz.person(r,sie=sie); qs.append(dict(id="tatoeba-"+n,system=datensatz.system(k),zuege=[t],name=k["name"],sie=k["sie"]))
    eigen=[q for q in pruef.fragen("train") if q["kat"] in("trost","dienst","unwissen","widerspruch","mehrere_zuege","keine_handlung","negation") or q["kat"].startswith("lage_")]; r.shuffle(eigen); qs+=eigen[:a.eigene]; r.shuffle(qs)
    fertig={json.loads(l)["id"] for l in open(a.aus,encoding="utf-8")} if os.path.exists(a.aus) else set(); offen=[q for q in qs if q["id"] not in fertig]; t0=time.time(); print(len(offen),"Fragen",flush=True)
    for s in range(0,len(offen),200):
        b=offen[s:s+200]; E=gguf_lauf.entwuerfe(a.gguf,[pruef.teile(q) for q in b],[pruef.teile(dict(q,zuege=["…"])) for q in b],a.temp,2,a.je); W=gguf_lauf.richten(a.richter,[q["zuege"] for q in b],[[x[2] or "…" for x in z] for z in E])
        with open(a.aus,"a",encoding="utf-8") as f:
            for q,z,w in zip(b,E,W):
                o=sorted(((x[0]/x[2]-.3*y[1],bool(schleuse.annehmen(y[2],q["name"],q["sie"],q["zuege"][-1],q["zuege"][:-1])),y[2]) for x,y in zip(w,z)),reverse=True); f.write(json.dumps(dict(id=q["id"],system=q["system"],zuege=q["zuege"],entwuerfe=o),ensure_ascii=False)+"\n")
        print(s+len(b),round(time.time()-t0),"s",flush=True)
def paare(a):
    """Aus den geordneten Entwürfen werden Paare: Der bessere muss die Ausgangskontrolle bestehen und deutlich vorn liegen."""
    aus=[]
    for l in open(a.urteile,encoding="utf-8"):
        d=json.loads(l); gut=[x for x in d["entwuerfe"] if x[1]]
        if not gut or len(d["entwuerfe"])<3: continue
        b=gut[0]; s=d["entwuerfe"][-1]
        if b[0]-s[0]<a.abstand or b[0]<a.mindest: continue
        m=[dict(role="system",content=d["system"])]+[dict(role="user" if i%2==0 else "assistant",content=z) for i,z in enumerate(d["zuege"])]+[dict(role="assistant",content=b[2])]; aus.append(dict(id=d["id"],messages=m,schwach=s[2]))
    if a.dazu: P=[json.loads(l) for l in open(a.dazu,encoding="utf-8")]; random.Random(5).shuffle(P); aus+=P[:a.dazu_zahl]
    random.Random(6).shuffle(aus); open(a.aus,"w",encoding="utf-8").write("".join(json.dumps(x,ensure_ascii=False)+"\n" for x in aus)); print(len(aus),"Paare"); [print(x["messages"][-2]["content"],"=>",x["messages"][-1]["content"],"| statt:",x["schwach"]) for x in random.Random(8).sample(aus,25)]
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
    p=argparse.ArgumentParser(); s=p.add_subparsers(dest="was",required=True); e=s.add_parser("entwuerfe"); e.add_argument("--gguf",required=True); e.add_argument("--aus",required=True); e.add_argument("--temp",type=float,default=.8); e.add_argument("--je",type=int,default=1); e.add_argument("--erzeugt",type=int,default=500); e.add_argument("--hand",type=int,default=99999); e.add_argument("--schlicht",type=int,default=0)
    l=s.add_parser("lernen"); l.add_argument("--basis",required=True); l.add_argument("--paare",required=True); l.add_argument("--aus",required=True); l.add_argument("--rate",type=float,default=1e-5); l.add_argument("--beta",type=float,default=.1); l.add_argument("--sft",type=float,default=.3); l.add_argument("--stapel",type=int,default=8); l.add_argument("--epochen",type=float,default=1.); l.add_argument("--pruefen",type=int,default=50)
    x=s.add_parser("richten"); [x.add_argument("--"+n,required=True) for n in("gguf","richter","fragen","aus")]; x.add_argument("--temp",type=float,default=.7); x.add_argument("--je",type=int,default=5); x.add_argument("--eigene",type=int,default=500); x.add_argument("--seed",type=int,default=3)
    y=s.add_parser("paare"); [y.add_argument("--"+n,required=True) for n in("urteile","aus")]; y.add_argument("--dazu"); y.add_argument("--dazu-zahl",type=int,default=1500); y.add_argument("--abstand",type=float,default=.6); y.add_argument("--mindest",type=float,default=-9.)
    a=p.parse_args(); globals()[a.was](a)

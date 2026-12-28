"""Misst mit dem untrainierten Basismodell, wie sehr jede handgeschriebene Antwort zu ihrer Frage gehört: Wahrscheinlichkeit nach der eigenen Frage minus Wahrscheinlichkeit nach fremden Fragen.
Antworten ohne Bezug bringen einem kleinen Modell nur bei, irgendetwas zu sagen. datensatz.py lässt die schwächsten weg. Schreibt daten/passung.json."""
import json,random,sys,torch,warnings; warnings.filterwarnings("ignore")
import datensatz as d,train
torch.set_num_threads(2); train.FORM="boldt"
if __name__=="__main__":
    tok,m=train.modell(dict(basis=sys.argv[1],halb=True)); m.eval(); r=random.Random(4); P=[]
    for b in d.einzel(roh=True)+d.gespraeche():
        for i in range(0,len(b["zuege"]),2): P.append((b["zuege"][i],b["zuege"][i+1]))
    P=list(dict.fromkeys(P)); fremd=[P[(i*7919+13)%len(P)][0] for i in range(len(P))]; S="Du unterhältst dich mit einer anderen Person und antwortest kurz."
    def bau(q,a): t=tok.encode(f"<|system|>\n{S}<|endoftext|><|user|>\n{q}<|endoftext|><|assistant|>\n",add_special_tokens=False); w=tok.encode(a+"<|endoftext|>",add_special_tokens=False); return t+w,len(t)
    X=[bau(q,a)+((i,j),) for i,((q,a),f) in enumerate(zip(P,fremd)) for j,q in enumerate((q,f))]; X.sort(key=lambda x:len(x[0])); W={}
    with torch.no_grad(),torch.autocast("cpu",torch.bfloat16):
        for s in range(0,len(X),32):
            B=X[s:s+32]; n=(max(len(t) for t,_,_ in B)+15)//16*16; x=torch.full((len(B),n),1); a=torch.zeros(len(B),n,dtype=torch.long)
            for i,(t,_,_) in enumerate(B): x[i,:len(t)]=torch.tensor(t); a[i,:len(t)]=1
            h=m.base_model(input_ids=x,attention_mask=a).last_hidden_state
            for i,(t,v,k) in enumerate(B): l=torch.log_softmax(m.lm_head(h[i,v-1:len(t)-1]).float(),-1); W[k]=l.gather(1,x[i,v:len(t),None]).sum().item()
            if s%1600==0: print(s,len(X),flush=True)
    json.dump({f"{q}|{a}":round(W[i,0]-W[i,1],2) for i,(q,a) in enumerate(P)},open("daten/passung.json","w"),ensure_ascii=False,indent=0)

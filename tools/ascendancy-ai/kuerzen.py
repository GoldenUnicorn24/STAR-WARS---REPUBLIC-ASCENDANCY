"""Kürzt das Vokabular eines GPT-2-Modells auf Wortteile, die in deutschen Alltagssätzen vorkommen, und legt die beiden Zeichen für Gesprächszüge an.
Kein Gewicht des Rumpfs ändert sich. Selten gebrauchte Wortteile zerfallen danach in kleinere, jedes Wort bleibt schreibbar.
  python kuerzen.py --basis base/gerpt2 --saetze deu_sentences.tsv.bz2 --groesse 28000 --aus base/gerpt2-28k
Mit --liste konfig/wortteile.txt entsteht genau das Vokabular des ausgelieferten Modells, ohne die Sätze neu zu zählen."""
import argparse,bz2,collections,json,os,torch,warnings; warnings.filterwarnings("ignore")
from transformers import AutoModelForCausalLM,AutoTokenizer,PreTrainedTokenizerFast
from tokenizers import Tokenizer
p=argparse.ArgumentParser(); [p.add_argument("--"+x,required=True) for x in("basis","aus")]; p.add_argument("--saetze"); p.add_argument("--liste"); p.add_argument("--groesse",type=int,default=28000); a=p.parse_args()
tok=AutoTokenizer.from_pretrained(a.basis); m=AutoModelForCausalLM.from_pretrained(a.basis,dtype=torch.float32); j=json.loads(tok.backend_tokenizer.to_str()); V=j["model"]["vocab"]; M=[tuple(x) if isinstance(x,list) else tuple(x.split(" ")) for x in j["model"]["merges"]]
z=collections.Counter(); HIER=os.path.dirname(os.path.abspath(__file__)); S=[]; name={i:t for t,i in V.items()}
if a.liste: halt={json.loads(l) for l in open(a.liste,encoding="utf-8")}; assert halt<=set(V)
else:
    S=[l.rstrip("\n").split("\t")[2] for l in bz2.open(a.saetze,"rt",encoding="utf-8")]+[x["content"] for l in open(os.path.join(HIER,"daten","fertig","train.jsonl"),encoding="utf-8") for x in json.loads(l)["messages"]]*5
    for i in range(0,len(S),20000):
        for x in tok(S[i:i+20000]).input_ids: z.update(x)
    woher={}
    for x,y in M: woher.setdefault(x+y,(x,y))
    halt={t for t in V if len(t)==1}|{"<|endoftext|>"}
    def nimm(t):
        if t in halt: return
        if t in woher:
            for q in woher[t]: nimm(q)
        halt.add(t)
    for i,_ in z.most_common():
        if len(halt)>=a.groesse-2: break
        nimm(name[i])
alt=sorted((V[t] for t in halt)); neu={name[i]:n for n,i in enumerate(alt)}
j["model"]["vocab"]=neu; j["model"]["merges"]=[[x,y] for x,y in M if x in neu and y in neu and x+y in neu]
for t in j.get("added_tokens",[]): t["id"]=neu[t["content"]]
os.makedirs(a.aus,exist_ok=True); t2=PreTrainedTokenizerFast(tokenizer_object=Tokenizer.from_str(json.dumps(j)),bos_token="<|endoftext|>",eos_token="<|endoftext|>",unk_token="<|endoftext|>",pad_token="<|endoftext|>")
e=m.transformer.wte.weight.detach()[alt]; h=m.lm_head.weight.detach()[alt]; t2.add_special_tokens({"additional_special_tokens":["<|im_start|>","<|im_end|>"]}); torch.manual_seed(1)
def dazu(w): return torch.cat([w,w.mean(0,keepdim=True)+torch.randn(2,w.shape[1])*w.std(0)*.1])
m.resize_token_embeddings(len(t2)); m.transformer.wte.weight.data=dazu(e); m.lm_head.weight.data=dazu(h); m.config.vocab_size=len(t2); m.config.tie_word_embeddings=False
m.config.bos_token_id=m.config.eos_token_id=neu["<|endoftext|>"]; m.generation_config.bos_token_id=m.generation_config.eos_token_id=neu["<|endoftext|>"]; m.save_pretrained(a.aus); t2.save_pretrained(a.aus)
S=S[:20000] or ["Guten Morgen."]; n1=sum(len(x) for x in tok(S).input_ids); n2=sum(len(x) for x in t2(S).input_ids); probe="Der Hyperraumsprung über Wüstenplanet Grünfels, ß-Frage?"; assert t2.decode(t2(probe).input_ids)==probe
print(f"{len(V)} -> {len(t2)} Wortteile, {len(j['model']['merges'])} Verbindungen, {sum(p.numel() for p in m.parameters())/1e6:.1f} Mio Gewichte, Alltagssätze brauchen {100*(n2/n1-1):.2f} % mehr Wortteile")

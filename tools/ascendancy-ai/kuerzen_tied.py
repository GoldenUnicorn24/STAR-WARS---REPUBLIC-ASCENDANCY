"""Wie kuerzen.py, für Modelle mit einer gemeinsamen Worttabelle (LFM2.5). Sonderzeichen außer den genannten entfallen."""
import argparse,bz2,collections,json,os,torch,warnings; warnings.filterwarnings("ignore")
from transformers import AutoModelForCausalLM,AutoTokenizer,PreTrainedTokenizerFast
from tokenizers import Tokenizer
p=argparse.ArgumentParser(); [p.add_argument("--"+x,required=True) for x in("basis","saetze","aus")]; p.add_argument("--groesse",type=int,default=24000); p.add_argument("--sonder",default="<|pad|>,<|startoftext|>,<|endoftext|>,<|im_start|>,<|im_end|>"); a=p.parse_args()
tok=AutoTokenizer.from_pretrained(a.basis); m=AutoModelForCausalLM.from_pretrained(a.basis,dtype=torch.float32); j=json.loads(tok.backend_tokenizer.to_str()); V=dict(j["model"]["vocab"]); M=[tuple(x) if isinstance(x,list) else tuple(x.split(" ")) for x in j["model"]["merges"]]; sonder=a.sonder.split(",")
for t in j["added_tokens"]: V[t["content"]]=t["id"]
extra={t["content"] for t in j["added_tokens"]}; assert all(s in V for s in sonder),[s for s in sonder if s not in V]
z=collections.Counter(); S=[l.rstrip("\n").split("\t")[2] for l in bz2.open(a.saetze,"rt",encoding="utf-8")]
S+=[x["content"] for l in open(os.path.join(os.path.dirname(os.path.abspath(__file__)),"daten","fertig","train.jsonl"),encoding="utf-8") for x in json.loads(l)["messages"]]*5
for i in range(0,len(S),20000):
    for x in tok(S[i:i+20000],add_special_tokens=False).input_ids: z.update(x)
name={i:t for t,i in V.items()}; woher={}
for x,y in M: woher.setdefault(x+y,(x,y))
halt={t for t in j["model"]["vocab"] if len(t)==1 and t not in extra}|set(sonder)
def nimm(t):
    if t in halt: return
    if t in woher: [nimm(q) for q in woher[t]]
    halt.add(t)
for i,_ in z.most_common():
    if len(halt)>=a.groesse: break
    if name[i] not in extra: nimm(name[i])
alt=sorted(V[t] for t in halt); neu={name[i]:n for n,i in enumerate(alt)}
j["model"]["vocab"]={t:i for t,i in neu.items() if t in j["model"]["vocab"]}; j["model"]["merges"]=[[x,y] for x,y in M if x in neu and y in neu and x+y in neu]; j["added_tokens"]=[dict(t,id=neu[t["content"]]) for t in j["added_tokens"] if t["content"] in sonder]
j["post_processor"]=None
os.makedirs(a.aus,exist_ok=True); t2=PreTrainedTokenizerFast(tokenizer_object=Tokenizer.from_str(json.dumps(j)),bos_token="<|startoftext|>",eos_token="<|im_end|>",pad_token="<|pad|>")
e=m.get_input_embeddings().weight.detach()[alt].clone(); m.resize_token_embeddings(len(alt)); m.get_input_embeddings().weight.data=e; m.tie_weights(); m.config.vocab_size=len(alt)
for c in(m.config,m.generation_config): c.bos_token_id,c.eos_token_id,c.pad_token_id=neu["<|startoftext|>"],neu["<|im_end|>"],neu["<|pad|>"]
m.save_pretrained(a.aus); t2.save_pretrained(a.aus); n1=sum(len(x) for x in tok(S[:20000],add_special_tokens=False).input_ids); n2=sum(len(x) for x in t2(S[:20000],add_special_tokens=False).input_ids)
probe="Der Hyperraumsprung über Wüstenplanet Grünfels, ß-Frage?"; assert t2.decode(t2(probe,add_special_tokens=False).input_ids)==probe
print(f"{len(name)} -> {len(t2)} Wortteile, {sum(q.numel() for q in m.parameters())/1e6:.1f} Mio Gewichte, {100*(n2/n1-1):.2f} % mehr Wortteile")

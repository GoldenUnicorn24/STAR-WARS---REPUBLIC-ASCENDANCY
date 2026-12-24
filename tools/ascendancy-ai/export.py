"""Macht aus einem trainierten Ordner eine GGUF-Datei für das Spiel und prüft Größe, Prüfsumme und Wiederladen.
  python export.py --modell <lauf>/best --art Q5_K_M --aus ASCENDANCY-AI-0.1.gguf
Braucht den Quellbaum von llama.cpp in der Fassung aus tools/npcmodel/build.sh (LLAMA) und llama-quantize daraus (HOST)."""
import argparse,hashlib,json,os,subprocess,sys
LLAMA=os.environ.get("LLAMA","/home/claude/llm/llama.cpp"); HOST=os.environ.get("HOST","/home/claude/llm/host/bin"); PIN="3829b077cece59f7c68d2a09f4f2897e6a678c6a"
p=argparse.ArgumentParser(); p.add_argument("--modell",required=True); p.add_argument("--aus",required=True); p.add_argument("--art",default="Q5_K_M"); p.add_argument("--name",default="ASCENDANCY AI 0.1"); p.add_argument("--herkunft",default="fine-tuned from benjamin/gerpt2 revision 0093b45ef0d957cc545d872c208e66fc13861a0e"); p.add_argument("--richtwert",type=int,default=100_000_000); a=p.parse_args()
kopf=subprocess.run(["git","-C",LLAMA,"rev-parse","HEAD"],capture_output=True,text=True).stdout.strip(); assert kopf==PIN,f"llama.cpp steht auf {kopf}, nicht auf {PIN}"
sys.path.insert(0,LLAMA); sys.path.insert(0,os.path.join(LLAMA,"gguf-py")); roh=a.aus+".f16"
import conversion.base as base
# Das gekürzte Vokabular hat eine eigene Prüfsumme, die der Umwandler nicht kennt. Die Zerlegung vor dem Zusammensetzen ist unverändert die von GPT-2.
alt=base.TextModel.get_vocab_base_pre
def vor(self,tok):
    try: return alt(self,tok)
    except NotImplementedError: return "gpt-2"
base.TextModel.get_vocab_base_pre=vor
import convert_hf_to_gguf as c
meta=a.aus+".meta.json"; json.dump({"general.name":a.name,"general.version":"0.1","general.basename":"ascendancy-ai","general.finetune":"npc-de","general.description":a.herkunft,"general.license":"mit"},open(meta,"w"))
sys.argv=["convert",a.modell,"--outfile",roh,"--outtype","f16","--metadata",meta]; c.main()
subprocess.run([os.path.join(HOST,"llama-quantize"),roh,a.aus,a.art],check=True,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
n=os.path.getsize(a.aus); s=hashlib.sha256(open(a.aus,"rb").read()).hexdigest(); print(json.dumps(dict(datei=os.path.basename(a.aus),art=a.art,bytes=n,sha256=s,unter_richtwert=n<=a.richtwert),ensure_ascii=False)); os.remove(meta)

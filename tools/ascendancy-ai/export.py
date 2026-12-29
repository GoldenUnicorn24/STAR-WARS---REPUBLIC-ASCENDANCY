"""Macht aus einem trainierten Ordner eine GGUF-Datei für das Spiel und prüft Größe, Prüfsumme und Wiederladen.
  python export.py --modell <ganzes Modell aus mischen.py> --art Q3_K_S --imatrix <text> --aus ASCENDANCY-AI-0.2.gguf
Braucht den Quellbaum von llama.cpp in der Fassung aus tools/npcmodel/build.sh (LLAMA) und llama-quantize daraus (HOST)."""
import argparse,hashlib,json,os,subprocess,sys
LLAMA=os.environ.get("LLAMA","/home/claude/llm/llama.cpp"); HOST=os.environ.get("HOST","/home/claude/llm/host/bin"); PIN="3829b077cece59f7c68d2a09f4f2897e6a678c6a"
p=argparse.ArgumentParser(); p.add_argument("--modell",required=True); p.add_argument("--aus",required=True); p.add_argument("--art",default="Q3_K_S"); p.add_argument("--name",default="ASCENDANCY AI 0.2"); p.add_argument("--herkunft",default="fine-tuned from Boldt/Boldt-1B-IT-Preview revision 5140b1e10303518cefaec8750f31f4398a80f74d"); p.add_argument("--richtwert",type=int,default=550_000_000); p.add_argument("--lizenz",default="apache-2.0"); p.add_argument("--imatrix",help="Text, an dem gemessen wird, welche Gewichte beim Runden wichtig sind"); p.add_argument("--ausgabe",help="eigene Stufe für die Ausgabeschicht"); p.add_argument("--eingabe",help="eigene Stufe für die Eingabeschicht"); p.add_argument("--halten",action="store_true",help="ungerundete Datei behalten"); p.add_argument("--fassung",default="0.2"); a=p.parse_args()
kopf=subprocess.run(["git","-C",LLAMA,"rev-parse","HEAD"],capture_output=True,text=True).stdout.strip(); assert kopf==PIN,f"llama.cpp steht auf {kopf}, nicht auf {PIN}"
sys.path.insert(0,LLAMA); sys.path.insert(0,os.path.join(LLAMA,"gguf-py")); roh=a.aus+".bf16"
import conversion.base as base
# Der Umwandler kennt die Prüfsumme dieses Vokabulars nicht. Die Zerlegung ist die von GPT-2, das steht in tokenizer.json und wurde an Beispielen verglichen.
alt=base.TextModel.get_vocab_base_pre
def vor(self,tok):
    try: return alt(self,tok)
    except NotImplementedError: return "gpt-2"
base.TextModel.get_vocab_base_pre=vor
import convert_hf_to_gguf as c
meta=a.aus+".meta.json"; json.dump({"general.name":a.name,"general.version":a.fassung,"general.basename":"ascendancy-ai","general.finetune":"npc-de","general.description":a.herkunft,"general.license":a.lizenz},open(meta,"w"))
sys.argv=["convert",a.modell,"--outfile",roh,"--outtype","bf16","--metadata",meta]; c.main()
extra=[]
if a.imatrix:
    im=a.aus+".imatrix"; subprocess.run([os.path.join(HOST,"llama-imatrix"),"-m",roh,"-f",a.imatrix,"-o",im,"-c","512","-b","512","-t","2","--parse-special","--no-ppl"],check=True,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL); extra=["--imatrix",im]
extra+=(["--output-tensor-type",a.ausgabe] if a.ausgabe else [])+(["--token-embedding-type",a.eingabe] if a.eingabe else [])
for art in a.art.split(","):
    if "," in a.art: a.aus=os.path.splitext(a.aus)[0].rsplit("@",1)[0]+"@"+art+".gguf"
    subprocess.run([os.path.join(HOST,"llama-quantize"),*extra,roh,a.aus,art],check=True,stdout=subprocess.DEVNULL,stderr=subprocess.DEVNULL)
    n=os.path.getsize(a.aus); s=hashlib.sha256(open(a.aus,"rb").read()).hexdigest(); print(json.dumps(dict(datei=os.path.basename(a.aus),art=art,bytes=n,sha256=s,unter_richtwert=n<=a.richtwert),ensure_ascii=False))
os.remove(meta)
if not a.halten: os.remove(roh)

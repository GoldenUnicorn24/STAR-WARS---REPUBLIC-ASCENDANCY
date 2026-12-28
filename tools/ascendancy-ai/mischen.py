"""Fügt die gelernten Zusätze in das Basismodell ein und schreibt es ganz heraus. --staerke unter 1 nimmt einen Teil des Gelernten zurück, --mit mittelt mit einem zweiten Zwischenstand."""
import argparse,torch,json,os,shutil,warnings; warnings.filterwarnings("ignore")
from safetensors.torch import load_file,save_file
p=argparse.ArgumentParser(); p.add_argument("--stand",required=True); p.add_argument("--staerke",type=float,default=1.); p.add_argument("--mit"); p.add_argument("--aus",required=True); a=p.parse_args()
c=json.load(open(os.path.join(a.stand,"adapter_config.json"))); s=c["lora_alpha"]/c["r"]; basis=c["base_model_name_or_path"]; teile=[(a.stand,a.staerke)] if not a.mit else [(a.stand,a.staerke/2),(a.mit,a.staerke/2)]
W=load_file(os.path.join(basis,"model.safetensors")); n=0; genau={}
for ort,f in teile:
    q=load_file(os.path.join(ort,"adapter_model.safetensors"))
    for k in [k for k in q if k.endswith("lora_A.weight")]:
        z=k.replace("base_model.model.","").replace("lora_A.weight","weight"); genau.setdefault(z,[]).append((q[k.replace("lora_A","lora_B")].float()*s*f,q[k].float())); n+=1
for z,ds in genau.items(): W[z]=(W[z].float()+sum(b@x for b,x in ds)).to(torch.bfloat16)   # eine Schicht nach der anderen, damit 8 GB reichen
os.makedirs(a.aus,exist_ok=True); [shutil.copy(os.path.join(basis,x),a.aus) for x in os.listdir(basis) if x.endswith((".json",".jinja"))]; save_file(W,os.path.join(a.aus,"model.safetensors"),metadata={"format":"pt"}); print(n,"Zusätze eingefügt")

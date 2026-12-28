"""Ruft host.cpp auf. LLAMA zeigt auf den Quellbaum von llama.cpp in der Fassung aus tools/npcmodel/build.sh, HOST auf dessen gebaute Bibliotheken."""
import os,subprocess,sys
HIER=os.path.dirname(os.path.abspath(__file__)); LLAMA=os.environ.get("LLAMA","/home/claude/llm/llama.cpp"); HOST=os.environ.get("HOST","/home/claude/llm/host/bin"); PROG=os.environ.get("PROG","/tmp/ascendancy-host")
def bau():
    if not os.path.exists(PROG) or os.path.getmtime(PROG)<os.path.getmtime(os.path.join(HIER,"host.cpp")): subprocess.run(["g++","-O2","-w","-std=c++17",os.path.join(HIER,"host.cpp"),f"-I{LLAMA}/include",f"-I{LLAMA}/ggml/include",f"-L{HOST}","-lllama","-lggml","-lggml-base",f"-Wl,-rpath,{HOST}","-o",PROG],check=True)
def entwuerfe(modell,fragen,leer,temp,kerne,viele):
    """Je Frage eine Liste (Bewertung mit Frage, Bewertung ohne Frage, Text)."""
    bau(); e=b""
    def block(t): return b"".join(f"{len(s.encode())} ".encode()+s.encode()+b"\n" for s in t)
    for i,t in enumerate(fragen): l=leer[i] if leer else []; e+=f"{len(t)} {7+i}\n".encode()+block(t)+f"{len(l)}\n".encode()+block(l)
    r=subprocess.run([PROG,modell,str(temp),str(kerne),str(viele)],input=e,stdout=subprocess.PIPE,stderr=subprocess.PIPE); print(r.stderr.decode().strip(),file=sys.stderr); o=r.stdout; aus=[]
    while o:
        n,_,o=o.partition(b"\n"); z=[]
        for _ in range(int(n)): k,_,o=o.partition(b"\n"); a,b,l=k.split(); l=int(l); z.append((float(a),float(b),o[:l].decode("utf-8","replace").strip())); o=o[l+1:]
        aus.append(z)
    return aus
def antworten(modell,fragen,temp=0.,denk="",kerne=2):
    return [z[0][2] if z else "" for z in entwuerfe(modell,[t[:-1]+[t[-1]+denk.replace("\\n","\n")] for t in fragen],None,temp,kerne,1)]

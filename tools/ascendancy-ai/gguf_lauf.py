"""Ruft host.cpp auf. LLAMA zeigt auf den Quellbaum von llama.cpp in der Fassung aus tools/npcmodel/build.sh, HOST auf dessen gebaute Bibliotheken."""
import os,subprocess,sys
HIER=os.path.dirname(os.path.abspath(__file__)); LLAMA=os.environ.get("LLAMA","/home/claude/llm/llama.cpp"); HOST=os.environ.get("HOST","/home/claude/llm/host/bin"); PROG=os.environ.get("PROG","/tmp/ascendancy-host")
def bau():
    if not os.path.exists(PROG) or os.path.getmtime(PROG)<os.path.getmtime(os.path.join(HIER,"host.cpp")): subprocess.run(["g++","-O2","-std=c++17",os.path.join(HIER,"host.cpp"),f"-I{LLAMA}/include",f"-I{LLAMA}/ggml/include",f"-L{HOST}","-lllama","-lggml","-lggml-base",f"-Wl,-rpath,{HOST}","-o",PROG],check=True)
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
RICHTER=os.environ.get("RICHTER","/tmp/ascendancy-richter")
def richten(modell,gespraeche,antworten,ohne=False):
    """Wie wahrscheinlich hält ein größeres Modell jede Antwort, mit und ohne das Gesagte? Je Frage eine Liste (mit, ohne, Wortteile)."""
    q=os.path.join(HIER,"richter.cpp")
    if not os.path.exists(RICHTER) or os.path.getmtime(RICHTER)<os.path.getmtime(q): subprocess.run(["g++","-O3","-march=native","-ffast-math","-std=c++17","-Wno-deprecated-declarations",q,f"-I{LLAMA}/include",f"-I{LLAMA}/ggml/include",f"-L{HOST}","-lllama","-lggml","-lggml-base",f"-Wl,-rpath,{HOST}","-o",RICHTER],check=True)
    lage="Zwei Menschen unterhalten sich. Die Antwort ist kurz, freundlich, klar und passt genau zu dem, was gerade gesagt wurde."
    def stueck(s): b=s.encode(); return f"{len(b)} ".encode()+b+b"\n"
    def kopf(z):
        t=["<|im_start|>system\n",lage]
        for i,s in enumerate(z): t+=["<|im_end|>\n<|im_start|>"+("user" if i%2==0 else "assistant")+"\n",s]
        t.append("<|im_end|>\n<|im_start|>assistant\n"); return f"{len(t)}\n".encode()+b"".join(map(stueck,t))
    e=b"".join(b"1\n"+kopf(z)+(kopf(["…"]) if ohne else b"0\n")+f"{len(a)}\n".encode()+b"".join(map(stueck,a)) for z,a in zip(gespraeche,antworten))
    o=iter(subprocess.run([RICHTER,modell],input=e,stdout=subprocess.PIPE,check=True).stdout.decode().split("\n")); return [[tuple(float(x) for x in next(o).split()) for _ in a] for a in antworten]
LEHRER=os.environ.get("LEHRER","/tmp/ascendancy-lehrer")
def lehren(modell,vorspann,fragen,temp=.6):
    q=os.path.join(HIER,"lehrer.cpp")
    if not os.path.exists(LEHRER) or os.path.getmtime(LEHRER)<os.path.getmtime(q): subprocess.run(["g++","-O2","-std=c++17","-Wno-deprecated-declarations",q,f"-I{LLAMA}/include",f"-I{LLAMA}/ggml/include",f"-L{HOST}","-lllama","-lggml","-lggml-base",f"-Wl,-rpath,{HOST}","-o",LEHRER],check=True)
    def block(t): return f"{len(t)}\n".encode()+b"".join(f"{len(s.encode())} ".encode()+s.encode()+b"\n" for s in t)
    r=subprocess.run([LEHRER,modell,str(temp)],input=block(vorspann)+b"".join(f"{11+i}\n".encode()+block(t) for i,t in enumerate(fragen)),stdout=subprocess.PIPE); o=r.stdout; aus=[]
    while o: l,_,o=o.partition(b"\n"); l=int(l); aus.append(o[:l].decode("utf-8","replace").strip()); o=o[l+1:]
    assert len(aus)==len(fragen),(r.returncode,len(aus)); return aus

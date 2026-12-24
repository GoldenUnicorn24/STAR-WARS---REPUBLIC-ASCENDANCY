"""Ruft host.cpp auf. LLAMA zeigt auf den Quellbaum von llama.cpp in der Fassung aus tools/npcmodel/build.sh, HOST auf dessen gebaute Bibliotheken."""
import os,subprocess,sys
HIER=os.path.dirname(os.path.abspath(__file__)); LLAMA=os.environ.get("LLAMA","/home/claude/llm/llama.cpp"); HOST=os.environ.get("HOST","/home/claude/llm/host/bin"); PROG=os.environ.get("PROG","/tmp/ascendancy-host")
def bau():
    if not os.path.exists(PROG) or os.path.getmtime(PROG)<os.path.getmtime(os.path.join(HIER,"host.cpp")): subprocess.run(["g++","-O2","-std=c++17",os.path.join(HIER,"host.cpp"),f"-I{LLAMA}/include",f"-I{LLAMA}/ggml/include",f"-L{HOST}","-lllama","-lggml","-lggml-base",f"-Wl,-rpath,{HOST}","-o",PROG],check=True)
def antworten(modell,fragen,temp=0.,denk="",kerne=2):
    bau(); e=b""
    for i,t in enumerate(fragen):
        t=t[:-1]+[t[-1]+denk.replace("\\n","\n")]; e+=f"{len(t)} {7+i}\n".encode()
        for s in t: s=s.encode(); e+=f"{len(s)} ".encode()+s+b"\n"
    r=subprocess.run([PROG,modell,str(temp),str(kerne)],input=e,stdout=subprocess.PIPE,stderr=subprocess.PIPE); print(r.stderr.decode().strip(),file=sys.stderr); o=r.stdout; aus=[]
    while o: n,_,o=o.partition(b"\n"); n=int(n); aus.append(o[:n].decode("utf-8","replace").strip()); o=o[n+1:]
    return aus

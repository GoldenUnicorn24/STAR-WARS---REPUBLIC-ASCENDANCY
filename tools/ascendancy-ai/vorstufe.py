"""Vorstufe: Rede und Gegenrede aus gemeinfreien deutschen Büchern (Project Gutenberg). Aufgenommen wird ein Werk nur, wenn alle im Katalog genannten Personen,
auch Übersetzer, spätestens 1954 gestorben sind. Daraus lernt das Modell nur, wie eine Antwort auf einen Satz passt. Personen und Szenen der Bücher werden durch neutrale Angaben ersetzt oder die Stelle entfällt.
  python vorstufe.py --texte <ordner mit parquet> --katalog pg_catalog.csv --lexikon deu_sentences.tsv.bz2 --aus vorstufe.jsonl"""
import argparse,bz2,collections,csv,glob,json,random,re,sys
import pyarrow.parquet as pq
p=argparse.ArgumentParser(); [p.add_argument("--"+x,required=True) for x in("texte","katalog","lexikon","aus")]; a=p.parse_args(); csv.field_size_limit(10**9)
frei={}; grund=collections.Counter()
for z in csv.DictReader(open(a.katalog,encoding="utf-8")):
    if "de" not in z["Language"].split("; "): continue
    leute=[x for x in z["Authors"].split("; ") if x]; tod=[re.search(r"-(\d{4})\??(?: BCE)?",x) for x in leute]
    if not leute or not all(tod): grund["Lebensdaten fehlen"]+=1; continue
    if max(int(t[1]) for t in tod)>1954: grund["nach 1954 gestorben"]+=1; continue
    frei[z["Text#"]]=(z["Title"][:80],z["Authors"][:120])
print("gemeinfrei nach Katalog:",len(frei),dict(grund))
lex=collections.Counter()
for l in bz2.open(a.lexikon,"rt",encoding="utf-8"): lex.update(re.findall(r"[a-zäöüß]+",l.split("\t")[2].lower()))
lex={w for w,n in lex.items() if n>=3}
ALT=[(r"\bthu(?=[nte])","tu"),(r"\bThu(?=[nte])","Tu"),(r"\bgethan\b","getan"),(r"\bthat(?=en|est|\b)","tat"),(r"\bThat\b","Tat"),(r"\bThür","Tür"),(r"\bgiebt\b","gibt"),(r"\bgieb\b","gib"),(r"\bdaß\b","dass"),(r"\bDaß\b","Dass"),(r"\bmuß\b","muss"),(r"\bMuß\b","Muss"),(r"\bmußt","musst"),(r"\bwußt","wusst"),(r"\bgewiß\b","gewiss"),(r"\bGewiß\b","Gewiss"),(r"\blaß\b","lass"),(r"\bLaß\b","Lass"),(r"\bbißchen\b","bisschen"),(r"\bBißchen\b","Bisschen"),(r"iren\b","ieren"),(r"\bniemals\b","nie")]
RAUS=re.compile(r"\b(Majestät|Hoheit|Durchlaucht|Exzellenz|Gnaden|gnädig\w*|Euer|Ew|Gott\w*|Herrgott|Teufel\w*|Jud\w*|Neger\w*|Zigeuner\w*|Heid\w*|Ehebr\w*|Kuß|küss\w*|Kuss|Lieb\w*|lieb\w*|Geliebt\w*|geliebt\w*|heirat\w*|Heirat\w*|Weib\w*|Mord\w*|mord\w*|\w*töt\w*|tot\w*|Tod\w*|sterb\w*|umbring\w*|Blut\w*|Selbstmord\w*|erschieß\w*|erhäng\w*|Dirne\w*|Hure\w*|nackt\w*|Busen|Sklav\w*|Peitsch\w*|Satan|Christ\w*|Jesus|Kaiser\w*|Fürst\w*|Baron\w*|Prinz\w*|Mamsell|Ihro|Er|Ihr|Euch|Eure?[nmrs]?|euch|eure?[nmrs]?|ihr)\b")
ZITAT=re.compile(r"[»„“\"]([^«“”»„\"]{2,400})[«“”\"]")
def satz(t):
    t=re.sub(r"\s+"," ",t.replace("_","").replace("=","")).strip(" ,;-–—"); t=re.sub(r"\s*(?:--+|–+)\s*"," – ",t); t=re.sub(r"\s*(?:\.\s?){3,}\s*"," … ",t).strip(); t=re.sub(r"\s+"," ",re.sub(r"\s+([,.!?…])",r"\1",t)); t=re.sub(r"\b(D)(u|ir|ich|ein|eine|einen|einem|einer)\b(?<!^Du)",lambda m:m[0] if m.start()==0 or t[:m.start()].rstrip()[-1:] in ".!?…" else m[0].lower(),t)
    for x,y in ALT: t=re.sub(x,y,t)
    return t
def gut(t):
    if not 2<=len(t.split())<=30 or not t[0].isupper() or t[-1] not in ".!?" or t[-2:] in ("–.","!?","?!") or t.count("–")>1 or t.count("…")>1 or RAUS.search(t) or re.search(r"\d|[\[\]*()|<>{}@]",t): return False
    w=re.findall(r"[a-zäöüß]+",t.lower()); return len(w)>0 and sum(x in lex for x in w)>=.94*len(w)
def namen(t): return [x for x in re.findall(r"(?<![.!?…] )(?<!^)\b[A-ZÄÖÜ][a-zäöüß]+\b",t) if x.lower() not in lex]
aus=[]; buch=collections.Counter()
for d in sorted(glob.glob(a.texte+"/*.parquet")):
    for g in pq.ParquetFile(d).iter_batches(64):
        for z in g.to_pylist():
            n=re.match(r"\d+",str(z["id"]).split("/")[-1].replace("pg","")); n=n[0] if n else ""
            if n not in frei: continue
            ab=[re.sub(r"\s*\n\s*"," ",x).strip() for x in re.split(r"\n\s*\n",z["text"])]; reden=[]
            for x in ab:
                q=ZITAT.findall(x); laut=sum(map(len,q)); reden.append(satz(" ".join(q)) if q and laut>.3*len(x) else None)
            i=0
            while i<len(reden)-1:
                k=i
                while k<len(reden) and reden[k] and gut(reden[k]) and not namen(reden[k]): k+=1
                kette=reden[i:k]
                for j in range(0,len(kette)-1,3):
                    zug=kette[j:j+4]; zug=zug[:len(zug)//2*2]
                    if len(zug)>=2 and zug[-1]!=zug[-2]: aus.append((n,zug)); buch[n]+=1
                i=max(k,i+1)
r=random.Random(9); r.shuffle(aus); gesehen=set(); fertig=[]; jeb=collections.Counter()
for n,z in aus:
    s=" ".join(z).lower()
    if s in gesehen or jeb[n]>=300: continue
    gesehen.add(s); jeb[n]+=1; t=" ".join(z); sie=bool(re.search(r"(?<![.!?…] )(?<!^)\b(Sie|Ihnen|Ihre?[nmrs]?)\b",t)); du=bool(re.search(r"\b([Dd]u|[Dd]ich|[Dd]ir|[Dd]eine?[nmrs]?)\b",t))
    if sie and du: continue
    fertig.append(dict(buch=n,anrede="Sie" if sie else "du" if du else "",messages=[{"role":"system","content":"Anrede: "+("Sie" if sie else "du")+"." if sie or du else "Gespräch."}]+[{"role":"user" if i%2==0 else "assistant","content":x} for i,x in enumerate(z)]))
with open(a.aus,"w",encoding="utf-8") as o:
    for d in fertig: o.write(json.dumps(d,ensure_ascii=False)+"\n")
json.dump({n:dict(titel=frei[n][0],personen=frei[n][1],paare=c) for n,c in jeb.most_common()},open(a.aus+".quellen.json","w"),ensure_ascii=False,indent=0)
print(len(fertig),"Wortwechsel aus",len(jeb),"Büchern"); [print("  "," | ".join(m["content"] for m in d["messages"])) for d in fertig[:40]]

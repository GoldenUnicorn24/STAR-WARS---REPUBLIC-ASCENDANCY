"""Schreibt die Vergleichsdateien für OwnModelV132Test: dieselben Angaben und dieselben Sätze, einmal durch Python und einmal durch das Spiel."""
import json,random,os
import datensatz as d,leben,schleuse
Z=os.path.join(d.HIER,"..","..","core","simulation","src","test","resources","ascendancy-ai"); r=random.Random(8)
F=["name","dienst","wesen","ort","gerade","stimmung","mag","vorhaben","erinnerung","alter","heimat"]+list(leben.FELDER)+["zeit"]
def gegen(k): return ", ".join(x for x in (k.get("gname"),k.get("grang")) if x)+f"; {k['verh']}"
def spalten(k): return [str(k.get(f,"")) for f in F]+[gegen(k),"Sie" if k["sie"] else "du"]
with open(os.path.join(Z,"kontext.tsv"),"w",encoding="utf-8") as o:
    for i in range(30):
        k=d.person(r)
        for f in r.sample(["gerade","stimmung","mag","familie","essen","angst","zeit"],r.choice((0,0,2))): k.pop(f,None)
        o.write("\t".join(spalten(k)+[d.system(k)])+"\n")
schlecht=["Ich werde dir die Truppen schicken.","Die Flotte liegt bereit.","Dafür bezahle ich dir einen Kaffee.","Ich bin eine KI.","I like you and the rain.","Das kostet 50 Credits.","Du bist mein Schatz.","Ja.","Nein.","Regen, Regen, Regen, Regen, Regen, Regen, Regen, Regen.","Das ist gut. Das ist gut.","Schau auf www.beispiel.de nach.","Ich komme sofort zu dir.","Ich komme gut zurecht, danke.","Mit etwas Süßem geht alles leichter.","Das ist lieb von dir.","Ich verlege ständig meine Sachen.","Ich verlege die Leute noch heute.","Los, sag schon. Was ist los?","Eins. Zwei. Drei. Vier.","Ich bin noch lange nicht fertig, weil"]
with open(os.path.join(Z,"schleuse.tsv"),"w",encoding="utf-8") as o:
    def eins(k,q,t): o.write("\t".join(spalten(k)+[q,t,schleuse.annehmen(t,k["name"],k["sie"],q,(),d.system(k)) or "-"])+"\n")
    for t in schlecht:
        for sie in (False,True): eins(d.person(r,sie=sie),"Wie war dein Tag?",t)
    z=[json.loads(l) for l in open(os.path.join(d.HIER,"daten","fertig","train.jsonl"),encoding="utf-8")]
    for e in r.sample(z,90):
        k=dict(e["context"]); i=r.randrange(1,len(e["messages"])-1,2)
        if r.random()<.3: k["sie"]=not k["sie"]
        eins(k,e["messages"][i]["content"],e["messages"][i+1]["content"]); eins(d.person(r,sie=k["sie"]),e["messages"][i]["content"],e["messages"][i+1]["content"])

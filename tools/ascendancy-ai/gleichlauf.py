"""Schreibt die Vergleichsdateien für OwnModelV131Test: dieselben Angaben und dieselben Sätze, einmal durch Python und einmal durch das Spiel."""
import json,random,os
import datensatz as d,schleuse,muster
Z=os.path.join(d.HIER,"..","..","core","simulation","src","test","resources","ascendancy-ai"); r=random.Random(8)
with open(os.path.join(Z,"kontext.tsv"),"w",encoding="utf-8") as o:
    for i in range(30):
        k=d.person(r); k.update(gerade=r.choice(d.GERADE+["ist im Übungssaal",""]),stimmung=r.choice(["ausgeglichen, nichts Besonderes","erschöpft, zu viel Dienst, zu wenig Schlaf",""]),mag=", ".join(r.sample(d.INTERESSEN,3)) if r.random()<.7 else "",vorhaben=r.choice(["ein Instrument lernen",""]),erinnerung=r.choice(["zuletzt gemeinsam: ein Ausflug",""]))
        o.write("\t".join([k["name"],k["dienst"],k["wesen"],k["ort"],k["gerade"],k["stimmung"],k["mag"],k["vorhaben"],k["erinnerung"],"Sie" if k["sie"] else "du",d.system(k)])+"\n")
schlecht=["Ich werde die Truppen schicken.","Die Flotte liegt bereit.","Dafür bezahle ich dir einen Kaffee.","Ich bin eine KI.","I like you and the rain.","Das kostet 50 Credits.","Du bist mein Schatz.","Ja.","Nein.","Regen, Regen, Regen.","Das ist gut. Das ist gut.","Schau auf www.beispiel.de nach.","Er sagte: „Komm her.","Ich verspreche dir alles.","Wir greifen sie an.","Der Auftrag ist erledigt.","Kritzeln macht mir Spaß.","Schick! Die Jacke steht dir gut.","Um drei Uhr nachts ist es still.","Das {Fehler} ist kaputt."]
z=[json.loads(l) for l in open(os.path.join(d.HIER,"daten","fertig","train.jsonl"),encoding="utf-8")]
with open(os.path.join(Z,"schleuse.tsv"),"w",encoding="utf-8") as o:
    for t in schlecht:
        for sie in(False,True): o.write("\t".join(["Oren Dar","Sie" if sie else "du","Wie war dein Tag?",t,schleuse.annehmen(t,"Oren Dar",sie,"Wie war dein Tag?") or "-"])+"\n")
    for e in r.sample(z,80):
        sie=r.random()<.5; a=e["messages"][-1]["content"]; q=e["messages"][-2]["content"]; o.write("\t".join([e["context"]["name"],"Sie" if sie else "du",q,a,schleuse.annehmen(a,e["context"]["name"],sie,q) or "-"])+"\n")

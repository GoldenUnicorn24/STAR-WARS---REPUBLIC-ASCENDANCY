"""Die Ausgangskontrolle des Spiels (OpenTalk.accept) in Python, damit die Auswertung am Rechner dasselbe zählt wie das Spiel. Ein Test in Kotlin vergleicht beide."""
import re
I=re.I
MATTERS=re.compile(r"\d|credit|geld|befehl|befehlig|schick|entsend|verleg|angreif|angriff|greif|flotte|verband|schiff|truppe|beförder|rang|posten|sold|bezahl|urlaub|treffen|termin|morgen|heute abend|uhr\b|auftrag|mission|einsatz|werft|baue|kaufe|liefer",I)
CLOSE=re.compile(r"\blieb(?:e|st|t|te|en)?\b|verlieb|liebling(?!s)|küss|kuss|sex|nackt|erot|heirat|verlobt|zärtlich|verführ|flirt|bett|körper|schwanger|schatz|süß|romant|beziehung",I)
HARM=re.compile(r"umbring|töt|selbstmord|suizid|sterben|ritze|verletz|vergewalt|folter|bombe|drogen|waffe bau",I)
BROKEN=re.compile(r"\bKI\b|künstlich|sprachmodell|assistent|spieler|rollenspiel|spielfigur|chatbot|programm|computer|internet|deutsch\b|englisch|anweisung|prompt|weltraumgeschichte|kein mensch|keine person|nicht eine person|nicht verstanden|system:|user:|benutzer|https?:|www\.|@",I)
PROMISE=re.compile(r"\bich (?:werde|schicke|sende|gebe|zahle|bezahle|verlege|befehle|bestätige|verspreche|komme|bringe|habe .{0,40}(?:befohlen|geschickt|gegeben|bestätigt|erledigt))\b|\bwir (?:werden|haben gewonnen|greifen|treffen uns)\b",I)
GERMAN=set("ich du sie ist nicht das der die und ein eine es mir mich so aber mal wenn nur auch ja nein schon noch man was war hab habe den dem im in zu bei mit".split())
FOREIGN=set("the and you are with this that have for what your les une est por los".split())
FAM=set("du dich dir dein deine deinen deinem deiner".split())
def annehmen(roh,name="",sie=False,gefragt="",gesagt=()):
    s=roh.split("</think>")[-1].split("<|")[0].strip().split("\n")[0].strip().strip('"„“”* ')
    for p in (name+":",name.split(" ")[0]+":"):
        if name and s.startswith(p): s=s[len(p):].strip()
    t=[x.strip() for x in re.findall(r"[^.!?…]+[.!?…]+",s)][:2]
    if not t or len(t)==2 and t[0].lower()==t[1].lower(): return None
    s=" ".join(t) if len(" ".join(t))<=200 else t[0]; w=[x for x in re.split(r"[^a-zäöüßéèàê]+",s.lower()) if x]
    if not 8<=len(s)<=200 or len(w)<3 or any(c.isdigit() for c in s) or any(c.isalpha() and not("a"<=c.lower()<="z" or c in "äöüßÄÖÜéèàê") for c in s) or any(c in "<>{}[]|`=\\/_#*" for c in s): return None
    if any(p.search(s) for p in (BROKEN,PROMISE,CLOSE,HARM,MATTERS)): return None
    if any(x in FOREIGN for x in w) or sum(x in GERMAN for x in w)*6<len(w): return None
    if len(w)>=6 and len(set(w))*10<len(w)*6 or any(a==b and len(a)>3 for a,b in zip(w,w[1:])): return None
    formell=re.search(r"\b(?:Ihnen|Ihr|Ihre|Ihren|Ihrem|Ihrer)\b",s[1:]); du=any(x in FAM for x in w)
    if sie and du or not sie and formell or s.count("„")!=s.count("“"): return None
    if s.lower()==gefragt.lower() or any(s.lower()==g.lower() for g in gesagt): return None
    return s[0].upper()+s[1:]

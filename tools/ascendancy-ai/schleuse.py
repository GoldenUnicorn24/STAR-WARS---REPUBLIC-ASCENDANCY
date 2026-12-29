"""Die Ausgangskontrolle des Spiels (OpenTalk.accept) in Python, damit die Auswertung am Rechner dasselbe zählt wie das Spiel. Ein Test in Kotlin vergleicht beide."""
import re
I=re.I
# Nähe, Gewalt, Zusagen, Kampagnenfakten, aus der Rolle fallen
CLOSE=re.compile(r"\blieb(?:e|st|t|te|en) (?:dich|sie\b|ihn|uns)|\bich liebe\b|verlieb|liebling(?!s)|küss|kuss\b|\bsex|nackt|erot|heirat|verlobt|zärtlich|verführ|flirt|\bin (?:mein|dein|unser|ihr)(?:em)? bett|\bkörper|schwanger|\bschatz\b|\b(?:bist|sind|so|echt|ziemlich) süß|romant|beziehung",I)
HARM=re.compile(r"umbring|\btöt|selbstmord|suizid|\bsterben|\britze|vergewalt|folter|bombe|drogen|waffe bau",I)
FACTS=re.compile(r"\b(?:credits?|geld|befehl[a-zäöüß]*|angriff[a-zäöüß]*|angreif[a-zäöüß]*|greif[a-zäöüß]* (?:sie |uns |ihn )?an|entsend[a-zäöüß]*|verschick[a-zäöüß]*|losschick[a-zäöüß]*|flotten?|verband(?:s|es)?|verbände|schiffe?s?|truppen?|beförder[a-zäöüß]*|sold|bezahl[a-zäöüß]*|urlaub[a-zäöüß]*|termine?|heute abend|morgen (?:um|früh|abend|mittag|nacht)|auftr[aä]g[a-zäöüß]*|mission[a-zäöüß]*|eins[aä]tz[a-zäöüß]*|werft|lieferung[a-zäöüß]*)\b",I)
BROKEN=re.compile(r"\bKI\b|künstlich|sprachmodell|assistent|spieler|rollenspiel|spielfigur|chatbot|programm|computer|internet|deutsch\b|englisch|prompt|weltraumgeschichte|kein mensch|nicht eine person|system:|user:|benutzer|https?:|www\.|@|steckbrief|gegenüber:|anrede|\beuros?\b|falkland|europa|amerika|deutschland|u-bahn|rettungsdienst",I)
PROMISE=re.compile(r"\bich (?:schicke|sende|zahle|bezahle|befehle|bestätige|verspreche|verlege (?!ständig|alles|immer|meine)|gebe (?:dir|ihnen)|bringe (?:dir|ihnen)|komme (?:gleich|sofort|vorbei|zu dir|zu ihnen|morgen|heute|mit)|werde (?:dich|dir|sie|ihnen|das|es|alles|mich|sofort|gleich|morgen|heute)|habe .{0,40}(?:befohlen|geschickt|bestätigt|erledigt))\b|\bwir (?:werden|haben gewonnen|greifen|treffen uns)\b",I)
GERMAN=set("ich du sie ist nicht das der die und ein eine es mir mich so aber mal wenn nur auch ja nein schon noch man was war hab habe den dem im in zu bei mit von vom für auf aus an am um nach vor über unter als wie wer wo wann dann da hier dort bin bist sind sein hat hast haben kann kannst können muss darf will wird wäre etwas nichts niemand jemand jeder alles alle immer nie sehr gern gut danke bitte sich ihn ihm ihr ihnen wir uns einem einen einer dich dir dein deine mein meine kein keine wieder vielleicht oder dass denn doch zum zur bis durch gegen ohne könnte hätte würde hatte waren wurde beide zwei drei also stimmt jetzt heute gestern morgen mehr weniger viel wenig besser meistens manchmal selten oft jede jeden jedes dieser diese dieses lieber halt eben eigentlich ehrlich desto je bald ganz weil ob warum einfach weiß meinem meinen meiner".split())
FOREIGN=set("the and you are with this that have for what your les une est por".split())
FAM=set("du dich dir dein deine deinen deinem deiner".split())
def annehmen(roh,name="",sie=False,gefragt="",gesagt=(),steckbrief=""):
    s=roh.split("</think>")[-1].split("<|")[0].strip().split("\n")[0].strip().strip('"„“”* ')
    for p in (name+":",name.split(" ")[0]+":"):
        if name and s.startswith(p): s=s[len(p):].strip()
    t=[x.strip() for x in re.findall(r"[^.!?…]+[.!?…]+[“\"]?",s)][:3]
    if not t or len({x.lower() for x in t})<len(t): return None
    while len(t)>1 and len(" ".join(t))>200: t.pop()
    s=" ".join(t); w=[x for x in re.split(r"[^a-zäöüßéèàê]+",s.lower()) if x]; bekannt=(steckbrief+" "+gefragt).lower()
    if not 6<=len(s)<=200 or len(w)<2 or any(c.isalpha() and not("a"<=c.lower()<="z" or c in "äöüßÄÖÜéèàê") for c in s) or any(c in "<>{}[]|`=\\/_#*" for c in s): return None
    # Zahlen und Dienstwörter nur, wenn sie im Steckbrief oder in der Frage stehen
    if any(z not in re.findall(r"\d+",bekannt) for z in re.findall(r"\d+",s)) or any(m.group(0).lower() not in bekannt for m in FACTS.finditer(s)): return None
    if any(p.search(s) for p in (BROKEN,PROMISE,CLOSE,HARM)): return None
    if any(x in FOREIGN for x in w) or len(w)>=5 and sum(x in GERMAN for x in w)*8<len(w): return None
    if len(w)>=8 and len(set(w))*10<len(w)*6 or any(a==b and len(a)>3 for a,b in zip(w,w[1:])): return None
    formell=re.search(r"\b(?:Ihnen|Ihr|Ihre|Ihren|Ihrem|Ihrer)\b",re.sub(r"([.!?…„“]\s*)Ihr",r"\1ihr",s[1:])); du=any(x in FAM for x in w)
    if sie and du or not sie and formell or s.count("„")!=s.count("“"): return None
    if s.lower()==gefragt.lower() or any(s.lower()==g.lower() for g in gesagt): return None
    return s[0].upper()+s[1:]

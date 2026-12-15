#!/usr/bin/env python3
"""
Exports the single-source-of-truth 22 VSY Galaxy Demographics catalog from
core/model/src/main/kotlin/ascendancy/model/GalaxyDemographics.kt into:
  1. app/src/main/assets/data/galaxy_demographics.json (offline machine-readable catalog)
  2. docs/GALAXY_DEMOGRAPHICS.md (complete human-readable reference & audit document)
"""

from __future__ import annotations

import json
import re
from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "core/model/src/main/kotlin/ascendancy/model/GalaxyDemographics.kt"
JSON_OUT = ROOT / "app/src/main/assets/data/galaxy_demographics.json"
DOC_OUT = ROOT / "docs/GALAXY_DEMOGRAPHICS.md"

CONSTS = {
    "TSD": 1_000,
    "MIO": 1_000_000,
    "MRD": 1_000_000_000,
    "BIO": 1_000_000_000_000,
}

CONTINUITY_LABELS = {
    "CANON": "Kanon",
    "LEGENDS": "Legends",
    "SCENARIO_ESTIMATE": "Szenarioschätzung",
    "UNKNOWN": "Unbekannt",
}

CONFIDENCE_LABELS = {
    "HIGH": "Hoch",
    "MEDIUM": "Mittel",
    "ESTIMATE": "Schätzung",
    "UNKNOWN": "Unbekannt",
}


def eval_pop(expr: str) -> int | None:
    expr = expr.strip()
    if expr == "null":
        return None
    cleaned = expr.replace("_", "").replace("L", "")
    for name, val in CONSTS.items():
        cleaned = re.sub(rf"\b{name}\b", str(val), cleaned)
    return int(eval(cleaned, {"__builtins__": {}}, {}))


def format_exact(pop: int | None) -> str:
    if pop is None:
        return "Unbekannt"
    if pop == 0:
        return "0 (Unbewohnt)"
    s = str(pop)
    parts = []
    while len(s) > 3:
        parts.append(s[-3:])
        s = s[:-3]
    parts.append(s)
    return ".".join(reversed(parts))


def format_compact(pop: int | None) -> str:
    if pop is None:
        return "Unbekannt"
    if pop <= 0:
        return "Unbewohnt"
    for unit, label in [
        (1_000_000_000_000, "Bio."),
        (1_000_000_000, "Mrd."),
        (1_000_000, "Mio."),
        (1_000, "Tsd."),
    ]:
        if pop >= unit:
            whole = pop // unit
            tenth = ((pop % unit) * 10) // unit
            num = f"{whole}" if tenth == 0 else f"{whole},{tenth}"
            return f"{num} {label}"
    return format_exact(pop)


def parse_entries() -> list[dict]:
    text = SRC.read_text(encoding="utf-8")
    body_start = text.index("val bodies: List<DemographicEntry> = listOf(")
    body_end = text.index("val byBodyId:", body_start)
    block = text[body_start:body_end]

    entries: list[dict] = []
    pos = 0
    while True:
        m = re.search(r"\bentry\s*\(", block[pos:])
        if not m:
            break
        start = pos + m.end()
        depth = 1
        i = start
        in_str = False
        esc = False
        while i < len(block) and depth > 0:
            ch = block[i]
            if in_str:
                if esc:
                    esc = False
                elif ch == "\\":
                    esc = True
                elif ch == '"':
                    in_str = False
            else:
                if ch == '"':
                    in_str = True
                elif ch == "(":
                    depth += 1
                elif ch == ")":
                    depth -= 1
            i += 1
        raw_args = block[start : i - 1]
        pos = i

        # Split top-level comma-separated arguments
        args: list[str] = []
        cur: list[str] = []
        in_str = False
        esc = False
        for ch in raw_args:
            if in_str:
                cur.append(ch)
                if esc:
                    esc = False
                elif ch == "\\":
                    esc = True
                elif ch == '"':
                    in_str = False
            else:
                if ch == '"':
                    in_str = True
                    cur.append(ch)
                elif ch == ",":
                    args.append("".join(cur).strip())
                    cur = []
                else:
                    cur.append(ch)
        if "".join(cur).strip():
            args.append("".join(cur).strip())

        pos_args: list[str] = []
        kw_args: dict[str, str] = {}
        for a in args:
            km = re.match(r"^([a-zA-Z_][a-zA-Z0-9_]*)\s*=\s*(.+)$", a, re.S)
            if km:
                kw_args[km.group(1)] = km.group(2).strip()
            else:
                pos_args.append(a)

        def unquote(v: str) -> str:
            v = v.strip()
            assert v.startswith('"') and v.endswith('"'), f"Expected string literal: {v}"
            return json.loads(v)

        slug = unquote(pos_args[0])
        name = unquote(pos_args[1])
        pop = eval_pop(pos_args[2])
        ind_pct = int(pos_args[3])
        srv_pct = int(pos_args[4])
        scope = unquote(pos_args[5])
        continuity = pos_args[6].split(".")[-1].strip()
        source = unquote(pos_args[7])
        confidence = pos_args[8].split(".")[-1].strip()
        note = unquote(pos_args[9])
        body_id = unquote(kw_args["bodyId"]) if "bodyId" in kw_args else f"body.{slug}"
        system_id = unquote(kw_args["systemId"]) if "systemId" in kw_args else f"system.{slug}"

        entries.append(
            {
                "id": body_id,
                "systemId": system_id,
                "name": name,
                "population": pop,
                "unit": "Einwohner",
                "industrialSharePct": ind_pct,
                "serviceSharePct": srv_pct,
                "inhabited": (pop is not None and pop > 0),
                "scope": scope,
                "era": "22 VSY",
                "continuity": continuity,
                "continuityLabel": CONTINUITY_LABELS[continuity],
                "source": source,
                "confidence": confidence,
                "confidenceLabel": CONFIDENCE_LABELS[confidence],
                "note": note,
            }
        )
    return entries


def main() -> None:
    entries = parse_entries()
    systems_map: dict[str, list[dict]] = defaultdict(list)
    for e in entries:
        systems_map[e["systemId"]].append(e)

    system_summaries = []
    for sys_id, items in systems_map.items():
        all_unknown = all(i["population"] is None for i in items)
        total = None if all_unknown else sum(i["population"] or 0 for i in items)
        system_summaries.append(
            {
                "systemId": sys_id,
                "totalPopulation": total,
                "known": not all_unknown,
                "compact": format_compact(total),
                "exact": format_exact(total),
                "bodies": [i["id"] for i in items],
            }
        )

    payload = {
        "schema": 1,
        "catalogVersion": 1,
        "era": "22 VSY",
        "systemCount": len(systems_map),
        "bodyEntryCount": len(entries),
        "rules": {
            "starsAlwaysUninhabited": True,
            "gasGiantsSeparatedFromMoons": True,
            "unknownNotDisguisedAsZero": True,
            "int64Safe": True,
            "decoupledFromEconomicAndCombatBalance": True,
        },
        "systems": system_summaries,
        "bodies": entries,
    }
    JSON_OUT.parent.mkdir(parents=True, exist_ok=True)
    JSON_OUT.write_text(json.dumps(payload, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    known_total = sum(s["totalPopulation"] or 0 for s in system_summaries)
    lines = [
        "# GALAXY DEMOGRAPHICS — 22 VSY Demografie- & Lore-Katalog (V0.3.2)",
        "",
        "Vollständiger, offline verfügbarer Demografiekatalog für alle **71 Sternensysteme** und sämtliche katalogisierten Planeten, Monde, Gasriesen, Asteroidenkolonien und Stationen in **STAR WARS – REPUBLIC: ASCENDANCY** (Startzeitpunkt **22 VSY**).",
        "",
        "- **Maschinenlesbarer Offline-Katalog:** `app/src/main/assets/data/galaxy_demographics.json`",
        "- **Laufzeit-Quelle:** `core/model/src/main/kotlin/ascendancy/model/GalaxyDemographics.kt`",
        f"- **Abgedeckte Sternensysteme:** {len(systems_map)} / 71",
        f"- **Katalogisierte Nicht-Stern-Himmelskörper:** {len(entries)} (zuzüglich 69 unbewohnter Primärsterne = 145 Himmelskörper gesamt)",
        f"- **Bekannte Gesamtbevölkerung (71 Systeme, 64-Bit-Summe):** {format_compact(known_total)} ({format_exact(known_total)} Einwohner)",
        "",
        "## Methodik & Datenregeln",
        "",
        "1. **Keine pauschale Formel:** Die alte V0.2/V0.3.1-Formel `strategicValue * 240_000L` wurde vollständig entfernt. Strategische Bedeutung ist kein Maß für Bevölkerungszahlen.",
        "2. **64-Bit-Ganzzahlen (`Long`) durchgängig:** Alle Bestände, Summen (`Math.addExact`), Serialisierungen und Anzeigen arbeiten überlaufgesichert in 64 Bit (`Bio.`, `Mrd.`, `Mio.`, `Tsd.` sowie exakte Punktgruppierung in Detailakten).",
        "3. **Keine Doppelzählung:** Systembevölkerungen sind exakt die Summe ihrer katalogisierten bewohnten Körper. Gasriesen (**Yavin**, **Endor**) besitzen `0` Einwohner; ihre bewohnten Monde (**Yavin 4**, **Waldmond von Endor**) sind separat erfasst. **Nal Hutta** (`7 Mrd.`) und **Nar Shaddaa** (`85 Mrd.`) addieren sich exakt zu `92 Mrd.` für das System.",
        "4. **Sterne & unbewohnte Welten:** Primärsterne (`BodyKind.STAR`) sind ausnahmslos unbewohnt (`0`). Unbewohnte Welten wie **Ilum**, **Hoth** oder **Atollon** tragen `0 (Unbewohnt)`.",
        "5. **Unbekannt ≠ 0:** Welten ohne verlässliche 22-VSY-Angabe (insbesondere **Tython**) verwenden explizit `population = null` / `known = false` und werden als **Unbekannt** ausgewiesen — niemals still als `0` getarnt.",
        "6. **Quellenhierarchie & Kontinuität:** Jede Welt kennzeichnet explizit `Kanon`, `Legends`, `Szenarioschätzung` oder `Unbekannt` samt Bezugszeitraum `22 VSY`. Coruscant verwendet den dokumentierten Legends-Referenzwert von **1.000.000.000.000 (1 Bio.)** Einwohnern (Referenzen: `starwars.com/news/star-wars-inside-intel-coruscant`, *The Essential Atlas*, `Wookieepedia Coruscant/Legends`).",
        "7. **Entkopplung von Spielbalance:** Die Bevölkerungszahlen steuern NICHT automatisch Steuern, Werftausstoß, Rekrutierung oder Kampfstärke; Produktionskapazität und strategischer Wert bleiben getrennt modelliert.",
        "8. **Idempotente Save-Migration (Format 1–5 → 6):** Beim Laden älterer Spielstände wird einmalig eine Sicherung erstellt (`SaveKind.BACKUP`) und `GalaxyDemographics.normalizeWorld` aktualisiert die alten Platzhalterwerte sowie die Körper `body.roche-asteroids` und `body.polis-massa-station`, ohne Credits, Legierung, Treibstoff, Gebietskontrolle, Flotten oder Karriere zu verändern.",
        "",
        "## Sonderfälle & Mehrfachkörper-Systeme",
        "",
        "| System | Körper | Bevölkerung | Hinweis |",
        "| --- | --- | ---: | --- |",
        "| Coruscant (`system.coruscant`) | Coruscant (`body.coruscant`) | 1 Bio. (`1.000.000.000.000`) | Legends-Referenzwert (Ökumenopolis, 22 VSY) |",
        "| Nal Hutta (`system.nal-hutta`) | Nal Hutta + Nar Shaddaa | 92 Mrd. (`7 Mrd. + 85 Mrd.`) | Mondstadt Nar Shaddaa separat geführt, Systemsumme ohne Doppelzählung |",
        "| Yavin (`system.yavin`) | Yavin (Gasriese) + Yavin 4 (Mond) | Unbewohnt (`0 + 0`) | 22 VSY: Gasriese unbewohnt; Mond Yavin 4 mit Massassi-Ruinen ohne Zivilbevölkerung |",
        "| Endor (`system.endor`) | Endor (Gasriese) + Waldmond | 30 Mio. (`0 + 30 Mio.`) | Gasriese `0`; gesamte Systembevölkerung liegt auf dem Waldmond |",
        "| Naboo (`system.naboo`) | Naboo + Rori | 4,5005 Mrd. (`4,5 Mrd. + 500 Tsd.`) | Mond Rori separat erfasst |",
        "| Mandalore (`system.mandalore`) | Mandalore + Concordia | 4,4 Mio. (`4 Mio. + 400 Tsd.`) | Mond Concordia (22 VSY Bergbau/Siedlungen) separat erfasst |",
        "| Roche (`system.roche`) | Roche-Asteroiden (`ASTEROID_BELT`) | 12 Mio. | Verpine-Asteroidenkolonie statt Standardplanet |",
        "| Polis Massa (`system.polis-massa`) | Polis-Massa-Station (`STATION`) | 35 Tsd. | Medizinische Asteroidenstation statt Standardplanet |",
        "| Bespin (`system.bespin`) | Bespin (Wolkenstädte) | 6 Mio. | Gasriese mit schwebenden Siedlungen (Wolkenstadt u. a.) |",
        "| Tython (`system.tython`) | Tython | **Unbekannt** (`null`) | 22 VSY nicht gesichert gezählt; explizit als unbekannt markiert |",
        "| Ilum / Hoth / Atollon | Hauptplaneten | Unbewohnt (`0`) | 22 VSY ohne dauerhafte Zivilbevölkerung |",
        "",
        "## Vollständiger Katalog (alle 71 Systeme & 76 Nicht-Stern-Körper)",
        "",
        "| ID | System | Name | Bevölkerung (kompakt) | Exakt | Scope | Kontinuität | Sicherheit | Quelle | Anmerkung |",
        "| --- | --- | --- | ---: | ---: | --- | --- | --- | --- | --- |",
    ]

    for e in entries:
        pop = e["population"]
        lines.append(
            f"| `{e['id']}` | `{e['systemId']}` | {e['name']} | {format_compact(pop)} | {format_exact(pop)} | {e['scope']} | {e['continuityLabel']} | {e['confidenceLabel']} | {e['source']} | {e['note']} |"
        )

    DOC_OUT.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(f"Exported {len(systems_map)} systems and {len(entries)} body entries -> {JSON_OUT.name} & {DOC_OUT.name}")


if __name__ == "__main__":
    main()

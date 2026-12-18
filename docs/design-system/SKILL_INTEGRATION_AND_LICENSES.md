# Design-Skill-Integration, Kompatibilität & Lizenznachweis

Stand: 2026-12-18

Für die Einrichtung des dauerhaften RepublicOS-7-Designsystems wurden beide beauftragten Open-Source-Design-Skills geprüft, lokal geklont (`/workspace/design-skills-ref/`, außerhalb des Git-Repositories) und direkt auf das Kotlin/Jetpack-Compose-Projekt angewendet.

---

## 1. Geprüfte Repositories & Lizenzen

| Repository | Lizenz | Kompatibilität mit Android / Jetpack Compose | Installationsoptionen | Tatsächliche Nutzung in ASCENDANCY |
| --- | --- | --- | --- | --- |
| `https://github.com/nextlevelbuilder/ui-ux-pro-max-skill` | **MIT License** (Copyright © 2024 Next Level Builder) | **Teilweise / Hoch über Stack-CSV:** Ursprünglich Multi-Plattform (stark Web-lastig), enthält aber dedizierte `data/stacks/jetpack-compose.csv` (54 Regeln, Stand Compose 1.11.4), `ux-guidelines.csv`, `motion.csv`, `typography.csv` und `scripts/search.py`. | CLI (`uipro init --ai ...`) oder direkte Nutzung von `SKILL.md`, CSV-Referenzdaten und `scripts/search.py`. | **Direktnutzung** von `scripts/search.py` (`--design-system` + `--stack jetpack-compose`) und `data/stacks/jetpack-compose.csv`. **Bewusst abgelehnt:** Generische Cyan-Neon-HUD-Palette (`#00FFFF` / `#7B61FF`) — widerspricht RepublicOS 7 & `AGENTS.md §2`. |
| `https://github.com/noumanzindani/mobile-app-uiux-pro-max-skill` | **Apache License 2.0** (Copyright © 2026 Nouman Zindani, siehe `NOTICE`) | **Sehr hoch (Native Mobile + Jetpack Compose):** Speziell für Mobile-Apps entwickelt, mit eigenem `frameworks/jetpack-compose/`-Pack (`_index.md`, `tokens.md`, `states.md`, `components.md`, `adaptive.md`), `design-system/`-Spezifikationen und **6 ausführbaren Python-Validatoren** (`quality-checks/validators/run_all.py`). | Claude Agent Skill (`SKILL.md` Router) oder direkte Nutzung der Referenzdateien und Python-Validatoren. | **Direktnutzung** von `SKILL.md` (15-Punkte-Vorabprotokoll), `frameworks/jetpack-compose/` und **vollständiger Ausführung** aller 6 Validatoren (`token_lint`, `contrast_check`, `target_size_lint`, `state_coverage`, `dynamic_type_check`, `rtl_check`) auf `core/designsystem` und `app/src/main/kotlin/ascendancy/app/ui`. |

---

## 2. Warum keine native Skill-Installation im Repository?

- Beide Repositories sind als Agent-spezifische Skills (`.claude/skills/` bzw. CLI-Installer) konzipiert.
- Dieses Repository wird dauerhaft von **vier verschiedenen Agenten-Ökosystemen** bearbeitet: **Codex, Claude, Grok und Antigravity**.
- Eine rein Claude-spezifische Installation unter `.claude/` wäre für Codex, Grok und Antigravity unsichtbar oder nur teilweise kompatibel.
- Stattdessen wurden die relevanten Jetpack-Compose-Regeln, WCAG-2.2-Kontrastprüfungen, Token-Disziplin und Anti-Patterns **projektspezifisch in `docs/design-system/` destilliert** und in `AGENTS.md §10` verbindlich verankert. Kein fremder Quellcode wurde ungeprüft in die Android-App kopiert.

---

## 3. Konkret ausgeführte Werkzeuge & geladene Referenzdaten

1. **`nextlevelbuilder/ui-ux-pro-max-skill` (MIT):**
   - `src/ui-ux-pro-max/data/stacks/jetpack-compose.csv` (54 Jetpack-Compose-Best-Practices: reine UI-Composables, State-Hoisting, `rememberSaveable`, `derivedStateOf`, `LaunchedEffect`-Keys, Accessibility & Performance)
   - `src/ui-ux-pro-max/scripts/search.py "dark sci-fi grand strategy command interface mobile dashboard" --design-system -p "Republic Ascendancy"` — Ergebnis geprüft: Reduced-Motion- und Mobile-Fallback-Hinweise übernommen; generische Neon-Cyan-Palette (`#00FFFF`) bewusst verworfen.
   - `src/ui-ux-pro-max/scripts/search.py "navigation performance state typography accessibility" --stack jetpack-compose -n 10`
2. **`noumanzindani/mobile-app-uiux-pro-max-skill` (Apache-2.0):**
   - `SKILL.md` (Pre-Generation Protocol)
   - `frameworks/jetpack-compose/_index.md` & `frameworks/jetpack-compose/tokens.md`
   - `quality-checks/validators/run_all.py` ausgeführt auf `core/designsystem/src/main/kotlin` und `app/src/main/kotlin/ascendancy/app/ui`:
     - `contrast_check.py` (zusätzlich mit eigener exakter WCAG-2.2-Matrix über alle 55 RepublicOS-7-Farbpaare verifiziert → deckte `Subtle #8493AA` auf `Elevated #233247 = 4,16:1` auf)
     - `token_lint.py` (Baseline: 215 Treffer — 124 `SPC-TOK`, 91 `COL-TOK`)
     - `target_size_lint.py` (Baseline: PASS)
     - `dynamic_type_check.py` (Baseline: 7 Treffer — 3 echte `TYP-MIN` unter `12.sp`, 4 `A11Y-DYN`-Regex-Hinweise auf `Stage(height = ...)`, die intern bereits `heightIn(min = ...)` nutzen)
     - `state_coverage.py` (Baseline: 66 Heuristik-Hinweise; für Offline-Einzelspieler-Simulation eingeordnet)
     - `rtl_check.py` (Baseline: PASS)

---

## 4. Lizenz- und Attributionshinweise

- **`ui-ux-pro-max-skill`:** MIT License — Copyright (c) 2024 Next Level Builder. Es wurden nur Prinzipien und Audit-Erkenntnisse abgeleitet; keine Dateien des Skill-Repos werden in die APK gebündelt.
- **`mobile-app-uiux-pro-max-skill`:** Apache License 2.0 — Copyright 2026 Nouman Zindani. Gemäß `NOTICE` synthetisiert das Skill öffentlich zugängliche Standards (Material Design 3, Apple HIG, WCAG 2.2, W3C DTCG). Es wurden Validatoren ausgeführt und Regeln projektspezifisch in eigener Formulierung übertragen; keine Dateien des Skill-Repos werden in die APK gebündelt.
- **Fira Sans:** SIL Open Font License 1.1 (`app/src/main/assets/licenses/FiraSans-OFL.txt`).

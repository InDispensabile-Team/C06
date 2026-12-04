# Monitoraggio Incrementale Code Coverage (JaCoCo & SonarQube Cloud)

Questo documento traccia l'evoluzione della copertura del codice e dei test (**Category Partition**, **Mockito**, **H2 ACID Integration**) ad ogni milestone del progetto **InDispensabile (C06)**.

## Come aggiornare questa tabella (ad ogni PR chiusa su `develop`)
1. Eseguire `./mvnw test` (o `.\mvnw.cmd test`).
2. Aprire `target/site/jacoco/index.html` (oppure leggere la riga totale di `target/site/jacoco/jacoco.csv`).
3. Registrare **Instruction Coverage %**, **Branch Coverage %**, **N° Test totali** e lo stato del **SonarQube Quality Gate**.

## Storico Avanzamento Coverage

| Milestone / Sprint | Data | Branch / PR | Moduli Coperti | Tecniche Applicate | Test Totali | Instruction Coverage | Branch Coverage | SonarQube Quality Gate |
| :--- | :--- | :--- | :--- | :--- | :---: | :---: | :---: | :---: |
| **M0 — Setup CI & Schema** | 28/11/2026 | `develop` | Infrastruttura Maven, H2/MySQL, CI SonarQube | Pipeline CI attiva | 0 | 0.0% | 0.0% | Setup OK |
| **M1 — Onda 0 (Core Foundation)** | 02/12/2026 | `feature/core-foundation` | `model` (11 Entity, 6 Enum), `PasswordValidator`, `DateValidator`, `DBConnection` | Category Partition (`@ParameterizedTest`), H2 in-memory | 123 | 89.4% | 86.1% | CI configurata (esito n.d. da locale) |
| **M1b — Onda 1 (chiusura)** | 04/12/2026 | `develop` | 5 Controller (GPR, GDP, GIA, GLS, GEC), `AIPlanningFacade`, `DefaultAIEngine`, Servlet, DAO esteso | Category Partition (6 UC, 39 TC), Mockito `InOrder`, H2 ACID/SQLi | 656 | 94.1% | 87.3% | n.d. (da verificare su CI) |
| **M2 — GPR & GDP** | _TBD_ | `feature/gpr-auth`, `feature/gdp-pantry` | `AuthProfileControl`, `PantryControl` (Observer 1°), `AuthFilter` | Category Partition (lockout 1–4, scadenze), Mockito | _TBD_ | _TBD_ | _TBD_ | _TBD_ |
| **M3 — GIA (Facade & Observer)** | _TBD_ | `feature/gia-ai` | `MealPlanControl` (`Subject`), `AIPlanningFacade`, `AIEngine` | Mockito (`InOrder` Observer, retry anti-allergeni, timeout) | _TBD_ | _TBD_ | _TBD_ | _TBD_ |
| **M4 — GLS & GEC** | _TBD_ | `feature/gls-shopping`, `feature/gec-economic` | `ShoppingListControl` (Observer 2°), `EconomicControl` | Test ACID Rollback su H2, Category Partition spese | _TBD_ | _TBD_ | _TBD_ | _TBD_ |
| **M5 — Integrazione Finale** | _TBD_ | `develop` -> `main` | End-to-End su tutti gli scenari `SC_*` RAD | Full Regression Suite + Security Audit | _TBD_ | _TBD_ | _TBD_ | _TBD_ |

## Milestone Onda 1 — Confronto Onda 0 → Onda 1

Fonti: baseline `testCategoryPartition/jacoco_history/jacoco_2026-12-02_20-58-27.csv` (primo snapshot, Onda 0) e `testCategoryPartition/jacoco_history/jacoco_2026-12-04_14-35-03.csv` (chiusura Onda 1, 656 test, `BUILD SUCCESS`). Percentuali calcolate sommando le righe del CSV per package.

| Package | Instruction Onda 0 | Instruction Onda 1 | Δ | Branch Onda 0 | Branch Onda 1 | Δ |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: |
| `logic` | 0.0% (0/53) | 96.6% (3609/3735) | +96.6 | 0.0% (0/4) | 88.5% (508/574) | +88.5 |
| `logic.exception` | 100.0% | 100.0% | 0 | 100.0% | 100.0% | 0 |
| `logic.validator` | 100.0% | 100.0% | 0 | 100.0% | 100.0% | 0 |
| `model` | 100.0% | 100.0% | 0 | 99.4% | 99.4% | 0 |
| `model.enums` | 100.0% | 100.0% | 0 | n/a | n/a | n/a |
| `persistence` | 77.4% (1119/1445) | 89.1% (3070/3447) | +11.7 | 63.8% (88/138) | 76.0% (222/292) | +12.2 |
| `presentation` | 100.0% (282/282) | 92.8% (2107/2271) | -7.2 | 98.4% (61/62) | 87.9% (197/224) | -10.5 |
| **TOTALE** | **89.4%** (3206/3585) | **94.1%** (10591/11258) | **+4.7** | **86.1%** (346/402) | **87.3%** (1124/1288) | **+1.2** |

Note: il calo di `presentation` è dovuto alle 10 nuove Servlet (la baseline conteneva solo `AuthFilter`); tutti i target di qualità (Instruction ≥ 80%, Branch ≥ 75%) risultano già rispettati sul totale. Test totali: 123 → 656. SonarQube Quality Gate: non verificabile da locale.

## Obiettivi di Qualità (Target Finale su `main`)
- **Instruction Coverage (Logic + Model + Persistence):** >= 80%
- **Branch Coverage (Validatori & Controller):** >= 75%
- **SonarQube Cloud:** 0 Bugs, 0 Vulnerabilities, 0 Blocker/Critical Code Smells, Quality Gate Passed.
- **Copertura Scenari RAD (`SC_*`):** 100% degli scenari mappati in test automatici JUnit 5.

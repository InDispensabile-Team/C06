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
| **M1 — Onda 0 (Core Foundation)** | _TBD_ | `feature/core-foundation` | `model` (11 Entity, 6 Enum), `PasswordValidator`, `DateValidator`, `DBConnection` | Category Partition (`@ParameterizedTest`), H2 in-memory | _TBD_ | _TBD_ | _TBD_ | _TBD_ |
| **M2 — GPR & GDP** | _TBD_ | `feature/gpr-auth`, `feature/gdp-pantry` | `AuthProfileControl`, `PantryControl` (Observer 1°), `AuthFilter` | Category Partition (lockout 1–4, scadenze), Mockito | _TBD_ | _TBD_ | _TBD_ | _TBD_ |
| **M3 — GIA (Facade & Observer)** | _TBD_ | `feature/gia-ai` | `MealPlanControl` (`Subject`), `AIPlanningFacade`, `AIEngine` | Mockito (`InOrder` Observer, retry anti-allergeni, timeout) | _TBD_ | _TBD_ | _TBD_ | _TBD_ |
| **M4 — GLS & GEC** | _TBD_ | `feature/gls-shopping`, `feature/gec-economic` | `ShoppingListControl` (Observer 2°), `EconomicControl` | Test ACID Rollback su H2, Category Partition spese | _TBD_ | _TBD_ | _TBD_ | _TBD_ |
| **M5 — Integrazione Finale** | _TBD_ | `develop` -> `main` | End-to-End su tutti gli scenari `SC_*` RAD | Full Regression Suite + Security Audit | _TBD_ | _TBD_ | _TBD_ | _TBD_ |

## Obiettivi di Qualità (Target Finale su `main`)
- **Instruction Coverage (Logic + Model + Persistence):** >= 80%
- **Branch Coverage (Validatori & Controller):** >= 75%
- **SonarQube Cloud:** 0 Bugs, 0 Vulnerabilities, 0 Blocker/Critical Code Smells, Quality Gate Passed.
- **Copertura Scenari RAD (`SC_*`):** 100% degli scenari mappati in test automatici JUnit 5.

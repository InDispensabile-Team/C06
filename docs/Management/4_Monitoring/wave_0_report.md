# Wave Delivery Report — Onda 0 (Core Foundation)

**Onda:** 0 · **Data:** 2026-12-02 · **Branch di integrazione:** `develop` (PR #2 `feature/core-foundation` mergiata il 2026-11-29) · **Stato:** `COMPLETATA` · **PM revisori:** MC, SDF

## 1. Cosa è stato fatto e da chi

| Autore | Modulo / Branch | Attività completate & Requisiti (UC/RF) | Commit / PR |
|---|---|---|---|
| Michele Cillo (MC) | Model + Enum / `feature/core-foundation` | 11 Entity e 6 Enum pure (zero SQL/Servlet), eccezioni di dominio (`Validation`, `Authentication`, `AccountLocked`, `DataAccess`), `diets.json` (`RNF_S_01`/`ODG_05`) | `1205907`, `9d229a1` · PR #2 |
| Michele Cillo (MC) | Persistence / `feature/core-foundation` | `DBConnection` (H2 MySQL-mode / MySQL 8), `InDispensabileDAO` (transazioni ACID, utenti+balance, allergeni, dispensa; `ODG_01`, `ODG_02`), `schema.sql`/`database.sql` con colonne reset token | `c9a927a`, `9d229a1` · PR #2 |
| Michele Cillo (MC) | Logic + Presentation / `feature/core-foundation` | `PasswordValidator`, `DateValidator` (`ODG_06`), `AuthFilter` RBAC con `/reset-password`, contratti `Subject`/`Observer` (`RF_GIA_04`) | `1205907`, `b3e801e` |
| Michele Cillo (MC) | Test / QA | Test H2 DAO, schema, validatori, `AuthFilter`, eccezioni, model; estensione report Category Partition, TCS pulita e script storico JaCoCo | `c9a927a`, `0527828`, `862915e` |
| Michele Cillo (MC) | Docs / Infra | Riconciliazione SDD/ODD/RNF, allineamento ID RAD v1.0.0, agenti e regole Claude, CI SonarQube + JaCoCo, CODEOWNERS | `095b077`, `e46fe4f`, `241249b`, `f45e83b`, `b3e801e` |
| sadef016 (SDF) | Docs / README | Aggiornamento README (setup e workflow) | `ea2cd02` · PR #1 |

*Nota:* tutti i commit di codice dell'Onda 0 risultano a nome di un solo autore (`git shortlog`: MC 18 commit, SDF 1, esclusi i merge). Il contratto Onda 1 (DAO esteso + scheletri Controller) è in working tree, **non ancora committato**, e non fa parte di questa onda.

## 2. Cruscotto Metriche

| JUnit totali | Test Category Partition (`TC_*`) | JaCoCo Instruction | JaCoCo Branch | Sicurezza |
|---|---|---|---|---|
| 123 / 123 verdi, 0 falliti (`BUILD SUCCESS`) | Nessun report `CP_Report_*.md` presente; infrastruttura pronta, **0 `TC_*` implementati** (PASSED/FAILED n.d.) | **89,4 %** (3206/3585) | **86,1 %** (346/402) | SonarQube: workflow CI configurato. GitGuardian / Snyk: esito non verificabile da locale (n.d.) |

*Fonte JaCoCo:* `testCategoryPartition/jacoco_history/jacoco_2026-12-02_21-00-38.csv` (stato a 123 test).

## 3. Criticità e Focus Onda Successiva

- **Category Partition assente:** nessun test `TC_*` di TCS.md implementato né report generato; va avviato in parallelo allo sviluppo dei Controller (`TC_GIA_RCP_*`, `TC_GLS_CHK_*`, ecc.).
- **Contratti Onda 1 da committare e congelare:** DAO esteso (Food, WeeklyMenu/Meal, ShoppingList, Expense/Balance), scheletri dei 5 Controller + `AIEngine`/`AIPlanningFacade`; mancano l'implementazione concreta di `AIEngine` e gli `items`/`Food` dentro `ShoppingList` (oggi letti via `findShoppingListItems` + `findFoodById`).
- **Obiettivo Onda 1:** implementare i 5 Controller in parallelo (Observer `PantryControl` → `ShoppingListControl`, Facade con retry anti-allergeni), mantenendo coverage ≥ 89 % e verificando GitGuardian/Snyk sulle PR.

# Report di Chiusura — Onda 1 (Implementazione Sottosistemi)

**Progetto:** InDispensabile (C06) · **Data:** 2026-12-04 · **Branch:** `develop` · **Ultimo merge:** PR #8 `feature/gia-planning` (`0d01103`)
**Esito test:** `BUILD SUCCESS` — 656 test, 0 fallimenti, 0 errori, 0 skipped.

## 1. Stato di completamento dei sottosistemi

| Sottosistema | Componenti (`src/main/java`) | PR / Commit | Stato |
| :--- | :--- | :--- | :---: |
| **GPR** — Profilo & Autenticazione | `AuthProfileControl`, `LoginServlet`, `RegisterServlet`, `LogoutServlet`, `ProfileServlet`, `RecoverPasswordServlet`, `ResetPasswordServlet`, `AuthFilter` | PR #7 | **Parziale** |
| **GDP** — Dispensa | `PantryControl` (Observer 1°), `PantryServlet` | PR #4 | Completato |
| **GLS** — Lista della Spesa | `ShoppingListControl` (Observer 2°), `CheckoutItem`, `ShoppingListServlet` | `b45cfbe` | Completato |
| **GIA** — Pianificazione IA | `MealPlanControl` (`Subject`), `AIPlanningFacade`, `AIEngine`/`DefaultAIEngine`, `FoodRestrictions`, `MealPlanServlet` | PR #8 | Completato (1 TODO di integrazione) |
| **GEC** — Economia | `EconomicControl`, `EconomicServlet` | PR #5 | Completato |
| **Model** | 11 Entity + 6 Enum pure | Onda 0 | Completato |
| **DAO / Persistence** | `DBConnection`, `InDispensabileDAO` (transazioni ACID, `PreparedStatement`) | Onda 0 + 1 | Completato |
| **Servlet / Filter** | 10 Servlet Jakarta + `AuthFilter` RBAC | PR #4–#8 | Completato |
| **View (JSP)** | solo `login`, `register`, `recover-password`, `reset-password`, `home`, `error` + fragment | PR #6 | **Da fare** (Onda 2) |

**GPR parziale:** in `AuthProfileControl` quattro metodi lanciano ancora `UnsupportedOperationException("TODO Onda 1")`: `resetPassword`, `getDietaryProfile`, `updateDietPreference`, `setExclusions`.

## 2. Riepilogo esecuzione test

- **Test totali (JUnit):** 656, 0 fallimenti, 0 errori (`./scripts/run_tests_with_history.sh`, `BUILD SUCCESS`).
- **Test Category Partition:** 48 righe nel report, tutte `PASSED`, su 39 `TC_*` distinti. Le righe in più rispetto agli ID derivano dai `@ParameterizedTest` di GDP e CHK. I `*_BVA` (`TC_GLS_APLS_01_BVA`, `TC_GLS_CHK_03_BVA`, `TC_GLS_CHK_04_BVA`) sono boundary aggiuntivi rispetto alla TCS.
- **Report ufficiale:** `testCategoryPartition/reports/CP_Report_2026-12-04_14-35-06.md`
- **Snapshot JaCoCo:** `testCategoryPartition/jacoco_history/jacoco_2026-12-04_14-35-03.csv`

### Tracciabilità 1:1 dei 6 Use Case Category Partition

| Use Case | Classe di test | TC coperti | Esito (`CP_Report_2026-12-04_14-35-06.md`) |
| :--- | :--- | :--- | :---: |
| UC_GIA_01 — Generazione Piano Alimentare | `GenerazionePianoAlimentareCPTest` | `TC_GIA_GPA_01..07` | PASSED |
| UC_GIA_02 — Registrazione Consumo Pasto | `RegistrazioneConsumoPastoCPTest` | `TC_GIA_RCP_01..07` | PASSED |
| UC_GDP_03 — Monitoraggio Dispensa | `MonitoraggioDispensaCPTest` | `TC_GDP_MD_01..06` | PASSED |
| UC_GLS_04 — Consultazione Lista Spesa | `ConsultazioneListaSpesaCPTest` | `TC_GLS_CLS_01..05` | PASSED |
| UC_GLS_05 — Aggiunta Prodotto alla Lista Spesa | `AggiuntaProdottoListaSpesaCPTest` | `TC_GLS_APLS_01..05` (+ `_01_BVA`) | PASSED |
| UC_GLS_06 — Checkout Lista Spesa | `CheckoutListaSpesaCPTest` | `TC_GLS_CHK_01..06` (+ `_03_BVA`, `_04_BVA`) | PASSED |

Punti di rilievo: ordine Observer verificato con `Mockito.inOrder` (RCP_06/07); rollback ACID reale su H2 (RCP_05, CHK_05); SQL Injection `'; DROP TABLE shopping_list_item; --` neutralizzata e tabella integra (APLS_04, `RNF_C_02`).

### Discrepanze TCS ↔ codice emerse (da risolvere documentalmente)

1. **UC_GLS_05:** la TCS cita `addItem(int listId, String productName, double quantity, UnitType unit)`, che non esiste. Il codice espone `addItem(userId, productName, quantity)` e `addItem(userId, listId, ShoppingListItem)`.
2. **TC_GIA_RCP_02 (Annulla):** il ramo è solo UI. `MealPlanControl` e `MealPlanServlet` non hanno un parametro di conferma, quindi il test verifica solo l'assenza di interazioni.
3. **TC_GIA_RCP_04:** `checkIngredientsAvailable` controlla la presenza con quantità > 0, non la sufficienza della giacenza.
4. **TC_GIA_RCP_05:** il rollback è provocato da un observer che lancia `SQLException`, non da un `DROP TABLE`. Anche la TCS non prevede esaurimenti di scorta in quel caso.
5. **Fixture:** `H2TestSupport` è package-private in `indispensabile.persistence`. I test CP usano un setup H2 inline, come `CheckoutListaSpesaCPTest`.

## 3. Coverage JaCoCo (Onda 0 vs Onda 1)

Baseline: `jacoco_2026-12-02_20-58-27.csv`. Chiusura: `jacoco_2026-12-04_14-35-03.csv`.

| Package | Instruction Onda 0 | Instruction Onda 1 | Branch Onda 0 | Branch Onda 1 |
| :--- | :---: | :---: | :---: | :---: |
| `logic` | 0.0% | 96.6% | 0.0% | 88.5% |
| `logic.exception` | 100.0% | 100.0% | 100.0% | 100.0% |
| `logic.validator` | 100.0% | 100.0% | 100.0% | 100.0% |
| `model` | 100.0% | 100.0% | 99.4% | 99.4% |
| `model.enums` | 100.0% | 100.0% | n/a | n/a |
| `persistence` | 77.4% | 89.1% | 63.8% | 76.0% |
| `presentation` | 100.0% | 92.8% | 98.4% | 87.9% |
| **TOTALE** | **89.4%** | **94.1%** | **86.1%** | **87.3%** |

Target finale (Instruction ≥ 80%, Branch ≥ 75%): rispettato sul totale. `presentation` cala solo perché la baseline conteneva soltanto `AuthFilter`.

### Conformità ODG_01–ODG_06

| ODG | Tema | Stato | Evidenza |
| :--- | :--- | :---: | :--- |
| ODG_01 | Integrità ACID | Verificato | Rollback reali su H2: `TC_GIA_RCP_05`, `TC_GLS_CHK_05`, `MealPlanControlTransactionIntegrationTest` |
| ODG_02 | SQLi / password / RBAC | Verificato | `PreparedStatement`, `TC_GLS_APLS_04`, `AuthFilterTest`, jBCrypt. Il reset password non è ancora implementato (§4) |
| ODG_03 | Asincronia e prestazioni (< 30 s) | Verificato | `AIPlanningFacade` asincrono con timeout (`TC_GIA_GPA_04`, `AIPlanningFacadeTest`) |
| ODG_04 | Non verificato (definizione non rilevata nei docs letti) | n.d. | Da controllare nel SDD/ODD |
| ODG_05 | Diete da `diets.json` | Verificato | `getDietStyleCodes`, `isValidDietStyle` e `TC_GIA_GPA_02` |
| ODG_06 | Password / GDPR | Verificato | `PasswordValidator`, `DateValidator` al 100% |

Nota: lo stato è dedotto dal codice e dai test, non da un audit formale (`code-reviewer`) né da CI. Il pattern Facade + Observer (ordine Pantry → ShoppingList) è verificato con `Mockito.inOrder` (RCP_06/07). Va confermato prima del PR verso `main`.

## 4. Punti aperti e checklist per Onda 2

- [ ] **Completare GPR:** implementare `resetPassword`, `getDietaryProfile`, `updateDietPreference`, `setExclusions` in `AuthProfileControl`, oggi con `UnsupportedOperationException`. Va rimosso anche `TODO Onda 1: findUserById` in `ProfileServlet:92`.
- [ ] **Integrazione GPR → GIA:** risolvere `TODO(GPR)` in `AIPlanningFacade:136`, facendo derivare `dietCode` e `temporaryExclusions` dal profilo utente.
- [ ] **Frontend (`frontend-ui`):** creare le JSP mancanti per dispensa, piano settimanale, lista della spesa, dashboard economica con Chart.js (`SC_GEC_12`) e profilo. Allinearle ai mockup `UI_01`–`UI_03`.
- [ ] **Allineare la TCS** alle firme reali (discrepanze §2) oppure adeguare il codice, d'accordo con i PM.
- [ ] **CI / SonarQube:** verificare il Quality Gate di `ci-sonar.yml` su `develop`. Verificare anche GitGuardian e Snyk, non controllabili da locale.
- [ ] **Audit `code-reviewer`** su ODG_01–ODG_06 prima del PR `develop` → `main`.
- [ ] **Test end-to-end** sugli scenari `SC_*` del RAD (flussi completi tra moduli) e smoke test su Tomcat (`./mvnw package cargo:run`).
- [ ] **Housekeeping:** committare `wave_0_report.md`, i report CP e gli snapshot JaCoCo generati. Tutti i commit di codice recenti risultano a un solo autore, e andrebbe verificata la ripartizione del lavoro tra i membri.

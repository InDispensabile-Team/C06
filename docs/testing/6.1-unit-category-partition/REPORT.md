# 6.1 — Unit Testing & Category Partition

Ultima esecuzione: `./mvnw -B verify` (JDK 17) → **BUILD SUCCESS**, 0 failure, 0 error, 0 skipped.
Surefire: **791 test** in totale (+ 37 Failsafe = 828), di cui 86 sono test su H2 (`persistence/` e `MealPlanControlTransactionIntegrationTest`) trattati anche in [6.2](../6.2-integration-regression/REPORT.md).

## 1. Suite di Unit Testing (Mockito, DAO/AIEngine isolati)

| Package | Classe | Test |
| :--- | :--- | ---: |
| `logic` | `AuthProfileControlTest` | 109 |
| `logic` | `PantryControlTest` | 74 |
| `logic` | `ShoppingListControlTest` | 39 |
| `logic` | `GeminiAIEngineTest` | 36 |
| `logic` | `DefaultAIEngineTest` | 25 |
| `logic` | `AIPlanningFacadeTest` | 23 |
| `logic` | `EconomicControlTest` | 23 |
| `logic` | `MealPlanControlTest` | 20 |
| `logic` | `AIPlanningFacadeProfileFallbackTest` | 17 |
| `logic` | `ObserverContextTest` (ordine Observer con `inOrder`) | 8 |
| `logic` | `ControlSkeletonsTest` | 2 |
| `logic.validator` | `PasswordValidatorTest` / `DateValidatorTest` | 20 / 18 |
| `logic.exception` | `DomainExceptionsTest` | 3 |
| `model` | `ModelSmokeTest` | 10 |
| `presentation` | 15 classi (`AuthFilterTest` 27, `PantryServletTest` 37, `ServletSupportTest` 26, `ShoppingListServletTest` 27, `ProfileServletTest` 22, `EconomicServletTest` 21, `HomeServletTest` 13, …) | 230 |

Totale Surefire per layer: logic 423 · model 10 · persistence 80 · presentation 230 · Category Partition 48 = **791**.

## 2. Suite Category Partition (`testCategoryPartition/`)

Traduzione 1:1 della `C06_TCS` ([`docs/Product/4_Testing/Artifacts/md/TCS.md`](../../Product/4_Testing/Artifacts/md/TCS.md)): **36 Test Case** specificati,
eseguiti come **48 invocazioni JUnit** (i casi con valori limite o `@ParameterizedTest` producono più righe di report con lo stesso ID, p.es. `TC_GDP_MD_01`, `TC_GLS_CHK_03_BVA`).
Esito: 48/48 PASSED.

| Suite | Use Case | TC (TCS) | Esecuzioni | Metodo sotto test |
| :--- | :--- | :---: | ---: | :--- |
| `GenerazionePianoAlimentareCPTest` | UC_GIA_01 | `TC_GIA_GPA_01–07` (7) | 7 | `MealPlanControl.generateWeeklyPlan` (Facade, timeout ≥ 30s, retry allergeni) |
| `RegistrazioneConsumoPastoCPTest` | UC_GIA_02 | `TC_GIA_RCP_01–07` (7) | 7 | `MealPlanControl.recordMealConsumption` (Observer Pantry → ShoppingList, rollback) |
| `MonitoraggioDispensaCPTest` | UC_GDP_03 | `TC_GDP_MD_01–06` (6) | 12 | `PantryControl.getAvailableStock`, `getExpiringItems`, `addPantryItem` |
| `ConsultazioneListaSpesaCPTest` | UC_GLS_04 | `TC_GLS_CLS_01–05` (5) | 5 | `ShoppingListControl` (consultazione, `removeItem`) |
| `AggiuntaProdottoListaSpesaCPTest` | UC_GLS_05 | `TC_GLS_APLS_01–05` (5) | 6 | `ShoppingListControl.addItem` |
| `CheckoutListaSpesaCPTest` | UC_GLS_06 | `TC_GLS_CHK_01–06` (6) | 11 | `ShoppingListControl.checkoutShoppingList` |
| **Totale** | | **36** | **48** | |

Ogni test è annotato con `@CategoryPartitionCase` (id, use case, frame, oracolo); `CategoryPartitionReportExtension` genera a ogni run un file
non sovrascrivibile `testCategoryPartition/reports/CP_Report_<data>_<ora>.md`.

## 3. Metodologia in 6 passi
1. **Identificare** le unità funzionali testabili (metodo di Controller per Use Case).
2. **Individuare i parametri** di input e le condizioni d'ambiente (p.es. `userId`, quantità, scadenza, stato DB/AI).
3. **Definire le categorie** per ogni parametro e le **scelte** (classi di equivalenza valide/invalide, valori limite).
4. **Vincoli** (`error`, `single`, `property/if`) per eliminare combinazioni irrilevanti.
5. **Generare i Test Frame** (es. `IU2, DB2, SD2, QT1`) e assegnarli ai TC della TCS.
6. **Implementare** con JUnit 5 (`@Test`, `@ParameterizedTest`) e oracoli (eccezione, messaggio, stato DB); verificare con report CP e JaCoCo.

## 4. Coverage JaCoCo (istruzioni, ultima esecuzione)
Totale 94,0% istruzioni · 86,6% branch · 93,8% linee. `model.enums`, `logic.validator`, `logic.exception` 100%; `model` 100% (branch 99,4%); `logic` 96,4%; `presentation` 92,8%; `persistence` 88,6%. Dettaglio completo: [QA & Security Report](../../reports/QA_AND_SECURITY_REPORT.md).
Report: `target/site/jacoco/index.html`.

# 6.2 — Integration & Regression Testing

Ultima esecuzione `./mvnw -B verify` (JDK 17): **BUILD SUCCESS** · Failsafe **37/37** · Surefire (suite H2 di questo livello) **86**, 0 failure, 0 error.

## 1. Integration test Failsafe (`src/test/java/indispensabile/integration/*IT.java`)
Componenti **reali** (nessun mock) su H2 in-memory inizializzato con `schema.sql` + `seed.sql`, un database dedicato per test, `Clock` fisso.

| Suite | Test | Flusso | Verifiche principali |
| :--- | ---: | :--- | :--- |
| `AuthToPantryIT` | 19 | GPR → GDP | registrazione atomica (user + balance + allergen), email duplicata, lockout dopo 3 tentativi, dieta da `diets.json`, esclusioni, validazione quantità/scadenza |
| `MealPlanAndConsumptionIT` | 5 | GIA → GDP → GLS | piano da 14 pasti (SC_GIA_06, < 30s), consumo pasto (SC_GIA_07), **catena Observer** `PantryControl` → `ShoppingListControl` (RF_GDP_09), rollback su errore SQL reale |
| `CheckoutAndEconomicIT` | 13 | GLS → GDP → GEC | aggiunta/rimozione voce (SC_GLS_09/10), checkout atomico (SC_GLS_08), spesa manuale (SC_GEC_11), finestra 6 mesi e media (SC_GEC_12), **anti-SQLi** (RNF_C_02) |

## 2. Test DAO e schema su H2 in modalità MySQL (Surefire)
URL: `jdbc:h2:mem:testdb;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1` (`H2TestSupport`).

| Classe | Test |
| :--- | ---: |
| `SchemaIntegrationTest` (vincoli, `NULL`/`UNIQUE` di `expense_record.shopping_list_id`, seed) | 20 |
| `InDispensabileDaoIntegrationTest` | 35 |
| `InDispensabileDaoOnda1IntegrationTest` | 18 |
| `InDispensabileDaoConnectionOverloadsIntegrationTest` (overload transazionali con `Connection`) | 7 |
| `MealPlanControlTransactionIntegrationTest` (rollback consumo pasto) | 6 |

Aspetti coperti: **rollback ACID** (ODG_01) sulle 4 operazioni transazionali, **PreparedStatement** e payload di SQL injection trattati come dati (ODG_02), filtro per `user_id`.

## 3. Regression Testing automatizzato (GitHub Actions)
Workflow [`.github/workflows/ci-sonar.yml`](../../../.github/workflows/ci-sonar.yml): ad ogni **push** su `main`/`develop` e ad ogni **pull request** (`opened`, `synchronize`, `reopened`):
1. checkout, JDK 17 Temurin, cache Maven;
2. `./mvnw -B verify` → ricompila, riesegue **tutti** i 791 test Surefire + 37 Failsafe (828 totali) e genera JaCoCo;
3. analisi SonarQube Cloud (se `SONAR_TOKEN` è configurato).
Un test fallito blocca la pipeline: l'intera suite funge da regression suite a ogni modifica.

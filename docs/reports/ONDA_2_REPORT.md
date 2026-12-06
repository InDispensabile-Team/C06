# Report Finale Onda 2 — InDispensabile

| | |
| :--- | :--- |
| **Progetto** | InDispensabile — WebApp 3-Tier MVC (dispensa digitale, pianificazione IA anti-spreco, lista spesa, Salva-Euro) |
| **Ateneo** | Università di Salerno |
| **Team** | C06 |
| **Project Manager** | Michele Cillo, Salvatore De Feo |
| **Team Members** | Mattia Della Sala, Walter Della Sala, Mario Ionel, Massimo Korovskyy, Francesco Maione, Massimo Merola |
| **Data** | 06/12/2026 |

> Tutti i dati sono estratti da repository, storia git, report di build locali (`./mvnw -B verify`, JDK 17) e check GitHub letti con `gh`. Ciò che non è verificabile localmente è marcato `[Da completare da dashboard GitHub / cloud]`.

## 1. Obiettivi e stato di completamento

| Obiettivo Onda 2 | Stato | Evidenza |
| :--- | :---: | :--- |
| Wiring backend (`AppContextListener`, Observer registrati in ordine Pantry → ShoppingList, Failsafe) | Completato | PR #10 |
| Front-End JSP/JS/CSS (profilo, dispensa, piano alimentare, lista spesa, economia + Chart.js, onboarding) | Completato | PR #11, #12, #14, #15 |
| Integrazione `GeminiAIEngine` con fallback automatico a `DefaultAIEngine` | Completato | PR #15, commit `c159718` |
| 3 suite di Integration Testing `*IT.java` su H2 reale | Completato (37/37 verdi) | PR #13, #16, #17 |
| Verifiche runtime su Apache Tomcat 10.1 e fix finali | Completato | PR #18 + modifiche correnti sul branch `chore/final-release-docs-and-fix` |
| Test di sistema (6.3) | Manuale — vedi report 6.3 | `docs/testing/6.3-system-testing/REPORT.md` |

## 2. Feature / branch completati

Esito CI letto da `gh pr checks` solo per la PR #18 (ultima): GitHub Actions *pass*, SonarCloud Code Analysis *pass*, GitGuardian *pass*. Per le PR precedenti: `[Da completare da dashboard GitHub / cloud]`.

| PR | Branch | Autore (GitHub) | Contenuto / file principali | Merge | CI |
| :-: | :--- | :--- | :--- | :--- | :--- |
| #10 | `feature/wave2-wiring` | MikeCillo | `AppContextListener`, stub profilo/reset, Failsafe, rotte home/error | 04/12 | `[Da completare]` |
| #11 | `feature/w2-ui-profile-pantry` | Giossimo | `profile.jsp`, `pantry.jsp`, onboarding tour, `app.js` | 04/12 | `[Da completare]` |
| #12 | `feature/w2-ui-meal-plan` | francescom2 | `meal-plan.jsp`, JS asincrono generazione/consumo | 04/12 | `[Da completare]` |
| #13 | `feature/w2-it-auth-pantry` | Mario-Ionel | `AuthToPantryIT` (19 test) | 04/12 | `[Da completare]` |
| #14 | `feature/w2-ui-shopping-economic` | wdellasala | `shopping-list.jsp`, `economic.jsp`, script Chart.js | 04/12 | `[Da completare]` |
| #15 | `feature/w2-ux-polish` | MikeCillo | `GeminiAIEngine` con fallback, fix Sonar | 04/12 | `[Da completare]` |
| #16 | `feature/w2-it-mealplan-observer` | Mat323232 | `MealPlanAndConsumptionIT` (5 test) | 04/12 | `[Da completare]` |
| #17 | `feature/w2-it-checkout-economic` | MaxK0605 | `CheckoutAndEconomicIT` (13 test) | 05/12 | `[Da completare]` |
| #18 | `fix/wave2-runtime-polish` | MaxK0605 | `HomeServlet`, `AIPlanningFacade`, `seed.sql`, `meal-plan.jsp`, `HomeServletTest` | 06/12 | Actions, SonarCloud, GitGuardian: pass |

## 3. Bug individuati e risolti nella verifica runtime su Tomcat 10.1

| # | Bug | Risoluzione | Stato nella storia git / working tree |
| :-: | :--- | :--- | :--- |
| 1 | Overlay `.stretched-link` che rendeva non cliccabili i contenuti sotto le card | `.card-soft { position: relative; … }` in `indispensabile.css` | Branch `chore/final-release-docs-and-fix` |
| 2 | Onboarding tour dipendente da `localStorage` globale (stato condiviso tra utenti) | Tour guidato solo da `data-onboarding` (flag DB `user.onboarding_completed`), `credentials: 'same-origin'` nel POST; rimossa ogni chiave `localStorage` da `app.js` | Branch `chore/final-release-docs-and-fix` |
| 3 | Contatore Lista Spesa e link profilo errati in Home | `HomeServlet` | Commit `eb4856e` (PR #18) |
| 4 | Generazione piano con dispensa troppo povera | Soglia minima 2 alimenti (`AIPlanningFacade.MIN_PANTRY_ITEMS`, `getPantryItemCount`, avviso e pulsante disabilitato in `meal-plan.jsp`) | Commit `eb4856e` |
| 5 | Select "Stile alimentare" non preselezionata sulla dieta del piano attivo (badge VEGAN, select OMNIVORE) | `MealPlanServlet.doGet`: `currentDiet` = dieta del menu attivo, fallback dieta di profilo | Branch `chore/final-release-docs-and-fix` (+ 2 nuovi test, 1 aggiornato) |
| 6 | Errore `TC_GIA_RCP_04` senza via d'uscita per l'utente | Link "Vai alla Lista della Spesa" nel banner di `meal-plan.jsp`; messaggio e logica invariati | Branch `chore/final-release-docs-and-fix` |
| 7 | Prompt Gemini non vincolava i nomi degli ingredienti alla dispensa | `GeminiAIEngine.buildPrompt`: ingredienti ESATTAMENTE quelli della dispensa (`foodId` e nomi) + assert in `GeminiAIEngineTest` | Branch `chore/final-release-docs-and-fix` |
| 8 | Catalogo alimenti insufficiente | `seed.sql` ampliato a **314 alimenti** (`SEED_FOOD_COUNT = 314` in `SchemaIntegrationTest`) | Commit `eb4856e` |

Verificato anche che l'auto-aggiunta in Lista Spesa (UC_GDP_09) è attiva a runtime: `AppContextListener` esegue `attach(pantry)` poi `attach(shopping)`; un ingrediente con quantità inferiore alla dose viene scalato a 0 ed eliminato, e l'Observer lo aggiunge alla lista (nessuna modifica necessaria).

## 4. Risultati di verifica finale (ultima build locale)

`JAVA_HOME=$(/usr/libexec/java_home -v 17) ./mvnw -B verify` → **BUILD SUCCESS**

| Fase | Test | Failure | Errori | Skipped |
| :--- | ---: | ---: | ---: | ---: |
| Surefire (unit + H2) | 791 | 0 | 0 | 0 |
| Failsafe (`*IT`) | 37 | 0 | 0 | 0 |
| **Totale** | **828** | 0 | 0 | 0 |

JaCoCo totale: 94,02% istruzioni · 86,64% branch · 93,79% linee · 98,28% metodi. Dettaglio per package in [QA_AND_SECURITY_REPORT.md](QA_AND_SECURITY_REPORT.md).

Report di livello: [6.1 Unit & Category Partition](../testing/6.1-unit-category-partition/REPORT.md) · [6.2 Integration & Regression](../testing/6.2-integration-regression/REPORT.md) · [6.3 System Testing](../testing/6.3-system-testing/REPORT.md).

## 5. Checklist di rilascio verso `main` (`v1.0.0`)

- [x] `./mvnw -B verify` in BUILD SUCCESS (828 test, 0 failure/errori)
- [x] Nessun segreto hardcodato; `GEMINI_API_KEY` solo da ambiente
- [x] README e report 6.1/6.2 allineati ai numeri dell'ultima build
- [ ] Commit e push delle modifiche correnti del branch `chore/final-release-docs-and-fix`
- [ ] PR verso `main`: check GitHub Actions, SonarCloud, GitGuardian verdi (sulla PR #18 erano tutti *pass*; da riverificare sulla PR di rilascio)
- [ ] Esito Snyk `[Da completare da dashboard Snyk / GitHub Security]`
- [ ] Revisione dei PM (Cillo, De Feo) e merge
- [ ] Versione in `pom.xml` (oggi `1.0.0-SNAPSHOT`) → `1.0.0` e tag `v1.0.0`
- [x] Verifica finale su Tomcat 10.1 eseguita su **H2 in modalità MySQL** (`schema.sql` + `seed.sql`), con `database/database.sql` allineato; **non** su un server MySQL 8 reale

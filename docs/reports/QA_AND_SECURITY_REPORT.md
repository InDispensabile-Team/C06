# Report Finale Qualità, Coverage e Sicurezza — InDispensabile (Team C06)

Data: 06/12/2026 · Fonte: build locale `JAVA_HOME=$(/usr/libexec/java_home -v 17) ./mvnw -B verify` (BUILD SUCCESS), `pom.xml`, `.github/workflows/ci-sonar.yml`, `gh pr checks`. I valori non verificabili localmente sono marcati `[Da completare …]`.

## 1. Pipeline CI/CD (GitHub Actions + Maven Wrapper)

Workflow `.github/workflows/ci-sonar.yml` — *CI Build, Test (JaCoCo) & SonarQube Cloud*:

| Aspetto | Configurazione reale |
| :--- | :--- |
| Trigger | `push` su `main` e `develop`; `pull_request` (`opened`, `synchronize`, `reopened`) |
| Runner | `ubuntu-latest` |
| JDK | 17 (Temurin) con cache Maven |
| Build & Regression | `./mvnw -B verify` (compilazione, Surefire, Failsafe, JaCoCo): l'intera suite è la regression suite a ogni modifica |
| Analisi | `sonar-maven-plugin` eseguito solo se il secret `SONAR_TOKEN` è configurato |

Esito reale della PR #18 (ultima mergiata): *Build Java 17, JUnit/JaCoCo & SonarQube* **pass** (2m14s), *SonarCloud Code Analysis* **pass**, *GitGuardian Security Checks* **pass**.

## 2. Unit & Integration Testing (JUnit 5, Mockito, H2, Surefire, Failsafe)

| Fase | Suite (classi) | Test eseguiti | Failure | Errori | Skipped |
| :--- | ---: | ---: | ---: | ---: | ---: |
| Surefire | 41 | 791 | 0 | 0 | 0 |
| Failsafe (`*IT`) | 3 | 37 | 0 | 0 | 0 |
| **Totale** | **44** | **828** | **0** | **0** | **0** |

Surefire per package: `logic` 382 · `logic.validator` 38 · `logic.exception` 3 · `model` 10 · `persistence` 80 · `presentation` 230 · `testCategoryPartition` 48.
Failsafe: `AuthToPantryIT` 19 · `MealPlanAndConsumptionIT` 5 · `CheckoutAndEconomicIT` 13 (componenti reali su H2 in-memory, modalità MySQL).

**Category Partition:** 6 suite in `testCategoryPartition/` traducono 1:1 i **36 Test Case** della `C06_TCS` (inclusi `TC_GIA_RCP_*`) in 48 invocazioni JUnit, tutte PASSED. Dettaglio: [6.1](../testing/6.1-unit-category-partition/REPORT.md), [6.2](../testing/6.2-integration-regression/REPORT.md).

## 3. Code Coverage (JaCoCo)

Estratto da `target/site/jacoco/jacoco.xml` (covered/totale).

| Package | Istruzioni | Branch | Linee | Metodi |
| :--- | :---: | :---: | :---: | :---: |
| `indispensabile.logic` | 96,41% (5500/5705) | 86,96% (747/859) | 95,69% (1155/1207) | 99,42% (171/172) |
| `indispensabile.logic.exception` | 100% (87/87) | 100% (4/4) | 100% (24/24) | 100% (11/11) |
| `indispensabile.logic.validator` | 100% (149/149) | 100% (28/28) | 100% (41/41) | 100% (9/9) |
| `indispensabile.model` | 100% (1347/1347) | 99,40% (165/166) | 100% (346/346) | 100% (172/172) |
| `indispensabile.model.enums` | 100% (222/222) | n/d (nessun branch) | 100% (40/40) | 100% (6/6) |
| `indispensabile.persistence` | 88,60% (3419/3859) | 77,35% (263/340) | 88,52% (794/897) | 99,06% (105/106) |
| `indispensabile.presentation` | 92,78% (2584/2785) | 87,86% (246/280) | 93,25% (649/696) | 92,31% (96/104) |
| **TOTALE** | **94,02% (13308/14154)** | **86,64% (1453/1677)** | **93,79% (3049/3251)** | **98,28% (570/580)** |

Report HTML locale: `target/site/jacoco/index.html` (generato da `./mvnw verify`).

## 4. Analisi statica e Quality Gate (SonarQube Cloud)

Configurazione reale in `pom.xml`: organization `indispensabile-team`, projectKey `InDispensabile-Team_C06`, host `https://sonarcloud.io`, coverage da `target/site/jacoco/jacoco.xml`, esclusione dalla coverage di `src/main/webapp/**`.

Fix guidati da SonarQube nella storia git di Onda 1/2:

| Intervento | Commit |
| :--- | :--- |
| SRI (`integrity`) su Bootstrap 5.3.3 ed esclusione webapp dalla coverage | `e6f084b` |
| SRI su Chart.js 4.4.3 (`economic.jsp`) | presente in `economic.jsp` (PR #14) |
| Accessibilità label in `profile.jsp` | `2365773` |
| S1989 (gestione `ServletException`/`IOException`) | `20d9323` |
| S2654, S1989, S5852, S5998 (regex) in GPR | `0188b11`, `22cf7d5` |
| S2699 (assert nei test) | `a62b0db` |
| Copertura rami `HomeServletTest` per il Quality Gate | `057a0dd` |

La regola `java:S100` è citata nelle richieste di report ma non risulta in nessun messaggio di commit: non è documentata qui.

| Metrica Quality Gate | Valore |
| :--- | :--- |
| Esito Quality Gate PR #18 | **PASSED** (check *SonarCloud Code Analysis* = SUCCESS, letto con `gh pr checks`) |
| Coverage on New Code (soglia ≥ 80%) | `[Da completare da dashboard SonarCloud]` |
| Nuovi Bug / Vulnerabilità / Security Hotspots | `[Da completare da dashboard SonarCloud]` |
| Duplications | `[Da completare da dashboard SonarCloud]` |

L'API pubblica di SonarCloud non restituisce metriche per il progetto (richiede accesso): nessun valore è stato inventato.

## 5. Secret Scanning (GitGuardian)

- GitGuardian è integrato come GitHub App: il check *GitGuardian Security Checks* risulta **pass** sulla PR #18.
- `GEMINI_API_KEY` e `GEMINI_MODEL` sono letti solo da `System.getenv(...)` in `AppContextListener`; la chiave non viene mai loggata.
- `.gitignore` esclude `.env`, `.env.*` e `src/main/resources/config.properties`.
- Una ricerca nei sorgenti `src/main` di assegnazioni letterali a `api_key`/`secret`/`password` ha dato solo attributi HTML dei pulsanti "mostra password" in `login.jsp`, `register.jsp`, `reset-password.jsp`: nessun segreto hardcodato.

## 6. Sicurezza dipendenze (Snyk, integrazione GitHub)

Snyk è collegato al repository come GitHub App per il monitoraggio delle vulnerabilità sulle dipendenze Maven di `pom.xml`. Sulla PR #18 non compare un check Snyk tra quelli letti con `gh`.

| Dipendenza (produzione) | Versione | Scope |
| :--- | :--- | :--- |
| `jakarta.servlet:jakarta.servlet-api` | 6.0.0 | provided |
| `jakarta.servlet.jsp.jstl:jakarta.servlet.jsp.jstl-api` | 3.0.0 | compile |
| `org.glassfish.web:jakarta.servlet.jsp.jstl` | 3.0.1 | compile |
| `com.h2database:h2` | 2.3.232 | compile (nessuno scope dichiarato) |
| `com.mysql:mysql-connector-j` | 9.1.0 | compile |
| `org.mindrot:jbcrypt` | 0.4 | compile |
| `com.google.code.gson:gson` | 2.11.0 | compile |

Dipendenze di test: JUnit Jupiter 5.11.3, Mockito 5.14.2 (`mockito-core`, `mockito-junit-jupiter`).

| Esito finale Snyk | |
| :--- | :--- |
| Vulnerabilità sulle dipendenze | `[Da completare da dashboard Snyk / GitHub Security]` |

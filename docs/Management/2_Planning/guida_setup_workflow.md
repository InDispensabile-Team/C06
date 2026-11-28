# InDispensabile (C06) — Guida Completa a Setup, Architettura e Workflow AI-Assisted

## 1. Obiettivo del Documento
Questo documento traccia **passo dopo passo** tutto il lavoro svolto per inizializzare l'ambiente di sviluppo del progetto **InDispensabile** (`https://github.com/InDispensabile-Team/C06`), le scelte tecnologiche adottate per un team di **6 sviluppatori + 2 PM**, l'organizzazione della documentazione per agenti AI, la pipeline di qualità/sicurezza e le fasi operative successive fino al rilascio.

---

## 2. Stack Tecnico e Scelte "Zero-Attrito"
Per evitare differenze di configurazione tra macOS/Windows e ridurre al minimo le installazioni richieste su VS Code/IntelliJ, sono state fissate le seguenti scelte vincolanti:

| Area | Tecnologia Adottata | Motivazione |
| :--- | :--- | :--- |
| **Linguaggio** | **Java 17 (LTS)** | Versione LTS stabile, pienamente compatibile con Jakarta EE 10, Mockito e JaCoCo. |
| **Build & Dipendenze** | **Maven Wrapper (`./mvnw` / `.\mvnw.cmd`)** | Elimina la necessità di installare Maven manualmente: tutti usano la stessa versione di build. |
| **Web / Servlet Container** | **Apache Tomcat 10.1** (`jakarta.servlet.*`) + plugin Cargo | Avviabile direttamente da terminale (`./mvnw package cargo:run`) senza installare Tomcat a mano. |
| **Database (Dual-Mode)** | **H2 (modalità MySQL)** in locale + **MySQL 8 InnoDB** in demo/produzione | H2 salva il DB come file locale in `data/` (escluso da Git) ed esegue automaticamente `schema.sql` e `seed.sql`: nessuna installazione MySQL richiesta ai dev, mantenendo JDBC, `PreparedStatement` e transazioni ACID. |
| **Sicurezza Applicativa** | `jBCrypt`, `PreparedStatement`, `AuthFilter` (RBAC) | Rispetto di `ODG_01`, `ODG_02`, `ODG_06` (hashing password, brute-force lockout 15 min, anti-SQLi, GDPR). |
| **Estendibilità & Front-End** | `Gson`, `diet-styles.json`, HTML5/CSS3/JS, Bootstrap 5, Chart.js | Caricamento dinamico stili alimentari (`ODG_05`), UI responsive (`ODG_04`) fedele ai mockup `MU_01`–`MU_03`. |
| **Testing & Coverage** | **JUnit 5** (`@ParameterizedTest`), **Mockito 5**, **JaCoCo** | Test progettati con **Category Partition**, mocking di DAO/IA/Observer e report incrementali di Line & Branch Coverage. |
| **Qualità & Sicurezza CI** | **SonarQube Cloud** + **SonarQube for IDE**, **GitGuardian**, **Snyk** | Verifica automatica convenzioni Java (`camelCase`, code smells, bug), Quality Gate su JaCoCo, blocco segreti e scan dipendenze. |

---

## 3. Riepilogo Step-by-Step: Cosa Abbiamo Fatto Finora

### Step 1 — Inizializzazione Repository GitHub e Branching Model
- Clonata la repository `InDispensabile-Team/C06` (Public) con **GitGuardian**, **Snyk** e **Pull Request obbligatorie su `main`** già attivi.
- Adottato un Git Flow snello:
    - `main`: branch protetto contenente solo codice verificato e pronto per la demo (merge solo via PR approvata dai PM).
    - `develop`: branch di integrazione giornaliera del team.
    - `feature/<modulo>`: branch isolati per ogni modulo/sviluppatore.

### Step 2 — Strutturazione della Documentazione Agent-Readable (`docs/`)
- Separata la documentazione in due macro-aree:
    - `docs/Management/` (`0_Pre_Initiation`, `1_Initiating`, `2_Planning`, `3_Closing`, `4_Monitoring`).
    - `docs/Product/` (`1_RAD`, `2_SDD`, `3_ODD`), ciascuna organizzata in `Artifacts/` e `Documents/`.
- Tutti i diagrammi e i documenti chiave di **RAD, SDD e ODD** (Scenari, Use Case Top/Mid/Bottom, Requisiti Funzionali e Non Funzionali, Sequence, Activity, Statechart, Navigational Path, Mockup UI, Design Goals/Trade-Offs, Architettura, Deployment, Class Diagram Ristrutturato, Pattern Facade e Observer) sono stati convertiti in **Markdown + PlantUML** dentro sottocartelle dedicate `md/*.md`.
- Normalizzati i nomi delle cartelle (es. rimosso `&` da `DesignGoals_TradeOffs`) per evitare errori su shell e parser AI.
- Definita la **regola di precedenza** in caso di ambiguità tra documenti:
  `database.sql` / `schema.sql` > `3_ODD` > `2_SDD` > `1_RAD`.

### Step 3 — Scheletro Maven, Dipendenze, Wrapper e Sicurezza Git
- Creata l'alberatura standard Maven WebApp (`src/main/java/indispensabile/{model,persistence,logic,presentation}`, `resources`, `webapp`, `src/test`, `database`, `data`).
- Configurato `.gitignore` per escludere `target/`, file IDE (`.vscode/`, `.idea/`), file OS (`.DS_Store`), file DB locali H2 (`data/*.mv.db`) e file con segreti (`.env`, `config.properties`).
- Configurato `pom.xml` con Java 17, Jakarta Servlet API 6, H2, MySQL Connector/J, jBCrypt, Gson, JUnit 5, Mockito 5, JaCoCo e Cargo Tomcat 10.1.
- Generato il **Maven Wrapper** (`mvnw`, `mvnw.cmd`, `.mvn/`) e verificata la compilazione (`./mvnw test-compile` → `BUILD SUCCESS`).
- Creati `src/main/resources/config.properties.example` (template privo di segreti) e `src/main/resources/diet-styles.json` (stili alimentari esterni per `RNF_S_01`).

### Step 4 — Schema Database Dual-Mode e Catalogo Alimenti
- Creato `src/main/resources/schema.sql` (compatibile H2 `MODE=MySQL` con `;NON_KEYWORDS=USER`) contenente tutte le 12 tabelle del modello relazionale, già riconciliato con i requisiti:
    - `expense_record.shopping_list_id` reso `NULL` (`UNIQUE`, `ON DELETE SET NULL`) per supportare `Aggiunta Spesa Manuale` (`RF_GEC_02`).
    - `weekly_menu.diet_preference` definito `VARCHAR(100)` per il caricamento dinamico da JSON (`ODG_05`).
    - Campi su `user` per protezione brute-force (`failed_login_attempts`, `lockout_until`), esclusioni temporanee e stato onboarding (`RNF_U_02`).
- Creato `src/main/resources/seed.sql` con un catalogo idempotente (`INSERT IGNORE`) completo di alimenti (inclusi tutti quelli richiesti dagli scenari RAD) e privo di credenziali sensibili.
- Creato `database/database.sql` come script ufficiale **MySQL 8 (`ENGINE=InnoDB`)** per l'eventuale esecuzione su server MySQL dedicato.
- Eseguito il primo commit pulito su `develop`.

### Step 5 — Configurazione della Piramide di Agenti Claude Code
Per evitare sovraccarico di contesto e violazioni architetturali, è stata implementata una **struttura piramidale a 3 livelli** tramite file `CLAUDE.md` gerarchici, regole globali e sub-agenti specializzati:

1. **Livello 1 — Governance (Vertice):**
    - `CLAUDE.md` (root): costituzione globale, stack, comandi `./mvnw`, percorsi `docs/Product/**/md/*.md`, regole di precedenza e vincoli pattern.
    - `.claude/rules/coding-standards.md`: naming conventions (`ODD 1.8`), separazione 3-Tier, contratti Javadoc `@pre`/`@post`, standard Category Partition / Mockito / JaCoCo.
    - `.claude/rules/security-acid.md`: transazioni ACID (`setAutoCommit(false)` / `rollback()`), solo `PreparedStatement`, `jBCrypt`, lockout brute-force, sicurezza repo pubblico.
    - `.claude/agents/orchestrator.md`: analizza RAD/SDD/ODD e scompone le feature in task atomici senza scrivere codice direttamente.
2. **Livello 2 — Specialisti (Implementazione a perimetro isolato):**
    - `.claude/agents/db-persistence.md` + `model/CLAUDE.md` + `persistence/CLAUDE.md` (SQL, 11 Entity, 6 Enum, `DBConnection`, `InDispensabileDAO`).
    - `.claude/agents/backend-logic.md` + `logic/CLAUDE.md` (5 Controller ODD, `AIPlanningFacade`, `Subject`/`Observer` con ordine tassativo `1° PantryControl → 2° ShoppingListControl`, `AIEngine`, Validatori, Servlet/AuthFilter).
    - `.claude/agents/frontend-ui.md` + `webapp/CLAUDE.md` (JSP/HTML5/CSS3/JS, Bootstrap 5, Chart.js, fedeltà a `MU_01`–`MU_03` e `NP_01_Homepage`).
3. **Livello 3 — Qualità & Verifica:**
    - `.claude/agents/qa-tester.md`: scrive test JUnit 5 (Category Partition), test Mockito (incluso `InOrder` per Observer), test H2 ACID e aggiorna la coverage JaCoCo.
    - `.claude/agents/code-reviewer.md`: audit in sola lettura pre-PR su sicurezza, ODG, pattern e qualità.

---

## 4. Cosa Stiamo Facendo Adesso e Prossimi Step

### Step 5C (Ora) — Integrazione SonarQube Cloud & CI su GitHub Actions
- Aggiunta delle proprietà SonarQube in `pom.xml` e della pipeline `.github/workflows/ci-sonar.yml` (Java 17 + `./mvnw verify` + JaCoCo XML + scansione SonarQube Cloud).
- Attivazione di **SonarQube Cloud** sul repository `InDispensabile-Team/C06` per controllare in automatico:
    - **Naming & Convenzioni Java:** `java:S100` (metodi `lowerCamelCase`), `java:S101` (classi `UpperCamelCase`), `java:S116`/`S117` (campi/variabili `lowerCamelCase`), `java:S115` (costanti `UPPER_SNAKE_CASE`), `java:S120` (package minuscoli).
    - **Affidabilità e Sicurezza:** resource leak JDBC, SQL injection, eccezioni non gestite, duplicazioni.
    - **Coverage Trend:** grafico storico della copertura JaCoCo ad ogni PR.
- Installazione dell'estensione **SonarQube for IDE** su VS Code / IntelliJ per feedback immediato in locale.

### Step 6 — Chiusura Onboarding Team (`README.md` + Tracking Coverage)
- Scrittura di `README.md` con guida di avvio rapido in 3 comandi per tutti i 6 sviluppatori.
- Creazione di `docs/Management/4_Monitoring/coverage_tracking.md` per registrare passo dopo passo la crescita di Line Coverage, Branch Coverage e numero di test Category Partition.
- Comunicazione operativa al team e sincronizzazione locale.

### Step 7 — Onda 0: Core Foundation (`feature/core-foundation` → `develop`)
Implementazione della base comune prima di parallelizzare il team (evita merge conflict):
- 11 Entity + 6 Enum (`indispensabile.model`).
- `DBConnection` (H2 auto-init con `schema.sql` + `seed.sql` / switch MySQL) + scheletro `InDispensabileDAO`.
- `AuthFilter` (RBAC), `PasswordValidator` (`ODG_06`), `DateValidator`, eccezioni di dominio.
- Template UI condivisi (`theme.css`, navbar, footer).
- Primo giro di test Category Partition su validatori e Model + primo snapshot di coverage JaCoCo.

### Step 8 — Onda 1: Sviluppo Parallelo dei 5 Sottosistemi
Ogni sviluppatore/coppia stacca un branch da `develop`:
1. `feature/gpr-auth`: Registrazione, Login, lockout 15 min, Profilo, Allergeni (`MU_01`).
2. `feature/gdp-pantry`: Dispensa CRUD, alert scadenza ≤ 24h, `PantryControl` (Observer 1°), tooltip onboarding.
3. `feature/gia-ai`: `MealPlanControl` (`Subject`), `AIPlanningFacade`, `AIEngine` async < 30s con retry anti-allergeni, `diet-styles.json`.
4. `feature/gls-shopping`: `ShoppingListControl` (Observer 2°), aggiunta/rimozione, checkout atomico ACID (`MU_03`).
5. `feature/gec-economic`: `EconomicControl`, spese da checkout + manuali, dashboard Chart.js + Home (`MU_02`).

### Step 9 — Onda 2: Integrazione, Quality Gate & Rilascio su `main`
- Per ogni PR verso `develop`: esecuzione `@qa-tester` → `./mvnw test` → `@code-reviewer` → verifica check verdi (**GitHub Actions + SonarQube Cloud + GitGuardian + Snyk**) → approvazione PM.
- Test end-to-end sugli scenari RAD (`SC_*`) e sui casi di rollback ACID.
- Aggiornamento finale del report `coverage_tracking.md` e Pull Request definitiva `develop` → `main`.

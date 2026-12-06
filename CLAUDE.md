# InDispensabile (C06) — Costituzione Globale del Progetto

## 1. Identità e Stack Tecnico (VINCOLANTE)
- **Progetto:** InDispensabile — WebApp 3-Tier MVC per gestione dispensa digitale, pianificazione alimentare IA anti-spreco, lista della spesa e tracciamento economico ("Salva-Euro").
- **Linguaggio & Build:** Java 17 (LTS) con Maven Wrapper (`./mvnw` su Mac/Linux, `.\mvnw.cmd` su Windows).
- **Server Applicativo:** Apache Tomcat 10.1 (`jakarta.servlet.*` — **MAI** usare `javax.servlet.*`).
- **Database:**
  - Sviluppo locale e test: **H2 in modalità MySQL** (`src/main/resources/schema.sql` + `seed.sql`).
  - Produzione / Demo: **MySQL 8 InnoDB** (`database/database.sql`).
- **Front-End:** HTML5, CSS3, JavaScript, Bootstrap 5 (responsive), Chart.js (dashboard economica).
- **Testing & Quality:** JUnit 5 (`@ParameterizedTest` per Category Partition), Mockito 5, JaCoCo (`target/site/jacoco/index.html`).

## 2. Comandi Standard (usare sempre il wrapper)
- Compila: `./mvnw test-compile`
- Esegui tutti i test + report JaCoCo: `./mvnw test`
- Crea WAR: `./mvnw package`
- Avvia Tomcat 10.1 locale (porta 8080): `./mvnw package cargo:run`

## 3. Fonte di Verità Documentale (`docs/Product/`)
Ignora `docs/Management/` per lo sviluppo codice (eccetto `docs/Management/4_Monitoring/` per i report di coverage).
**REGOLA DI LETTURA OBBLIGATORIA:** usa `Glob` su `docs/Product/**/*.md` e leggi **SEMPRE** i file `.md` nelle sottocartelle `md/` invece dei file binari `.png`, `.pdf` o `.xlsx` corrispondenti.

- **Requisiti & Scenari (Test Oracle):** `docs/Product/1_RAD/Artifacts/`
  - `Scenari/**/md/*.md`, `UseCase/**/md/*.md`, `UseCaseDiagram/**/md/*.md`, `ActivityDiagram/**/md/*.md`, `StatechartDiagram/**/md/*.md`, `SequenceDiagram/**/md/*.md`, `ClassDiagram/**/md/*.md`, `Mock-ups/**/md/*.md`, `NavigationalPath/**/md/*.md`
  - Requisiti Funzionali / Non Funzionali: `docs/Product/1_RAD/Documents/**/*.md` (o `1_RAD/**/*.md`)
- **Architettura & Schema DB:** `docs/Product/2_SDD/Artifacts/`
  - `DesignGoals_TradeOffs/md/*.md`, `DiagrammaArchitetturale/md/*.md`, `DiagrammaDeiSottosistemi/md/*.md`, `ClassDiagramRistrutturato/md/*.md`, `DeploymentDiagram/md/*.md`
- **Dettaglio Classi & Design Pattern:** `docs/Product/3_ODD/Artifacts/**/*.md`

**Regola di precedenza in caso di discrepanze:**
`database/database.sql` & `src/main/resources/schema.sql` > `3_ODD` > `2_SDD` > `1_RAD`.
- I 6 Control granulari del RAD (`SignUpControl`, `AddFoodControl`, ecc.) sono **fusi** nei 5 Controller dell'ODD (`AuthProfileControl`, `PantryControl`, `MealPlanControl`, `ShoppingListControl`, `EconomicControl`). Non ricrearli.
- `ExpenseRecord.shopping_list_id` è **nullable** (`NULL`, `UNIQUE`) per supportare `Aggiunta Spesa Manuale` (`RF_GEC_02`).
- `WeeklyMenu.diet_preference` è `VARCHAR(100)` alimentato dinamicamente da `src/main/resources/diets.json` (`RNF_S_01` / `ODG_05`).

## 4. Architettura 3-Tier & Design Pattern Obbligatori
- `indispensabile.model` + `indispensabile.model.enums`: 11 Entity + 6 Enum pure (zero SQL, zero Servlet).
- `indispensabile.persistence`: `DBConnection` + `InDispensabileDAO` (unico punto di accesso al DB).
- `indispensabile.logic`: Controller, `AIPlanningFacade`, `AIEngine`, `Subject`/`Observer`, validatori ed eccezioni.
- `indispensabile.presentation`: Servlet Jakarta + `AuthFilter` (RBAC: Guest accede solo a Login, Registrazione, Recupero/Reset Password (`/login`, `/register`, `/recover-password`, `/reset-password`, `/error`)).
- **Facade (`AIPlanningFacade`):** orchestra `AuthProfileControl`, `PantryControl`, `AIEngine` e `InDispensabileDAO` per `UC_GIA_01` (`RF_GIA_03`) (asincrono, timeout < 30s, retry automatico se il piatto contiene allergeni utente).
- **Observer Push (`Subject` / `Observer`):** `MealPlanControl` estende `Subject` (`UC_GIA_02` / `RF_GIA_04`). **ORDINE DI REGISTRAZIONE OBBLIGATORIO:**
  1. `attach(pantryControl)` — scala le dosi in dispensa e rimuove gli ingredienti a 0.
  2. `attach(shoppingListControl)` — rileva gli ingredienti esauriti e li aggiunge alla Lista della Spesa (`RF_GDP_09`).

## 5. Struttura Piramidale degli Agenti (`.claude/agents/`)
- **Livello 1 (Governance):** `orchestrator` — pianifica task e dipendenze tra moduli.
- **Livello 2 (Specialisti):** `db-persistence` (SQL/Model/DAO), `backend-logic` (Logic/Servlet), `frontend-ui` (JSP/CSS/JS).
- **Livello 3 (Qualità):** `qa-tester` (JUnit 5 + Mockito + Category Partition + JaCoCo), `code-reviewer` (audit read-only pre-PR).

## 6. Regole Non Negoziabili
- Vedi `.claude/rules/security-acid.md` e `.claude/rules/coding-standards.md`.
- Repository **PUBLIC** con **GitGuardian** e **Snyk** attivi: non inserire mai credenziali, token o password reali in nessun file committato.
- Prima di dichiarare completato un task: `./mvnw test` deve restituire `BUILD SUCCESS` e la coverage JaCoCo del modulo modificato non deve calare.

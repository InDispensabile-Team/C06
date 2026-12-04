# InDispensabile (Gruppo C06)

WebApp 3-Tier MVC per la gestione della dispensa digitale, pianificazione settimanale tramite IA anti-spreco, lista della spesa automatica e dashboard economica ("Salva-Euro").

## Stack Tecnico
- **Java 17 (LTS)** + **Maven Wrapper** (`./mvnw` su Mac/Linux, `.\mvnw.cmd` su Windows — *non serve installare Maven*)
- **Apache Tomcat 10.1** (`jakarta.servlet.*`) avviabile via Cargo plugin (*non serve installare Tomcat*)
- **Database Dual-Mode:** **H2 in modalità MySQL** in locale (*zero installazione, file salvato in `data/`*) + **MySQL 8 InnoDB** (`database/database.sql`) per demo/produzione
- **Front-End:** HTML5, CSS3, JavaScript, Bootstrap 5, Chart.js
- **Testing & Quality:** JUnit 5 (Category Partition), Mockito 5, JaCoCo, SonarQube Cloud, GitGuardian, Snyk

## Avvio Rapido per Sviluppatori (VS Code / IntelliJ)

### Prerequisiti minimi (unici 2 da installare)
1. **JDK 17 (LTS)** (es. Eclipse Temurin 17)
2. **Estensioni VS Code:**
   - *Extension Pack for Java*
   - *SonarQube for IDE* (controllo in tempo reale di `camelCase`, bug e code smell)
   - *Claude Code* (usa la piramide in `CLAUDE.md` e `.claude/`)

### Setup Locale (3 comandi)
1. Clona il repo e posizionati su `develop`:
   ```bash
   git clone [https://github.com/InDispensabile-Team/C06.git](https://github.com/InDispensabile-Team/C06.git)
   cd C06
   git checkout develop
   ```
2. Crea il tuo file di configurazione locale (già escluso da Git):
   ```bash
   cp src/main/resources/config.properties.example src/main/resources/config.properties
   ```
   *(Su Windows PowerShell: `Copy-Item src\main\resources\config.properties.example src\main\resources\config.properties`). Di default usa H2 locale: non devi installare MySQL.*
3. Verifica build e test:
   - **Mac / Linux:** `./mvnw test`
   - **Windows:** `.\mvnw.cmd test`

### Avvio WebApp in Locale (porta 8080)
- **Mac / Linux:** `./mvnw package cargo:run`
- **Windows:** `.\mvnw.cmd package cargo:run`
- Apri il browser su: `http://localhost:8080/indispensabile/`

### Report Code Coverage (JaCoCo)
Dopo ogni `./mvnw test` (o `.\mvnw.cmd test`), apri nel browser:
`target/site/jacoco/index.html`

## Configurazione AI opzionale (Gemini)
La generazione del menu può usare Gemini, ma è **facoltativa**: senza la variabile d'ambiente `GEMINI_API_KEY` (o se è vuota) il sistema usa automaticamente `DefaultAIEngine`, il motore locale offline. Lo stesso accade in CI/GitHub Actions e nei test. Se Gemini non risponde, va in timeout o restituisce dati non validi, l'app ricade in silenzio su `DefaultAIEngine`.

Esporta la chiave **solo nel tuo terminale** (mai in file del repository, mai committata), poi avvia Tomcat dalla stessa sessione:
- **Mac / Linux:** `export GEMINI_API_KEY="la-tua-chiave"` e poi `./mvnw package cargo:run`
- **Windows (PowerShell):** `$env:GEMINI_API_KEY = "la-tua-chiave"` e poi `.\mvnw.cmd package cargo:run`
- **Windows (cmd):** `set GEMINI_API_KEY=la-tua-chiave` e poi `.\mvnw.cmd package cargo:run`

Facoltativo: `GEMINI_MODEL` cambia il modello (default `gemini-3.5-flash-lite`).

## Workflow Git & Regole Team (Obbligatorie)
- **`main`** è protetto: merge **solo tramite Pull Request** approvata dai PM con tutti i check verdi (GitHub Actions, SonarQube Cloud, GitGuardian, Snyk).
- **`develop`** è il branch di integrazione quotidiana.
- Per ogni funzionalità, stacca un branch da `develop`:
  ```bash
  git checkout develop
  git pull origin develop
  git checkout -b feature/<nome-modulo>
  ```
- **Sicurezza (Repo Pubblico):** non committare **MAI** `config.properties`, `.env`, password o API key.
- **Prima di aprire una PR verso `develop`:**
  1. Lancia `@qa-tester` per scrivere/aggiornare i test (Category Partition + Mockito) ed eseguire `./mvnw test`.
  2. Lancia `@code-reviewer` per l'audit su `ODG_01`–`ODG_06` e convenzioni Java SonarQube.
  3. Apri la Pull Request verso `develop`.

## Documentazione e Agenti AI
- Specifiche di prodotto (RAD, SDD, ODD in Markdown + PlantUML): `docs/Product/`
- Gestione progetto, guida setup e tracking coverage: `docs/Management/`
- Governance e sub-agenti Claude Code: `CLAUDE.md`, `.claude/rules/`, `.claude/agents/`

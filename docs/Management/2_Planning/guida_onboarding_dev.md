# Guida Completa per Sviluppatori — InDispensabile (C06)

Benvenuti nel repository di **InDispensabile** (`https://github.com/InDispensabile-Team/C06`).
Questa guida vi accompagna **passo dopo passo** da zero fino al primo avvio di **GitHub**, **VS Code**, **Java 17** e **Claude Code**. Non serve alcuna esperienza precedente con Git o GitHub.

---

## 1. Cos'è Git e cos'è GitHub (in 1 minuto)

Se non avete mai usato GitHub, vi bastano 6 concetti:

- **Git:** è il programma che installate sul vostro PC. Salva la cronologia delle modifiche al codice ("fotografie" nel tempo) e permette a 6 persone di lavorare insieme senza sovrascriversi i file.
- **GitHub:** è il sito web dove conserviamo la copia centrale del progetto (`InDispensabile-Team/C06`).
- **Repository (Repo):** è la cartella del progetto su GitHub. Quando fate `git clone`, ne scaricate una copia completa sul vostro computer.
- **Branch (Ramo):** è una copia parallela del progetto su cui lavorate in sicurezza senza disturbare gli altri. Nel nostro progetto usiamo 3 tipi di branch:
    - `main` → **PROTETTO.** Contiene solo la versione finale testata. **Non si modifica mai direttamente.**
    - `develop` → è il branch dove si unisce il lavoro di tutto il team. **Non si modifica mai direttamente.**
    - `feature/<nome-modulo>` → è il **vostro branch personale** (es. `feature/gpr-auth`, `feature/gdp-pantry`), staccato da `develop`. Lavorate sempre e solo qui.
- **Commit & Push:** il **Commit** salva le modifiche sul vostro PC con un messaggio descrittivo; il **Push** le carica su GitHub.
- **Pull & Pull Request (PR):** il **Pull** scarica sul vostro PC le novità fatte dagli altri; la **Pull Request** è la richiesta formale su GitHub per unire il vostro branch `feature/*` dentro `develop` dopo i controlli automatici e l'approvazione dei PM.

---

## 2. Cosa installare sul PC (una sola volta — ~10 minuti)

### 2.1 Installare Git
- **Windows:**
    1. Scarica Git da [https://git-scm.com/download/win](https://git-scm.com/download/win) e avvia l'installer.
    2. Premi sempre **Next** lasciando le impostazioni predefinite (assicurati solo che *Git from the command line* sia selezionato).
- **Mac:**
    1. Apri il Terminale e digita `git --version`.
    2. Se non è installato, macOS ti proporrà di installare gli *Xcode Command Line Tools*: accetta e attendi il completamento.
- **Verifica:** apri un terminale e scrivi `git --version`. Deve mostrare un numero di versione (es. `git version 2.4x.x`).

### 2.2 Installare Java 17 (LTS)
- Scarica **JDK 17 (Temurin 17 LTS)** da [https://adoptium.net/temurin/releases/?version=17](https://adoptium.net/temurin/releases/?version=17) (scegli il tuo sistema operativo, formato installer `.msi` per Windows o `.pkg` per Mac).
- **Verifica:** chiudi e riapri il terminale, poi esegui:
  ```bash
  java -version
  ```
  Deve indicare la versione **17**.

### 2.3 Installare VS Code e le 3 estensioni obbligatorie
1. Se non lo hai già, scarica **Visual Studio Code** da [https://code.visualstudio.com/](https://code.visualstudio.com/).
2. Apri VS Code, vai nella scheda **Extensions** (icona dei 4 quadratini a sinistra, oppure `Ctrl+Shift+X` / `Cmd+Shift+X`) e installa queste **3 estensioni**:
    - **Extension Pack for Java** (Microsoft)
    - **SonarQube for IDE** (SonarSource — controlla `camelCase`, bug e code smell mentre scrivete)
    - **Claude Code** (Anthropic)

### 2.4 Installare Claude Code (CLI)
Apri il terminale e lancia il comando per il tuo sistema operativo:
- **Mac / Linux (Terminale):**
  ```bash
  curl -fsSL [https://claude.ai/install.sh](https://claude.ai/install.sh) | bash
  ```
- **Windows (PowerShell):**
  ```powershell
  irm [https://claude.ai/install.ps1](https://claude.ai/install.ps1) | iex
  ```
*(In alternativa, se avete già Node.js installato: `npm install -g @anthropic-ai/claude-code`).*

---

## 3. Collegare GitHub a VS Code e scaricare il progetto (`C06`)

> **Nota sulle email:** su GitHub usate pure il vostro **solito account GitHub personale**. Non deve coincidere con la mail universitaria usata per Anthropic: sono due servizi completamente separati.

### Passo 3.1 — Accettare l'invito su GitHub
Controllate la vostra email (o le notifiche su [github.com](https://github.com)) e assicuratevi di aver accettato l'invito all'organizzazione **InDispensabile-Team** e al repository **C06**.

### Passo 3.2 — Collegare VS Code a GitHub
1. Apri **VS Code**.
2. In basso a sinistra clicca sull'icona **Accounts** (l'omino) → **Sign in with GitHub**.
3. Autorizza l'accesso nel browser con il tuo account GitHub.

### Passo 3.3 — Configurare il tuo nome ed email su Git
1. In VS Code apri il terminale integrato dal menu in alto: **Terminal → New Terminal**.
2. Esegui questi due comandi inserendo il tuo nome e **l'email del tuo account GitHub**:
   ```bash
   git config --global user.name "Nome Cognome"
   git config --global user.email "tua-email-github@esempio.com"
   ```

### Passo 3.4 — Scaricare (clonare) il progetto e spostarsi su `develop`
Sempre nel terminale di VS Code, scegli una cartella comoda (es. `Desktop`) e lancia:

```bash
cd Desktop
git clone [https://github.com/InDispensabile-Team/C06.git](https://github.com/InDispensabile-Team/C06.git)
cd C06
git checkout develop
```

Ora apri la cartella nel menu di VS Code: **File → Open Folder...** → seleziona la cartella **`C06`** appena scaricata.

**Verifica:** nel terminale di VS Code dentro `C06`, scrivi `git status`. Deve rispondere:
`On branch develop`

---

## 4. Preparare il Database locale (Zero MySQL) e verificare la Build

### Passo 4.1 — Creare il file di configurazione locale
Il database locale usa **H2 in modalità MySQL**: crea automaticamente i file nella cartella `data/` (già ignorata da Git) senza installare nulla.
Copia il file di esempio nel file reale locale eseguendo **uno** di questi due comandi nel terminale di VS Code:

- **Mac / Linux:**
  ```bash
  cp src/main/resources/config.properties.example src/main/resources/config.properties
  ```
- **Windows (PowerShell):**
  ```powershell
  Copy-Item src\main\resources\config.properties.example src\main\resources\config.properties
  ```

### Passo 4.2 — Testare compilazione e test automatici
Lancia il Maven Wrapper (incluso nel progetto):
- **Mac / Linux:**
  ```bash
  ./mvnw test
  ```
- **Windows:**
  ```powershell
  .\mvnw.cmd test
  ```

La prima volta impiegherà 20–40 secondi per scaricare le librerie Java. Alla fine deve comparire in verde:
**`BUILD SUCCESS`**

### Come avviare la WebApp in locale (quando svilupperete le pagine)
- **Mac / Linux:** `./mvnw package cargo:run`
- **Windows:** `.\mvnw.cmd package cargo:run`
- Apri il browser su: `http://localhost:8080/indispensabile/`
- Per fermare il server nel terminale: premi `Ctrl + C`.

---

## 5. Configurare la Chiave API di Anthropic e Claude Code

> **ATTENZIONE SICUREZZA (REPO PUBBLICO):**
> Il repository `C06` è **pubblico** ed è monitorato da **GitGuardian**.
> **NON incollate MAI** la vostra chiave API (`sk-ant-...`) dentro `config.properties`, dentro file Java o in qualsiasi file della cartella `C06`. Va salvata **solo** nelle variabili d'ambiente del vostro sistema operativo.

### Passo 5.1 — Accettare l'invito e creare la chiave
1. Controlla la tua **email universitaria** e accetta l'invito su **Anthropic Console** (`https://console.anthropic.com`).
2. Una volta dentro, guarda il menu in alto a sinistra e seleziona la **tua Area di lavoro assegnata** (es. `GPR`, `GDP`, `GIA`, `GLS`, `GEC`, `UI-Test`). **Non usare `Default`.**
3. Vai su **Chiavi API (API Keys)** → clicca **Crea chiave (Create Key)**, dagli un nome (es. `mio-pc`) e **copiala subito** (inizia con `sk-ant-...`): dopo aver chiuso la finestra non potrai più leggerla intera.

### Passo 5.2 — Salvare la chiave sul PC (una volta sola)
Sostituisci `sk-ant-LA-TUA-CHIAVE` con la chiave appena copiata:

- **Windows (PowerShell):**
  ```powershell
  setx ANTHROPIC_API_KEY "sk-ant-LA-TUA-CHIAVE"
  ```
- **Mac (Terminale — Zsh):**
  ```bash
  echo 'export ANTHROPIC_API_KEY="sk-ant-LA-TUA-CHIAVE"' >> ~/.zshrc
  source ~/.zshrc
  ```

**PASSAGGIO OBBLIGATORIO:** chiudi **completamente** VS Code e riaprilo (altrimenti non legge la nuova variabile).

### Passo 5.3 — Avviare Claude Code e rispettare le regole salva-budget
Ogni Area di lavoro ha un **tetto di spesa fisso** ($2–$3). Se usate bene Claude vi basta per tutta la settimana; se tenete chat infinite lo finite in un'ora.

1. Apri il terminale integrato di VS Code dentro `C06` e digita:
   ```bash
   claude
   ```
2. Controlla che Claude abbia caricato la piramide di agenti digitando:
   ```text
   /agents
   ```
   Dovresti vedere: `orchestrator`, `db-persistence`, `backend-logic`, `frontend-ui`, `qa-tester`, `code-reviewer`.
3. **3 Regole d'oro salva-budget (OBBLIGATORIE per tutti):**
    - Usa sempre **Sonnet**: digita `/model sonnet` all'avvio.
    - Fai **`/clear`** alla fine di **ogni singolo task** chiuso (una chat lunga rilegge tutta la cronologia a ogni messaggio e brucia credito).
    - Chiedi sempre a Claude di lavorare sul perimetro del tuo modulo usando gli agenti dedicati (`@db-persistence`, `@backend-logic`, `@frontend-ui`, `@qa-tester`, `@code-reviewer`).

---

## 6. Guida Pratica Giornaliera — Come lavorare su GitHub senza fare danni

Segui sempre questi **5 step** ogni volta che lavori sul tuo modulo:

### Step 1 — Aggiorna `develop` prima di iniziare
```bash
git checkout develop
git pull origin develop
```

### Step 2 — Crea (o apri) il tuo branch `feature/*`
- **La prima volta che inizi il modulo** (es. per GDP):
  ```bash
  git checkout -b feature/gdp-pantry
  ```
- **I giorni successivi** (quando il branch esiste già):
  ```bash
  git checkout feature/gdp-pantry
  ```

### Step 3 — Scrivi codice, testa e fai l'audit con Claude
1. Implementa il task (usando `@db-persistence`, `@backend-logic`, `@frontend-ui`).
2. Prima di committare, lancia `@qa-tester` per scrivere i test JUnit 5 (Category Partition / Mockito) e verifica che il comando `./mvnw test` (o `.\mvnw.cmd test`) dia **`BUILD SUCCESS`**.
3. Lancia `@code-reviewer` per controllare sicurezza (`ODG_01`–`ODG_06`) e regole Java (`camelCase` SonarQube).

### Step 4 — Salva e carica su GitHub (Commit & Push)
Controlla **sempre** `git status` prima di aggiungere i file (assicurati che non ci sia `config.properties` o file strani):

```bash
git status
git add .
git commit -m "feat(gdp): breve descrizione di quello che hai fatto"
git push -u origin feature/gdp-pantry
```
*(Sostituisci `gdp` e `feature/gdp-pantry` con il nome del tuo modulo).*

### Step 5 — Apri la Pull Request (PR) su GitHub
Quando il tuo task è completo e testato:
1. Vai su [https://github.com/InDispensabile-Team/C06](https://github.com/InDispensabile-Team/C06).
2. Vedrai un banner giallo in alto con il tuo branch → clicca **Compare & pull request**.
3. **CONTROLLA SEMPRE IN ALTO:**
    - `base:` deve essere **`develop`** (MAI `main`!)
    - `compare:` deve essere il tuo branch **`feature/...`**
4. Nel titolo metti una descrizione chiara e, se c'è una tessera Trello assegnata, aggiungi il suo codice tra parentesi quadre (es. `feat(gdp): aggiunta alimento in dispensa [Trello:AbCd1234]`).
5. Clicca **Create pull request**.
6. Attendi 1 minuto che i check automatici (**GitHub Actions, SonarQube Cloud, GitGuardian, Snyk**) diventino tutti **verdi**, poi avvisa i PM per la review e il merge.

---

### Pronto Soccorso Git (Errori Comuni)

| Problema | Soluzione immediata |
| :--- | :--- |
| **"Ho iniziato a scrivere codice su `develop` per sbaglio!"** | Prima di fare commit, crea subito il tuo branch: `git checkout -b feature/mio-modulo`. Le modifiche ti seguiranno sul nuovo branch. |
| **"`git push` è stato rifiutato (rejected)"** | Sul branch remoto ci sono commit più recenti. Esegui `git pull --rebase origin <tuo-branch>` e poi riprova `git push`. |
| **"Non so su quale branch mi trovo"** | Lancia `git branch` (quello con l'asterisco `*` è il branch attivo). |
| **"VS Code non riconosce `./mvnw` su Windows"** | Su Windows devi usare il backslash e `.cmd`: `.\mvnw.cmd test`. |
| **"Claude Code mi chiede il login a claude.ai invece della chiave API"** | Non hai riavviato VS Code dopo `setx` / `export`, oppure la variabile `ANTHROPIC_API_KEY` non è impostata nel terminale corrente. Verifica con `echo $ANTHROPIC_API_KEY` (Mac) o `echo $env:ANTHROPIC_API_KEY` (Windows PowerShell). |

---

## 7. Checklist Finale — Sono pronto per partire?

Prima di avvisare i PM sul gruppo, controlla di avere spuntato tutto:

- [ ] `git --version` e `java -version` (Java 17) funzionano nel terminale di VS Code.
- [ ] VS Code è collegato al mio account GitHub e ho configurato `git config --global user.name` e `user.email`.
- [ ] Ho clonato `C06`, sono su `develop` e ho copiato `config.properties.example` in `config.properties`.
- [ ] `./mvnw test` (Mac) o `.\mvnw.cmd test` (Windows) termina con **`BUILD SUCCESS`**.
- [ ] Ho accettato l'invito Anthropic con la mail universitaria e generato la mia chiave **dentro la mia Area di lavoro**.
- [ ] Ho salvato `ANTHROPIC_API_KEY` come variabile d'ambiente di sistema (MAI dentro i file del repo) e riavviato VS Code.
- [ ] Aprendo `claude` dentro `C06`, `/agents` mostra i 6 agenti del progetto e ho selezionato `/model sonnet`.

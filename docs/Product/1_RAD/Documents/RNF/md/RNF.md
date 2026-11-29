# RAD 3.3 - Requisiti Non Funzionali (Modello FURPS+)

## Contesto per gli Agenti di Sviluppo e Testing
- **Documento sorgente:** Requirement Analysis Document (RAD) — Sezione `3.3 Requisiti Non Funzionali` (`InDispensabile_Requisiti_Non_Funzionali`).
- **Scopo del file:** Definire i **10 vincoli architetturali e qualitativi** (sicurezza, usabilità, affidabilità, prestazioni, manutenibilità e compliance) che ogni componente Java, SQL e Front-End di **InDispensabile** deve rispettare e che devono essere coperti da test automatici dedicati.
- **Tracciabilità completa:** Ogni `RNF` è mappato al corrispondente Design Goal (`SDD 1.2`), Object Design Goal (`ODD 1.2`), componente `COTS` (`ODD 1.6`) e criterio di verifica.

---

## Matrice di Tracciabilità Completa (RAD → SDD → ODD → COTS)

| Categoria FURPS+ | ID RNF | Nome | Design Goal (SDD) | Object Design Goal (ODD) | Tecnologie / COTS Coinvolte |
| :--- | :--- | :--- | :---: | :---: | :--- |
| **F** — Funzionalità | `RNF_F_01` | Sicurezza Login | `DG_02` (Rank 2) | `ODG_02` | `AuthProfileControl` (`failedLoginAttempts` / lockout DB o in-memory) |
| **F** — Funzionalità | `RNF_F_02` | Complessità Password | `DG_06` (Rank 6) | `ODG_06` | Classe validatrice Java (`PasswordValidator` + regex) |
| **U** — Usabilità | `RNF_U_01` | Responsiveness | `DG_04` (Rank 4) | `ODG_04` | **Bootstrap** (HTML5/CSS3 responsive grid) |
| **U** — Usabilità | `RNF_U_02` | Accessibilità | `DG_04` (Rank 4) | `ODG_04` | **Bootstrap** Tooltips/Popovers + flag onboarding lato server |
| **R** — Reliability | `RNF_R_01` | Proprietà ACID | `DG_01` (Rank 1) | `ODG_01` | **MySQL InnoDB** + **JDBC** (`autoCommit(false)`, `commit`, `rollback`) |
| **R** — Reliability | `RNF_R_02` | Fault Tolerance | `DG_01` (Rank 1) | `ODG_01` | **Apache Tomcat** `HttpSession` + eccezioni di dominio nei Controller |
| **P** — Performance | `RNF_P_01` | Motore IA | `DG_03` (Rank 3) | `ODG_03` | `CompletableFuture` / thread asincrono + `HashMap` + API Motore IA |
| **S** — Supportabilità | `RNF_S_01` | Evoluzione Stili Alimentari | `DG_05` (Rank 5) | `ODG_05` | File esterno (`diets.json` / `.properties`) + `VARCHAR(100)` su DB |
| **+** — Constraints | `RNF_C_01` | Privacy e GDPR | `DG_02` (Rank 2) | `ODG_02` | **jBCrypt** (password) + **`javax.crypto` AES** (dati sensibili) + HTTPS |
| **+** — Constraints | `RNF_C_02` | Prevenzione Injection | `DG_02` (Rank 2) | `ODG_02` | **MySQL Connector/J** (`java.sql.PreparedStatement`) |

---

## Dettaglio Requisiti Non Funzionali e Specifiche di Implementazione

### 3.3.1 F — Funzionalità

#### `RNF_F_01` — Sicurezza Login (Anti Brute Force)
- **Descrizione RAD:** Al raggiungimento di 3 tentativi di accesso errati consecutivi (`>= 3`), il sistema deve bloccare temporaneamente l'utente per protezione contro attacchi Brute Force per una durata di $15$ minuti.
- **Direttiva di Implementazione:**
  - Tracciare per ogni `email` il numero di tentativi falliti consecutivi e il timestamp di sblocco (`lockoutUntil = now + 15 minuti`).
  - Al login andato a buon fine prima del blocco (o alla scadenza dei $15$ minuti), azzerare il contatore.
  - Restituire un'eccezione/messaggio chiaro indicando il blocco temporaneo e il tempo residuo senza rivelare se l'email esista o meno in caso di credenziali errate.
- **Criterio di Verifica (Test):** Simulare 3 login errati consecutivi (con `Clock` iniettato): il 3° attiva il blocco di 15 minuti e il 4° tentativo (anche con password corretta) devono essere rifiutati entro i $15$ minuti; avanzando il `Clock` di $15$ minuti $+ 1$ secondo, il login con password valida deve riuscire.

#### `RNF_F_02` — Complessità Password
- **Descrizione RAD:** Alla registrazione di una nuova password, il sistema deve validare la stringa richiedendo:
  - lunghezza minima di $8$ caratteri ($\ge 8$);
  - almeno una lettera maiuscola (`[A-Z]`);
  - almeno un numero (`[0-9]`);
  - almeno un carattere speciale (es. `[!@#$%^&*()_+\-=\[\]{};':"\\|,.<>/?]`).
- **Direttiva di Implementazione:**
  - Incapsulare la logica in una classe validatrice riusabile (es. `PasswordValidator`) in conformità a `ODG_06`, usata sia in registrazione (`RF_GPR_01`) sia in cambio/reset password (`RF_GPR_05`, `RF_GPR_06`).
  - In caso di violazione, rifiutare la richiesta sollevando un'eccezione/lista di errori che indichi **esattamente quali regole non sono state rispettate** (`DG_06`).
- **Criterio di Verifica (Test):** Test parametrici JUnit su password mancanti di ciascun singolo criterio (troppo corta, senza maiuscola, senza numero, senza carattere speciale) e sulla password valida di riferimento `P4ssw0rd45!` (`SC_GPR_01`).

---

### 3.3.2 U — Usabilità

#### `RNF_U_01` — Responsiveness
- **Descrizione RAD:** Su qualsiasi piattaforma di visualizzazione, il sistema deve adattare automaticamente la propria interfaccia grafica mediante un design responsive, riposizionando automaticamente gli elementi dell'interfaccia grafica.
- **Direttiva di Implementazione:**
  - Usare **Bootstrap 5** (`<meta name="viewport" content="width=device-width, initial-scale=1">`, griglia responsive `container`/`row`/`col-*`, navbar collassabile, tabelle `table-responsive`, grafici Chart.js con `responsive: true`).
- **Criterio di Verifica (Test):** Verifica rendering su viewport Desktop ($\ge 1280\text{px}$), Tablet ($768\text{px}$) e Mobile ($375\text{px}$) senza overflow orizzontale.

#### `RNF_U_02` — Accessibilità (Onboarding Guidato)
- **Descrizione RAD:** Al primo accesso, il sistema deve fornire allo User un tooltip interattivo completabile in meno di $3$ minuti.
- **Direttiva di Implementazione:**
  - Implementare un tour interattivo breve (3–5 step tramite Bootstrap Popover/Tooltip) al primo accesso (in particolare su Dashboard e Dispensa come da `UC_GDP_03`).
  - In accordo con `ODG_04`, lo stato di completamento del tutorial **non** va gestito solo via `localStorage` lato View, ma tracciato lato Controller/Model (persistente sull'utente) così da mantenere separata la logica di stato dalla presentazione.
- **Criterio di Verifica (Test):** Primo login di un nuovo utente mostra il tooltip guidato; dopo completamento o chiusura, il flag persiste e al login successivo il tutorial non ricompare automaticamente.

---

### 3.3.3 R — Reliability (Affidabilità)

#### `RNF_R_01` — Proprietà ACID
- **Descrizione RAD:** Durante l'esecuzione di operazioni di scrittura nel DB, il sistema deve garantire le proprietà ACID per evitare dati disallineati o duplicati, garantendo il rollback automatico della transazione in caso di fallimento della singola query.
- **Direttiva di Implementazione:**
  - Tutte le tabelle in `database.sql` devono usare `ENGINE=InnoDB`.
  - In `InDispensabileDAO`, ogni operazione multi-tabella (`saveWeeklyMenu`, `checkoutShoppingList`, `recordMealConsumption` + decurtazione dispensa + auto-aggiunta spesa) deve eseguire `connection.setAutoCommit(false)`, `commit()` al termine e `rollback()` nel blocco `catch`, ripristinando `autoCommit` e chiudendo le risorse nel `finally`.
- **Criterio di Verifica (Test):** Test di integrazione con fault injection (es. simulare un'eccezione SQL a metà del checkout o del consumo pasto) verificando che nessuna tabella (`Meal`, `PantryItem`, `ShoppingList`, `ExpenseRecord`, `Balance`) risulti modificata parzialmente.

#### `RNF_R_02` — Fault Tolerance
- **Descrizione RAD:** In caso di errore temporaneo di connessione, il sistema deve conservare lo stato della sessione notificando l'utente con un messaggio comprensibile senza perdita di dati.
- **Direttiva di Implementazione:**
  - Incapsulare `SQLException` e timeout di rete in eccezioni di dominio (es. `DataAccessException`, `AIServiceUnavailableException`).
  - Nei Controller, non mutare lo stato in memoria degli oggetti in `HttpSession` finché la persistenza non è confermata; in caso di errore, mantenere valida la sessione utente e restituire un messaggio comprensibile alla View (es. `"Errore di aggiornamento dispensa: riprovare"` per `UC_GIA_02`).
- **Criterio di Verifica (Test):** Simulare caduta della connessione DB durante un'operazione autenticata: l'utente rimane loggato in sessione, riceve il messaggio d'errore amichevole (nessuno stack trace esposto) e i dati di sessione restano integri.

---

### 3.3.4 P — Performance

#### `RNF_P_01` — Motore IA
- **Descrizione RAD:** Alla richiesta di generazione del piano alimentare settimanale, il sistema deve elaborare e mostrare a schermo il menu settimanale entro un tempo massimo di $30$ secondi.
- **Direttiva di Implementazione:**
  - Gestire la chiamata verso `AIEngine` in modo asincrono (AJAX/Fetch lato front-end con indicatore di caricamento + esecuzione non bloccante / `CompletableFuture` lato server con timeout configurato $\le 25$ s per lasciare margine al parsing, al filtro anti-allergeni e al salvataggio su DB).
  - Utilizzare `HashMap` in `PantryControl` e `AIPlanningFacade` per matching in tempo $O(1)$ tra ingredienti delle ricette, scorte in dispensa e allergeni (`ODG_03`).
- **Criterio di Verifica (Test):** Misurare la latenza end-to-end della chiamata `generateWeeklyPlan(userId)` (con stub/mock o API reale): risposta completa e salvataggio su DB devono concludersi in $< 30$ secondi; in caso di timeout del provider IA, scatta il flusso di errore `UC_GIA_01` (`Err. 2`).

---

### 3.3.5 S — Supportabilità (Manutenibilità)

#### `RNF_S_01` — Evoluzione Stili Alimentari
- **Descrizione RAD:** All'avvio, il sistema deve caricare l'elenco degli stili alimentari tramite un file di configurazione esterno senza richiedere la ricompilazione del codice sorgente.
- **Direttiva di Implementazione:**
  - Creare un file di configurazione esterno (es. `src/main/resources/diets.json`) letto all'avvio tramite un componente dedicato (es. `DietConfigLoader`, in linea con `ODG_05`).
  - **Allineamento critico con `database.sql`:** La colonna `WeeklyMenu.diet_preference` deve essere `VARCHAR(100) NOT NULL` (non un `ENUM` fisso su MySQL) così che l'aggiunta di un nuovo stile alimentare nel file esterno funzioni immediatamente senza modifiche allo schema SQL né ricompilazione Java.
- **Criterio di Verifica (Test):** Aggiungere un nuovo stile alimentare (es. `GLUTEN_FREE` o `PALEO`) nel file di configurazione esterno e riavviare il loader: il nuovo stile deve comparire nella lista disponibile e poter essere salvato su `WeeklyMenu` senza ricompilare il codice.

---

### 3.3.6 `+` — Constraints (Vincoli Legali e Sicurezza)

#### `RNF_C_01` — Privacy e GDPR
- **Descrizione RAD:** Al momento della memorizzazione, il sistema deve cifrare tutti i dati personali e sensibili degli utenti nel database nel pieno rispetto della normativa GDPR.
- **Direttiva di Implementazione:**
  - **Password:** hashing irreversibile con salt tramite **jBCrypt** (`BCrypt.hashpw` / `BCrypt.checkpw`), mai salvate in chiaro.
  - **Dati personali/sensibili** (es. email/dati anagrafici sensibili o note mediche/allergeni): cifratura simmetrica applicativa tramite **`javax.crypto`** (AES-GCM con chiave letta da variabile d'ambiente / configurazione sicura, mai hardcoded nel codice sorgente). Se si cifra l'email su DB, mantenere un hash deterministico indicizzato (HMAC-SHA256) per consentire la ricerca rapida in `findUserByEmail()` mantenendo il vincolo `UNIQUE`.
  - **In transito:** comunicazione client-server esclusivamente su protocollo **HTTPS** (`SDD 3.3`).
- **Criterio di Verifica (Test):** Ispezionare direttamente la riga salvata su MySQL dopo `registerUser()`: la colonna `password` deve iniziare con prefisso BCrypt (`$2a$` / `$2b$`) e i campi personali/sensibili cifrati non devono comparire in chiaro nel database.

#### `RNF_C_02` — Prevenzione Injection
- **Descrizione RAD:** Durante la fase di interazione con il database, il sistema deve prevenire vulnerabilità di tipo SQL Injection.
- **Direttiva di Implementazione:**
  - Vietare categoricamente `java.sql.Statement` e qualsiasi concatenazione di stringhe SQL in `InDispensabileDAO`.
  - Utilizzare **esclusivamente** `java.sql.PreparedStatement` con segnaposto `?` per tutti i parametri in ingresso (login, registrazione, aggiunta manuale dispensa/lista spesa, checkout, filtri economici).
- **Criterio di Verifica (Test):** Test di sicurezza automatici che inviano payload malevoli (es. `' OR '1'='1`, `zucca'; DROP TABLE PantryItem; --`) ai metodi di `AuthProfileControl`, `PantryControl` e `ShoppingListControl`, verificando che vengano trattati come testo letterale (o rifiutati dalla validazione) senza alterare le query o le tabelle del database.

# RAD 3.4.1 - Scenari del Sistema (`InDispensabile`)

## Contesto per gli Agenti di Sviluppo e Testing
- **Documento sorgente:** Requirement Analysis Document (RAD) — Sezione `3.4 Modello del Sistema / 3.4.1 Scenari`.
- **Scopo del file:** Fungere da *single source of truth* per i dati di test (fixture, seed database, input utente, messaggi UI attesi) per i test di unità (JUnit), integrazione (Controller + DAO + MySQL) e sistema/E2E.
- **Tracciabilità:** Ogni scenario è collegato ai relativi sottosistemi SDD e alle classi/metodi definiti nell'ODD (`indispensabile.logic`, `indispensabile.persistence`, `indispensabile.model`).

---

## Matrice di Tracciabilità Scenari → ODD

| Codice | Nome Scenario | Sottosistema | Attore | Classi / Metodi ODD Coinvolti |
| :--- | :--- | :--- | :--- | :--- |
| `SC_GPR_01` | Registrazione User | `AuthProfileSubsystem` | Marco (Guest) | `AuthProfileControl.registerUser()`, `setExclusions()`, `InDispensabileDAO.saveUser()` |
| `SC_GDP_02` | Modifica Manuale Dispensa | `PantrySubsystem` | Marco | `PantryControl.updateItemQuantity()` / aggiornamento `PantryItem`, `InDispensabileDAO.updatePantryItem()` |
| `SC_GDP_03` | Aggiunta Manuale Dispensa | `PantrySubsystem` | Marco | `PantryControl.addPantryItem()`, `InDispensabileDAO.savePantryItem()` |
| `SC_GIA_04` | Selezione Stile Alimentare | `AIPlanningSubsystem` | Marco | `AuthProfileControl.getDietaryProfile()`, `User.dietPreference` / `WeeklyMenu.dietPreference` (`String`, es. `"MEDITERRANEAN"` da `diets.json`) |
| `SC_GIA_05` | Impostazione Esclusioni Temporanee | `AIPlanningSubsystem` | Marco | `AuthProfileControl.setExclusions()`, `InDispensabileDAO.saveAllergens()` |
| `SC_GIA_06` | Generazione Piano Alimentare | `AIPlanningSubsystem` | Marco | `MealPlanControl.generateWeeklyPlan()` → `AIPlanningFacade` → `AIEngine` → `InDispensabileDAO` |
| `SC_GIA_07` | Registrazione Consumo Pasto | `AIPlanningSubsystem` | Marco | `MealPlanControl.recordMealConsumption()` → **Observer** (`PantryControl`, `ShoppingListControl`) |
| `SC_GLS_08` | Checkout Lista Spesa | `ShoppingListSubsystem` | Marco | `ShoppingListControl.checkoutShoppingList()`, `PantryControl`, `EconomicControl.recordExpense()` |
| `SC_GLS_09` | Aggiunta Prodotto Lista Spesa | `ShoppingListSubsystem` | Claudio | `ShoppingListControl.addItem()`, `InDispensabileDAO.saveShoppingList()` |
| `SC_GLS_10` | Rimozione Prodotto Lista Spesa | `ShoppingListSubsystem` | Luca | `ShoppingListControl.removeItem()`, `InDispensabileDAO.saveShoppingList()` |
| `SC_GEC_11` | Tracciamento Economico Spesa | `EconomicSubsystem` | Michele | `EconomicControl.recordExpense()`, `Balance.addExpense()`, `InDispensabileDAO.saveExpenseRecord()` |
| `SC_GEC_12` | Calcolo Media Mensile | `EconomicSubsystem` | Michele | `EconomicControl.getSpendingTrends()`, `calculateMonthlyAverage()`, `InDispensabileDAO.findExpensesByUser()` |

---

## Note Critiche per gli Agenti di Testing (Edge Cases nei Dati RAD)
Prima di generare suite di test automatiche basate su questi scenari, tenere presenti i seguenti vincoli:
1. **Isolamento delle Fixture (`@BeforeEach`):** Eseguire ogni scenario su uno stato pulito del database/mock. In particolare `SC_GPR_01` registra Marco con allergia a `Lattosio`, mentre `SC_GIA_07` usa una ricetta con `Panna da cucina` (`100ml`): mantenere i dataset dei due test indipendenti (oppure usare un `Clock` / profilo dedicato) per evitare conflitti con i filtri allergeni.
2. **Validazione Date di Scadenza:** In `SC_GLS_08` la data di esempio è `28/10/2026`. Se la suite viene eseguita dopo tale data, la pre-condizione `expirationDate >= LocalDate.now()` fallirebbe. Nei test automatici iniettare un `java.time.Clock` fisso oppure calcolare dinamicamente una data futura (es. `LocalDate.now().plusDays(15)`), mantenendo `28/10/2026` solo nei test con clock simulato.
3. **Allineamento Modifica Scadenza (`SC_GDP_02`):** Assicurarsi che `PantryControl` supporti sia la modifica della quantità (`updateItemQuantity`) sia la modifica della data di scadenza (`expirationDate`) di un `PantryItem` esistente.

---

## Dettaglio Scenari e Dataset di Test

### 1. `SC_GPR_01` — Registrazione User
- **Autore:** Massimo Korovskyy
- **Attore:** User non Autenticato (`Marco`)
- **Descrizione:** Marco desidera creare un nuovo account sulla webapp inserendo le proprie credenziali, i dati anagrafici di base e configurando il profilo medico-alimentare con la registrazione obbligatoria di eventuali allergie e intolleranze.

#### Flusso degli Eventi
| Step | Attore | Sistema |
| :---: | :--- | :--- |
| 1 | Marco accede al sito e clicca sul tasto **"Registrazione"**. | Il sistema mostra il modulo di registrazione richiedendo le credenziali (`Marco1@gmail.com`, `P4ssw0rd45!`). |
| 2 | Marco compila i campi con le proprie credenziali e dati personali e preme **"Continua"**. | Il sistema valida i dati e mostra la schermata per aggiungere eventuali allergie e intolleranze. |
| 3 | Marco seleziona le proprie allergie/intolleranze (`Lattosio`, `frutta secca`) e preme **"Conferma"**. | Il sistema salva le informazioni nel database, crea l'account ed effettua il login automatico reindirizzando Marco alla dashboard principale. |

#### Dati di Test & Asserzioni
- **Precondizioni:** Nessun `User` esistente con email `Marco1@gmail.com`.
- **Input:**
  - `username`: `"Marco"`
  - `email`: `"Marco1@gmail.com"`
  - `password`: `"P4ssw0rd45!"` (valida rispetto a `DG_06`/`ODG_06`: $\ge 8$ caratteri, maiuscola, numero, carattere speciale)
  - `allergens`: `["Lattosio", "frutta secca"]`
- **Risultato Atteso:**
  - Record creato in `User` con password cifrata/hashata (`jBCrypt`), mai in chiaro.
  - Due record creati in `Allergen` associati al nuovo `user_id`.
  - Record `Balance` inizializzato con `total_spent = 0.00`.
  - Sessione HTTP autenticata creata e redirect alla dashboard principale.

---

### 2. `SC_GDP_02` — Modifica Manuale Dispensa
- **Autore:** Mattia Della Sala
- **Attore:** User Autenticato (`Marco`)
- **Descrizione:** Marco ha notato di aver inserito una data di scadenza errata (`04/12/2027`) per un alimento (`zucca`). Entra quindi nella propria Dispensa e modifica la scadenza in `04/12/2026`.

#### Flusso degli Eventi
| Step | Attore | Sistema |
| :---: | :--- | :--- |
| 1 | Marco entra nella sezione **"Dispensa"**. | Il sistema mostra la lista degli elementi presenti in dispensa. |
| 2 | Marco individua l'alimento `zucca` e modifica la scadenza da `04/12/2027` a `04/12/2026`. | Il sistema apporta le modifiche su database e notifica il successo dell'operazione. |

#### Dati di Test & Asserzioni
- **Precondizioni:** Utente `Marco` autenticato; presente `PantryItem` collegato a `Food(name="zucca")` con `expirationDate = 2027-12-04`.
- **Input:** Nuova `expirationDate = 2026-12-04`.
- **Risultato Atteso:** Record `PantryItem` aggiornato su DB con `expiration_date = '2026-12-04'`; notifica di successo restituita alla GUI.

---

### 3. `SC_GDP_03` — Aggiunta Manuale Dispensa
- **Autore:** Mattia Della Sala
- **Attore:** User Autenticato (`Marco`)
- **Descrizione:** Marco desidera aggiungere un prodotto (`zucca`) appena acquistato nella dispensa. Entra nella sezione "Dispensa", clicca sul tasto di aggiunta, inserisce quantità (`500 gr`) e scadenza (`04/12/2026`) e conferma l'inserimento.

#### Flusso degli Eventi
| Step | Attore | Sistema |
| :---: | :--- | :--- |
| 1 | Marco accede alla sezione **"Dispensa"**. | Il sistema mostra la lista degli alimenti. |
| 2 | Marco clicca sul tasto apposito per inserire un nuovo alimento. | Il sistema mostra il form di inserimento del nuovo alimento. |
| 3 | Marco inserisce nome (`zucca`), quantità (`500 gr`) e scadenza (`04/12/2026`), poi preme **"Conferma"**. | Il sistema verifica la correttezza dei dati (es. quantità $> 0$ e data di scadenza $\ge$ data odierna) e inserisce l'alimento aggiornando la Dispensa. |

#### Dati di Test & Asserzioni
- **Precondizioni:** Utente `Marco` autenticato; data corrente $\le$ `2026-12-04`.
- **Input:** `foodName = "zucca"`, `quantity = 500.0`, `unitType = UnitType.GRAMS`, `expirationDate = 2026-12-04`.
- **Risultato Atteso:** Nuovo `PantryItem` salvato su DB (o quantità sommata se già presente con stessa scadenza) e visibile nella lista dispensa.

---

### 4. `SC_GIA_04` — Selezione Stile Alimentare
- **Autore:** Massimo Merola
- **Attore:** User Autenticato (`Marco`)
- **Descrizione:** Marco decide che per la settimana entrante vuole bilanciare i macronutrienti e seleziona come stile alimentare quello `"mediterranea"`.

#### Flusso degli Eventi
| Step | Attore | Sistema |
| :---: | :--- | :--- |
| 1 | Marco entra nella sezione **"Piano alimentare"**. | Il sistema mostra lo stile alimentare attualmente selezionato. |
| 2 | Marco scorre tra i tipi di dieta presenti fino a trovare **"mediterranea"** e la seleziona. | Il sistema apporta la modifica e notifica il successo dell'operazione. |

#### Dati di Test & Asserzioni
- **Precondizioni:** Utente `Marco` autenticato.
- **Input:** `dietPreference = "MEDITERRANEAN"` (`"mediterranea"`, caricato da `diets.json`).
- **Risultato Atteso:** Preferenza dietetica dell'utente aggiornata persistentemente; `AuthProfileControl.getDietaryProfile(userId)` restituisce `"MEDITERRANEAN"`.

---

### 5. `SC_GIA_05` — Impostazione Esclusioni Temporanee
- **Autore:** Massimo Korovskyy
- **Attore:** User Autenticato (`Marco`)
- **Descrizione:** Marco decide che per la settimana in corso non desidera consumare un determinato alimento (`zucca`), accedendo alle impostazioni e aggiornando le regole per il motore IA.

#### Flusso degli Eventi
| Step | Attore | Sistema |
| :---: | :--- | :--- |
| 1 | Marco effettua l'accesso alla webapp e naviga nella sezione di gestione delle preferenze alimentari / stile di vita. | Il sistema mostra le opzioni di configurazione dello stile alimentare e la sezione dedicata alle esclusioni temporanee. |
| 2 | Marco seleziona l'opzione per aggiungere un'esclusione temporanea e specifica l'ingrediente `zucca`. | Il sistema acquisisce la regola di esclusione inserita. |
| 3 | Marco preme il pulsante **"Salva modifiche"**. | Il sistema aggiorna le preferenze dell'utente nel database e mostra un messaggio di conferma, notificando che il motore IA terrà conto dell'esclusione nei prossimi piani alimentari. |

#### Dati di Test & Asserzioni
- **Precondizioni:** Utente `Marco` autenticato.
- **Input:** Esclusione temporanea `name = "zucca"`.
- **Risultato Atteso:** Esclusione salvata per l'utente; `AuthProfileControl.getUserAllergens(userId)` (o elenco esclusioni passato alla `AIPlanningFacade`) include `"zucca"`.

---

### 6. `SC_GIA_06` — Generazione Piano Alimentare
- **Autore:** Massimo Merola
- **Attore:** User Autenticato (`Marco`)
- **Descrizione:** Marco avvia la generazione del nuovo piano alimentare settimanale personalizzato tramite il motore IA.

#### Flusso degli Eventi
| Step | Attore | Sistema |
| :---: | :--- | :--- |
| 1 | Marco clicca sul pulsante **"Genera piano settimanale"**. | Il sistema genera un menu settimanale personalizzato interrogando l'IA tramite prompt precompilato in base agli alimenti presenti in dispensa (prioritizzando quelli in scadenza), allo stile alimentare selezionato, agli allergeni/intolleranze del profilo e alle eventuali esclusioni specifiche (es. `carne rossa`). |
| 2 | — | Il sistema salva le modifiche nel database e notifica il successo dell'operazione visualizzando il piano settimanale. |

#### Dati di Test & Asserzioni
- **Precondizioni:** Utente `Marco` autenticato con stile alimentare impostato, allergeni/esclusioni (es. `carne rossa`) e alimenti in dispensa (alcuni prossimi alla scadenza).
- **Flusso Architetturale (Pattern Facade):** `MealPlanControl.generateWeeklyPlan(userId)` → `AIPlanningFacade` → `AuthProfileControl` + `PantryControl` + `AIEngine` + `InDispensabileDAO.saveWeeklyMenu(menu)`.
- **Risultato Atteso:**
  - `WeeklyMenu` persistito su DB con esattamente `14` oggetti `Meal` (7 giorni × `LUNCH`/`DINNER`), ciascuno con `RecipeIngredient`.
  - Nessun ingrediente vietato (allergeni o esclusioni) presente nelle ricette.
  - Tempo di esecuzione inferiore a `30 secondi` (`DG_03`/`ODG_03`) in modalità asincrona.

---

### 7. `SC_GIA_07` — Registrazione Consumo Pasto Piano Alimentare
- **Autore:** Mario Ionel
- **Attore:** User Autenticato (`Marco`)
- **Descrizione:** Marco accede al proprio Piano Alimentare e registra come `"consumato"` il pasto `"Riso e Petto di Pollo"` con ingredienti `Petto di pollo: 200g`, `Panna da cucina: 100ml`, `Riso Basmati: 80g`. Il sistema aggiorna lo stato del pasto e decurta automaticamente le giacenze in dispensa.

#### Flusso degli Eventi
| Step | Attore | Sistema |
| :---: | :--- | :--- |
| 1 | Marco accede al proprio **"Piano alimentare"**. | Il sistema mostra il piano alimentare attivo di Marco. |
| 2 | Marco clicca sul tasto **"Consumato"** in corrispondenza del pasto `"Riso e Petto di Pollo"` (`Petto di pollo: 200g`, `Panna da cucina: 100ml`, `Riso Basmati: 80g`). | Il sistema segna `Meal.isConsumed = true` e aggiorna automaticamente la dispensa digitale scalando i quantitativi consumati (ed eventualmente aggiungendo alla lista della spesa gli ingredienti scesi a zero). |

#### Dati di Test & Asserzioni
- **Precondizioni:** Utente `Marco` autenticato; `Meal(name="Riso e Petto di Pollo", isConsumed=false)` con:
  - `RecipeIngredient`: `Petto di pollo` = `200.0` (`GRAMS`)
  - `RecipeIngredient`: `Panna da cucina` = `100.0` (`MILLILITERS`)
  - `RecipeIngredient`: `Riso Basmati` = `80.0` (`GRAMS`)
  - Giacenze sufficienti in `PantryItem` per i 3 alimenti.
- **Flusso Architetturale (Pattern Observer - Push):** `MealPlanControl.recordMealConsumption(meal)` → `notifyObservers(meal)` → `PantryControl.update(meal)` (1°) → `ShoppingListControl.update(meal)` (2°).
- **Risultato Atteso:**
  - `Meal.isConsumed == true` su DB.
  - Quantità in `PantryItem` decrementate esattamente di `200g`, `100ml`, `80g`.
  - Se un ingrediente raggiunge `0`, rimozione da `PantryItem` e inserimento automatico in `ShoppingListItem` (`RF_GDP_09`).

---

### 8. `SC_GLS_08` — Checkout Lista Spesa
- **Autore:** Mario Ionel
- **Attore:** User Autenticato (`Marco`)
- **Descrizione:** Marco effettua gli acquisti al supermercato, spunta i prodotti presi dalla Lista della Spesa, li trasferisce nella dispensa digitale inserendo quantità e nuove date di scadenza e registra l'importo totale speso.

#### Flusso degli Eventi
| Step | Attore | Sistema |
| :---: | :--- | :--- |
| 1 | Marco apre la sezione **"Lista della Spesa"**. | Il sistema mostra l'elenco dei prodotti da acquistare (`Petto di pollo`). |
| 2 | Marco scorre in fondo alla lista e clicca sul tasto **"Acquista"**. | Il sistema richiede di inserire quantità acquistata e nuova data di scadenza per ogni prodotto selezionato. |
| 3 | Marco inserisce quantità (`Petto di pollo: 400g`) e data di scadenza (`28/10/2026`), quindi conferma. | Il sistema sposta automaticamente i prodotti dalla Lista della Spesa alla Dispensa Digitale aggiornando le giacenze, li rimuove dalla lista e mostra il messaggio: `"Prodotti trasferiti con successo nella tua dispensa!"`. |
| 4 | — | Il sistema richiede a Marco di inserire il totale speso per l'acquisto appena effettuato. |
| 5 | Marco inserisce `€20,00` e preme **"Conferma"**. | Il sistema registra la spesa effettuata e notifica il successo dell'operazione. |

#### Dati di Test & Asserzioni
- **Precondizioni:** Utente `Marco` autenticato; `ShoppingList(status=ACTIVE)` contenente `ShoppingListItem(food="Petto di pollo")`.
- **Input:**
  - Prodotto acquistato: `Petto di pollo`, `quantity = 400.0` (`GRAMS`), `expirationDate = 2026-10-28` *(usare clock simulato o data futura nei test automatici)*.
  - Importo totale: `totalSpent = 20.00`.
- **Risultato Atteso (Transazione ACID `ODG_01`):**
  - `PantryItem` creato/incrementato di `400g` per `Petto di pollo`.
  - `ShoppingList` aggiornata con `status = COMPLETED`, `totalSpent = 20.00` (e item segnati come acquistati/trasferiti).
  - Nuovo `ExpenseRecord(amount=20.00)` collegato a `Balance` e `ShoppingList`; `Balance.totalSpent` incrementato di `20.00`.
  - Messaggio UI esatto: `"Prodotti trasferiti con successo nella tua dispensa!"`.

---

### 9. `SC_GLS_09` — Aggiunta di un Prodotto alla Lista della Spesa
- **Autore:** Walter Della Sala
- **Attore:** User Autenticato (`Claudio`)
- **Descrizione:** Claudio consulta la lista della spesa generata automaticamente (contenente `Latte`, `Pane Integrale`, `Pasta`, `Petto di Pollo`, `Pomodori`) e decide di aggiungere manualmente `"Pistacchi sgusciati"`.

#### Flusso degli Eventi
| Step | Attore | Sistema |
| :---: | :--- | :--- |
| 1 | Claudio accede alla sezione **"Lista della Spesa"**. | Il sistema visualizza la lista corrente: `Latte`, `Pane Integrale`, `Pasta`, `Petto di Pollo`, `Pomodori`. |
| 2 | Claudio seleziona il pulsante **"Aggiungi prodotto"**. | Il sistema mostra il campo di inserimento del nuovo prodotto. |
| 3 | Claudio inserisce `"Pistacchi sgusciati"` e conferma l'operazione. | Il sistema aggiunge `"Pistacchi sgusciati"` alla lista, salva la modifica su DB e aggiorna la visualizzazione. |
| 4 | Claudio visualizza la lista aggiornata. | Lista visualizzata: `Latte`, `Pane Integrale`, `Pasta`, `Petto di Pollo`, `Pomodori`, `Pistacchi sgusciati`. |

#### Dati di Test & Asserzioni
- **Precondizioni:** Utente `Claudio` autenticato; lista spesa attiva con 5 elementi: `["Latte", "Pane Integrale", "Pasta", "Petto di Pollo", "Pomodori"]`.
- **Input:** Nuovo prodotto `foodName = "Pistacchi sgusciati"`.
- **Risultato Atteso:** Lista persistita e visualizzata con 6 elementi contenente `"Pistacchi sgusciati"`.

---

### 10. `SC_GLS_10` — Rimozione Prodotto Lista Spesa
- **Autore:** Walter Della Sala
- **Attore:** User Autenticato (`Luca`)
- **Descrizione:** Luca consulta la lista della spesa generata automaticamente (`Latte`, `Uova`, `Riso`, `Yogurt Greco alla Vaniglia`, `Tonno in scatola`) e rimuove `"Yogurt Greco alla Vaniglia"` poiché non gradito.

#### Flusso degli Eventi
| Step | Attore | Sistema |
| :---: | :--- | :--- |
| 1 | Luca accede alla sezione **"Lista della Spesa"**. | Il sistema visualizza la lista: `Latte`, `Uova`, `Riso`, `Yogurt Greco alla Vaniglia`, `Tonno in scatola`. |
| 2 | Luca seleziona il pulsante **"Rimuovi prodotti"**. | Il sistema abilita la modalità di selezione mostrando una casella di spunta accanto a ciascun prodotto. |
| 3 | Luca seleziona `"Yogurt Greco alla Vaniglia"` e preme **"Elimina prodotti selezionati"**. | Il sistema richiede una conferma dell'operazione. |
| 4 | Luca conferma la rimozione. | Il sistema elimina `"Yogurt Greco alla Vaniglia"` dalla lista della spesa su DB e mostra la lista aggiornata: `Latte`, `Uova`, `Riso`, `Tonno in scatola`. |

#### Dati di Test & Asserzioni
- **Precondizioni:** Utente `Luca` autenticato; lista spesa attiva con 5 elementi: `["Latte", "Uova", "Riso", "Yogurt Greco alla Vaniglia", "Tonno in scatola"]`.
- **Input:** Selezione per eliminazione di `"Yogurt Greco alla Vaniglia"` + conferma modale.
- **Risultato Atteso:** Lista persistita e visualizzata con 4 elementi: `["Latte", "Uova", "Riso", "Tonno in scatola"]`; `"Yogurt Greco alla Vaniglia"` non più presente.

---

### 11. `SC_GEC_11` — Tracciamento Economico Spesa
- **Autore:** Francesco Maione
- **Attore:** User Autenticato (`Michele`)
- **Descrizione:** Michele, di ritorno dal supermercato, riceve l'invito nella dashboard a registrare l'importo totale dell'ultima spesa effettuata (`20.00 €`) per tracciare i propri costi alimentari.

#### Flusso degli Eventi
| Step | Attore | Sistema |
| :---: | :--- | :--- |
| 1 | Michele effettua l'accesso alla webapp. | Il sistema mostra la dashboard di Michele con un avviso in evidenza che invita a inserire l'importo totale dell'ultima spesa effettuata. |
| 2 | Michele preme sul tasto **"Registra Importo"**. | Il sistema lo indirizza alla pagina di inserimento dell'importo totale dell'ultima spesa. |
| 3 | Michele inserisce l'importo (`20.00 €`) e preme **"Conferma"**. | Il sistema salva l'importo (`20.00 €`) nel database in corrispondenza della spesa effettuata e mostra un messaggio di conferma a schermo. |

#### Dati di Test & Asserzioni
- **Precondizioni:** Utente `Michele` autenticato con spesa recente pendente di registrazione importo.
- **Input:** `amount = 20.00`.
- **Risultato Atteso:** Nuovo `ExpenseRecord(amount=20.00)` salvato su DB; `Balance.totalSpent` aggiornato di `+20.00`; messaggio di conferma visualizzato.

---

### 12. `SC_GEC_12` — Calcolo Media Mensile
- **Autore:** Francesco Maione
- **Attore:** User Autenticato (`Michele`)
- **Descrizione:** Michele vuole analizzare la propria spesa alimentare nell'ultimo mese (`Dicembre`) accedendo alla dashboard economica e filtrando il grafico storico.

#### Flusso degli Eventi
| Step | Attore | Sistema |
| :---: | :--- | :--- |
| 1 | Michele effettua l'accesso alla WebApp e seleziona **"Dashboard economica"**. | Il sistema preleva dal database gli importi di tutte le spese degli ultimi 6 mesi e li visualizza tramite un grafico a colonne (asse Y: importo spesa, asse X: data spesa). |
| 2 | Michele preme il tasto **"Filtra"** e seleziona **"mostra ultimo mese"** (`Dicembre`). | Il sistema elabora la richiesta e mostra a schermo il grafico a colonne che raggruppa esclusivamente le spese dell'ultimo mese (`Dicembre`). |

#### Dati di Test & Asserzioni
- **Precondizioni:** Utente `Michele` autenticato; presenti più record `ExpenseRecord` distribuiti negli ultimi 6 mesi, inclusi record nel mese di `Dicembre`.
- **Input:** Filtro temporale = `"mostra ultimo mese"` (mese target: `Dicembre`).
- **Risultato Atteso:**
  - Prima del filtro: dataset restituito copre la finestra degli ultimi 6 mesi.
  - Dopo il filtro: dataset restituito da `EconomicControl.getSpendingTrends(userId)` / `calculateMonthlyAverage(userId)` contiene solo le spese di `Dicembre`, correttamente renderizzate nel grafico a colonne (Chart.js).

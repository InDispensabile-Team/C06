cat << 'EOF' > docs/Product/1_RAD/Artifacts/UseCase/Botton/md/UseCase.md
# RAD 3.4.2.3 - Specifiche Dettagliate degli Use Case (Bottom-Level)

## Contesto per gli Agenti di Sviluppo e Testing
- **Documento sorgente:** Requirement Analysis Document (`C06_RAD v1.0.0`, data `05/11/2026`) — Sezione `3.4.2.3 Diagrammi BottomLevel` (`UC_GIA_01`, `UC_GIA_02`, `UC_GDP_03`, `UC_GLS_04`, `UC_GLS_05`, `UC_GLS_06`).
- **Scopo del file:** Fornire agli agenti i flussi completi (Main, Alternative ed Error Flows), i messaggi di errore esatti da esporre lato UI/API e i requisiti non funzionali (`RNF`) da verificare tramite test automatici.
- **File correlati:** `mid_level_use_case_diagrams.md`, `RF.md`, `RNF.md`, `SD_GIA_01_RegistrazioneConsumoPasto.md`, `SD_GLS_02_AggiuntaProdottoListaSpesa.md`, `SD_GLS_03_CheckoutListaSpesa.md`, `odd_1_7_1_facade_pattern.md`, `odd_1_7_2_observer_pattern.md`.

---

## Requisiti Critici Emersi dalle Specifiche (Checklist per l'Implementazione)
1. **Validazione Post-IA anti-allergeni con Retry (`UC_GIA_01` — Alt. 4.1–4.3):** Dopo la risposta del `Motore AI`, `AIPlanningFacade` / `AIEngine` **deve verificare lato Java** che nessun ingrediente dei 14 piatti corrisponda agli allergeni dell'utente; se rileva un allergene, deve inviare automaticamente una nuova richiesta al `Motore AI` per sostituire il piatto incriminato e rieseguire il controllo (prevedere un limite massimo di retry, es. `MAX_RETRIES = 3`, per non sforare il timeout di 30 s di `RNF_P_01`).
2. **Popup di Riepilogo prima del Consumo (`UC_GIA_02` — Passi 1–4 e Alt. 4.1–4.2):** Il clic su `"Cucinato"` non scala subito la dispensa: recupera prima gli ingredienti da DB, mostra il popup di riepilogo con i pulsanti `"Conferma Consumo"` e `"Annulla"`, ed esegue il pattern **Observer** solo alla conferma.
3. **Eliminazione Manuale Alimento Avariato (`UC_GDP_03` — Alt. 2.1):** Nella vista Dispensa prevedere un pulsante per eliminare manualmente un alimento avariato con messaggio di avvenuta eliminazione (mappato su `InDispensabileDAO.deletePantryItem()`).
4. **Tooltip Onboarding (`UC_GDP_03` — `RNF_U_02`):** Al primo accesso alla sezione Dispensa, mostrare un tooltip interattivo guidato (Bootstrap) completabile in meno di 3 minuti, tracciandone lo stato di fruizione lato server/Model (`User.onboardingCompleted`, `ODG_04`).
5. **Stringhe di Messaggio Esatte per Test UI/API:**
  - `UC_GIA_02` (Errore connessione/DB): `"Errore di aggiornamento dispensa: riprovare"`
  - `UC_GIA_02` (Ingredienti mancanti): `"Impossibile recuperare gli ingredienti: verificare la dispensa"`
  - `UC_GLS_06` (Lista vuota): `"La tua lista della spesa è vuota"`
  - `UC_GLS_04` (Lista vuota): `"La tua lista è vuota."`

---

## 1. `UC_GIA_01` (`UCD_GIA_01`) — Generazione Piano Alimentare
- **Data / Versione / Autore:** `22/10/2026` | `v1.0` | Francesco Maione (`FM`)
- **Rilevanza / Frequenza:** Elevata | 1 volta/settimana
- **Requisiti & Scenari collegati:** `RF_GIA_03` (principale), `RF_GDP_01` (`<<include>>` Monitoraggio Dispensa), `RF_GIA_01` (`<<extend>>` Selezione Stile Alimentare), `RF_GIA_02` (`<<extend>>` Impostazione Esclusioni), `SC_GIA_04`, `SC_GIA_05`, `SC_GIA_06`.
- **Attore Principale:** `UserAutenticato` (vuole far generare un nuovo piano alimentare settimanale)
- **Attori Secondari:** `Motore AI` (genera i piatti in base a preferenze, scorte ed esclusioni)
- **Descrizione:** Alla richiesta dell'utente autenticato, il sistema deve generare un piano alimentare settimanale basato sulle preferenze salvate e sugli alimenti disponibili in dispensa.
- **Entry Condition:** Lo User ha effettuato in precedenza il login.
- **Exit Condition (On Success):** Il sistema genera, salva e mostra il piano alimentare settimanale.
- **Exit Condition (On Failure):** Il sistema non riesce a generare il piano alimentare settimanale e notifica l'utente.
- **Extension Point:** `<Selezione Stile Alimentare (RF_GIA_01), Passo 1>`, `<Impostazione Esclusioni (RF_GIA_02), Passo 1>`
- **Generalization of:** N/A
- **Mapping ODD:** `MealPlanControl.generateWeeklyPlan()` → `AIPlanningFacade` → `AuthProfileControl`, `PantryControl`, `AIEngine`, `InDispensabileDAO.saveWeeklyMenu()`.

### Flusso Principale (Main Scenario)
1. **Attore:** Lo `UserAutenticato` preme sul pulsante `"Generazione Piano Alimentare"` presente nella Dashboard.
2. **Sistema:** Recupera stile alimentare, prodotti disponibili in dispensa (`<<include>>` `UC_GDP_03` / `RF_GDP_01`, priorità scadenze), preferenze e alimenti da escludere per allergie; invia tutte le informazioni strutturate al `Motore AI`.
3. **Motore AI:** Analizza le informazioni, genera i piatti per il piano alimentare settimanale e li restituisce al sistema.
4. **Sistema:** Riceve il piano settimanale dal `Motore AI`, verifica che nei piatti non siano presenti allergeni dell'utente, organizza i piatti per giorno/pasto (`WeeklyMenu` con 14 `Meal`) e mostra a schermo il piano settimanale.
5. **Attore:** Lo `UserAutenticato` visiona i pasti generati a schermo.

### Flussi Alternativi
- **Alt. 1 — Selezione Stile Alimentare (dal Passo 1):**
  - `1.1a` **Attore:** Preme sul pulsante `"Cambia Stile Alimentare"`.
  - `1.2a` **Sistema:** Rimanda alla pagina di selezione stile alimentare (`RF_GIA_01`).
- **Alt. 2 — Impostazione Esclusioni (dal Passo 1):**
  - `1.1b` **Attore:** Preme sul pulsante `"Modifica regole di esclusione"`.
  - `1.2b` **Sistema:** Rimanda alla pagina di impostazione esclusioni (`RF_GIA_02`).
- **Alt. 3 — Piatto contenente allergeni (dal Passo 4):**
  - `4.1` **Sistema:** Individua un piatto contenente un allergene durante la verifica; invia una nuova richiesta al `Motore AI` richiedendo un piatto sostitutivo e segnalando la problematica.
  - `4.2` **Motore AI:** Riceve la segnalazione, genera un nuovo piatto privo dell'allergene e lo invia al sistema.
  - `4.3` **Sistema:** Riceve il nuovo piatto, riesegue la verifica sugli allergeni e mostra a schermo i pasti della settimana.

### Flussi di Errore
- **Err. 1 — Impossibile prelevare preferenze (dal Passo 2):**
  - `2.1` **Sistema:** Non riesce a prelevare dal DB le informazioni da inviare al `Motore AI`; mostra un avviso invitando l'utente a riprovare più tardi.
- **Err. 2 — Motore AI non disponibile (dal Passo 3):**
  - `3.1` **Motore AI:** Non risponde alla chiamata del sistema (timeout / errore HTTP).
  - `3.2` **Sistema:** Rileva l'indisponibilità temporanea del `Motore AI` e mostra a schermo un avviso che invita l'utente a riprovare più tardi.

### Special Requirements
- **`RNF_P_01` (Performance):** Alla richiesta di generazione del piano alimentare settimanale, il sistema deve elaborare e mostrare a schermo il menu entro un tempo massimo di 30 secondi (gestione asincrona lato server/UI).

---

## 2. `UC_GIA_02` (`UCD_GIA_02`) — Registrazione Consumo Pasto
- **Data / Versione / Autore:** `22/10/2026` | `v1.0` | Mario Ionel (`MI`)
- **Rilevanza / Frequenza:** Elevata | 2–3 volte/giorno
- **Requisiti, Scenari & Diagrammi collegati:** `RF_GIA_04`, `RF_GDP_02` (`<<include>>` Aggiornamento Dispensa), `RF_GDP_06`, `RF_GDP_07`, `RF_GDP_08`, `RF_GDP_09` (`<<extend>>` Auto-Aggiunta a Lista Spesa), `SC_GIA_07`, `SD_GIA_01`, `AD_GIA_02`.
- **Attore Principale:** `UserAutenticato` (mantenere aggiornata la dispensa in tempo reale senza rimozioni manuali)
- **Attori Secondari:** `Motore AI` (mantenere coerenza delle scorte per i piani successivi)
- **Descrizione:** Alla conferma del consumo per un pasto pianificato, il sistema registra il pasto come `"consumato"` nel database e sincronizza la dispensa.
- **Entry Condition:** Lo `UserAutenticato` ha effettuato l'accesso e si trova nella sezione del piano alimentare settimanale.
- **Exit Condition (On Success):** Messaggio di conferma sincronizzazione visualizzato e scorte della dispensa aggiornate.
- **Exit Condition (On Failure):** Annullamento da parte dell'utente nel popup o errore di rete/DB, lasciando inalterate le quantità in dispensa.
- **Extension Point:** `<esaurimento ingrediente, RF_GDP_09>` (esteso dall'auto-aggiunta in lista spesa se la giacenza raggiunge 0).
- **Generalization of:** N/A
- **Mapping ODD:** `MealPlanControl.recordMealConsumption(meal)` → **Observer (Push)**: `PantryControl.update(meal)` (1° registrato, `RF_GDP_02`/`RF_GDP_08`) → `ShoppingListControl.update(meal)` (2° registrato, `RF_GDP_09`).

### Flusso Principale (Main Scenario)
1. **Attore:** Lo `UserAutenticato` clicca sul pulsante `"Cucinato"` relativo a un pasto pianificato.
2. **Sistema:** Recupera la ricetta e i relativi ingredienti (`RecipeIngredient`) dal database.
3. **Sistema:** Mostra a schermo l'avviso di riepilogo (`RF_GDP_06`) con l'elenco degli ingredienti e le relative dosi previste (modificabili per `RF_GDP_07`).
4. **Attore:** Verifica (ed eventualmente rettifica) l'elenco degli ingredienti e clicca sul pulsante `"Conferma Consumo"`.
5. **Sistema:** Esegue la logica inclusa di aggiornamento dispensa (`RF_GDP_02`) per sottrarre le quantità usate dalla dispensa.
6. **Sistema:** Registra lo stato del pasto come `"Consumato"` (`Meal.isConsumed = true`) nel database.
7. **Sistema:** Mostra a schermo il messaggio di conferma dell'avvenuta sincronizzazione.

### Flussi Alternativi
- **Alt. 1 — Annullamento Registrazione (dal Passo 4):**
  - `4.1` **Attore:** Clicca sul pulsante `"Annulla"` nell'avviso di riepilogo.
  - `4.2` **Sistema:** Chiude l'avviso senza apportare alcuna modifica al database della dispensa.
- **Alt. 2 — Auto-aggiunta alla lista della spesa (dal Passo 5):**
  - `5.1` **Sistema:** Se dopo il consumo la quantità di un ingrediente in dispensa risulta pari a 0 (g/ml/pezzi), esegue la funzionalità estesa `RF_GDP_08` / `RF_GDP_09`.
  - `5.2` **Sistema:** Rimuove l'alimento esaurito dalla dispensa e lo inserisce automaticamente nella Lista della Spesa attiva.

### Flussi di Errore
- **Err. 1 — Errore connessione (dal Passo 5):**
  - `5.1` **Sistema:** In caso di interruzione di connessione durante l'aggiornamento del DB, annulla la transazione (`rollback`).
  - `5.2` **Sistema:** Mostra l'avviso `"Errore di aggiornamento dispensa: riprovare"` e ripristina lo stato precedente.
- **Err. 2 — Ingredienti o Dati mancanti nel DB (dal Passo 2):**
  - `2.1` **Sistema:** Rileva che uno o più ingredienti della ricetta non sono presenti nella dispensa su DB.
  - `2.2` **Sistema:** Mostra l'avviso `"Impossibile recuperare gli ingredienti: verificare la dispensa"` e interrompe la registrazione.

### Special Requirements
- **`RNF_R_01` (Affidabilità — ACID & Rollback):** Garantire le proprietà ACID sulle scritture tra pasto e dispensa con rollback automatico in caso di fallimento.
- **`RNF_R_02` (Affidabilità — Fault Tolerance & Sessione):** In caso di errore temporaneo di connessione, preservare lo stato della sessione notificando l'utente senza perdita di dati.

---

## 3. `UC_GDP_03` (`UCD_GDP_03`) — Monitoraggio Dispensa
- **Data / Versione / Autore:** `22/10/2026` | `v1.0` | Mattia Della Sala (`MDS`)
- **Rilevanza / Frequenza:** Elevata | 2 volte/giorno
- **Requisiti, Scenari & Diagrammi collegati:** `RF_GDP_01` (principale), `RF_GDP_03` (`<<extend>>` Rettifica Manuale), `RF_GDP_04` (`<<extend>>` Aggiunta Manuale), `RF_GDP_05`, `SC_GDP_02`, `SC_GDP_03`, `AD_GDP_03`.
- **Attore Principale:** `UserAutenticato`
- **Attori Secondari:** N/A
- **Descrizione:** Su richiesta dell'utente autenticato, il sistema mostra a schermo lo stato aggiornato delle scorte presenti nella dispensa.
- **Entry Condition:** Lo `UserAutenticato` accede/si trova nella propria dispensa.
- **Exit Condition (On Success):** Gli alimenti aggiornati (con quantità e scadenze) vengono mostrati a schermo.
- **Exit Condition (On Failure):** Viene mostrato un messaggio di avviso in base all'errore riscontrato.
- **Extension Point:** `<rettifica manuale, RF_GDP_03>` (correzione giacenza/scadenza), `<aggiunta manuale, RF_GDP_04>` (caricamento manuale slegato dal checkout).
- **Generalization of:** N/A
- **Mapping ODD:** `PantryControl.getAvailableStock()`, `InDispensabileDAO.findPantryByUser()`, `deletePantryItem()`.

### Flusso Principale (Main Scenario)
1. **Attore:** Clicca sul tasto apposito ed entra nella sezione Dispensa.
2. **Sistema:** Recupera e mostra a schermo i prodotti disponibili in dispensa.

### Flussi Alternativi
- **Alt. 1 — L'utente getta un alimento avariato (dal Passo 2):**
  - `2.1` **Attore:** Clicca sul tasto di eliminazione dell'alimento avariato. **Sistema:** Elimina il `PantryItem` da DB, aggiorna la vista Dispensa e mostra un messaggio di avvenuta eliminazione del prodotto.

### Flussi di Errore
- **Err. 1 — Mancata sincronizzazione con il database (dal Passo 2):**
  - `2.1` **Sistema:** Mostra un avviso che segnala lo stato offline/non sincronizzato della Dispensa a causa di un errore con il Database.

### Special Requirements
- **`RNF_U_02` (Usabilità — Onboarding):** Al primo accesso alla sezione Dispensa, il sistema deve fornire allo User un tooltip interattivo completabile in meno di 3 minuti.

---

## 4. `UC_GLS_04` (`UCD_GLS_04`) — Consultazione Lista Spesa
- **Data / Versione / Autore:** `22/10/2026` | `v1.0` | Walter Della Sala (`WDS`)
- **Rilevanza / Frequenza:** Elevata | 2–3 volte/giorno
- **Requisiti, Scenari & Diagrammi collegati:** `RF_GLS_01`, `RF_GLS_02`, `RF_GLS_03` (`<<extend>>` `UC_GLS_05`), `RF_GLS_04` (`<<extend>>` Rimozione Prodotto), `SC_GLS_09`, `SC_GLS_10`, `AD_GLS_01`, `UI_03`.
- **Attore Principale:** `UserAutenticato` (desidera consultare e gestire la lista della spesa)
- **Attori Secondari:** N/A
- **Descrizione:** L'utente visualizza la lista della spesa generata automaticamente (fabbisogno settimanale + prodotti esauriti) e può aggiungere prodotti extra o rimuovere voci superflue.
- **Entry Condition:** Lo `UserAutenticato` ha effettuato l'accesso al sistema.
- **Exit Condition (On Success):** Lista della spesa visualizzata correttamente ed eventualmente aggiornata.
- **Exit Condition (On Failure):** Errore di lettura/aggiornamento notificato all'utente.
- **Extension Point:** `<aggiunta manuale, UC_GLS_05 / RF_GLS_03>`, `<rimozione, RF_GLS_04>`
- **Generalization of:** N/A
- **Mapping ODD:** `ShoppingListControl.getActiveShoppingList()`, esteso da `addItem()` e `removeItem()`.

### Flusso Principale (Main Scenario)
1. **Attore:** Seleziona la funzione `"Consulta Lista della Spesa"`.
2. **Sistema:** Recupera la lista della spesa aggiornata dal DB e la visualizza all'utente.
3. **Attore:** Consulta le voci presenti nella lista (sia automatiche che manuali).
4. **Sistema:** Mantiene disponibile la visualizzazione fino al termine della consultazione.

### Flussi Alternativi
- **Alt. 1 — Aggiunta di un prodotto alla lista (dal Passo 3):**
  - `3.1` **Attore:** Seleziona `"Aggiungi prodotto"`. **Sistema:** Esegue `UC_GLS_05`. **Attore:** Inserisce il nome del prodotto. **Sistema:** Aggiunge il prodotto su DB e aggiorna la vista.
- **Alt. 2 — Rimozione di una voce superflua (dal Passo 3):**
  - `3.2` **Attore:** Seleziona `"Rimuovi voce"`. **Sistema:** Esegue la rimozione (`RF_GLS_04`). **Attore:** Seleziona il prodotto da rimuovere. **Sistema:** Rimuove la voce su DB e aggiorna la vista.

### Flussi di Errore
- **Err. 1 — Lista della spesa vuota (dal Passo 2):**
  - `2.1` **Sistema:** Il database rileva 0 prodotti nella lista della spesa e mostra l'avviso `"La tua lista è vuota."`.

### Note & Special Requirements
- La lista può contenere sia prodotti generati automaticamente sia prodotti inseriti manualmente.
- Le modifiche alla lista devono essere salvate immediatamente in modo persistente; interfaccia semplice e leggibile.

---

## 5. `UC_GLS_05` (`UCD_GLS_05`) — Aggiunta Prodotto alla Lista Spesa
- **Data / Versione / Autore:** `22/10/2026` | `v1.0` | Massimo Merola (`MM`)
- **Rilevanza / Frequenza:** Media | 1 volta ogni due giorni
- **Requisiti, Scenari & Diagrammi collegati:** `RF_GLS_03`, `SC_GLS_09`, `SD_GLS_02`, `AD_GLS_01`, `UI_03`.
- **Attore Principale:** `UserAutenticato` (inserisce un prodotto nella lista per organizzare gli acquisti)
- **Attori Secondari:** N/A
- **Descrizione:** L'utente autenticato aggiunge manualmente un nuovo prodotto alla lista della spesa; il sistema valida e persiste la modifica.
- **Entry Condition:** L'utente è autenticato e accede alla gestione della lista della spesa.
- **Exit Condition (On Success):** Prodotto aggiunto alla lista della spesa e salvato in modo persistente su DB.
- **Exit Condition (On Failure):** Messaggio di errore mostrato a schermo; il prodotto non viene aggiunto se il salvataggio fallisce.
- **Extension Point:** N/A (Questo UC estende direttamente `UC_GLS_04`).
- **Generalization of:** N/A
- **Mapping ODD:** `ShoppingListControl.addItem(listId, item)` → `InDispensabileDAO.saveShoppingList()`.

### Flusso Principale (Main Scenario)
1. **Attore:** Accede alla sezione dedicata alla lista della spesa.
2. **Sistema:** Mostra la lista della spesa e rende disponibile la funzione di aggiunta nuovo prodotto.
3. **Attore:** Inserisce le informazioni richieste per identificare il prodotto e conferma l'aggiunta.
4. **Sistema:** Verifica la validità delle informazioni inserite.
5. **Sistema:** Aggiunge il prodotto alla lista e salva la modifica in modo persistente su DB.
6. **Sistema:** Conferma l'avvenuta aggiunta e aggiorna la lista visualizzata.

### Flussi Alternativi
- **Alt. 1 — Inserimento di un prodotto non valido:**
  - `1.1` **Sistema:** Rileva informazioni mancanti o non valide.
  - `1.2` **Sistema:** Mostra un messaggio di avviso richiedendo la correzione.
  - `1.3` **Attore:** Corregge i dati e invia nuovamente la richiesta.

### Flussi di Errore
- **Err. 1 — Inserimento prodotto privo di nome (dal Passo 4):**
  - `4.1` **Sistema:** Rileva che il campo testo del nome prodotto è vuoto/blank.
  - `4.2` **Sistema:** Blocca il salvataggio (sollevando/gestendo `ValidationException` / `IllegalArgumentException`).
  - `4.3` **Sistema:** Mostra un messaggio di errore informando l'utente che il prodotto non è stato aggiunto.
  - `4.4` **Attore:** Prende visione del messaggio di errore.

### Special Requirements
- **`RNF_C_02` (Sicurezza — Anti SQL Injection):** Durante l'inserimento manuale del prodotto e l'interazione con il Database, prevenire rigorosamente vulnerabilità di tipo SQL Injection tramite `PreparedStatement`.

---

## 6. `UC_GLS_06` (`UCD_GLS_06`) — CheckOut Lista Spesa
- **Data / Versione / Autore:** `22/10/2026` | `v1.0` | Massimo Korovskyy (`MK`)
- **Rilevanza / Frequenza:** Alta | 2 volte/settimana
- **Requisiti, Scenari & Diagrammi collegati:** `RF_GLS_05` (principale), `RF_GDP_04` (`<<include>>` Registrazione in Dispensa), `RF_GEC_01` (`<<include>>` Tracciamento Economico Spesa), `SC_GLS_08`, `SC_GEC_11`, `SD_GLS_03`, `UI_03`.
- **Attore Principale:** `UserAutenticato` (segnare i prodotti acquistati per memorizzarli in dispensa)
- **Attori Secondari:** N/A
- **Descrizione:** Alla conferma di acquisto della lista della spesa, il sistema svuota/completa la lista, aggiunge i prodotti acquistati con quantità e data di scadenza nella dispensa e registra il relativo prezzo.
- **Entry Condition:** Presenza di almeno un prodotto nella lista della spesa attiva.
- **Exit Condition (On Success):** Prodotti registrati nella dispensa con quantità e scadenze valide, spesa registrata e lista svuotata/completata.
- **Exit Condition (On Failure):** Errore DB con avviso di errore, oppure interruzione da parte dell'utente prima dell'inserimento dei campi obbligatori (nessun prodotto registrato in dispensa).
- **Extension Point / Generalization of:** N/A
- **Mapping ODD:** `ShoppingListControl.checkoutShoppingList()` → `PantryControl.addPantryItem()` (`RF_GDP_04`) + `EconomicControl.recordExpense()` (`RF_GEC_01`), in transazione JDBC atomica tramite `InDispensabileDAO`.

### Flusso Principale (Main Scenario)
1. **Attore:** Lo `UserAutenticato` accede alla sezione Lista della Spesa per controllare i prodotti da acquistare.
2. **Sistema:** Mostra i prodotti presenti nella lista dando la possibilità di confermare quelli acquistati.
3. **Attore:** Seleziona i prodotti acquistati e dà conferma per procedere.
4. **Sistema:** Avvia la procedura di trasferimento in dispensa e richiede l'inserimento di quantità, data di scadenza per ciascun prodotto e importo totale (`<<include>>` `RF_GDP_04` e `RF_GEC_01`).
5. **Attore:** Inserisce quantità (grammi/litri/unità) e data di scadenza di ogni prodotto (e l'importo totale speso).
6. **Sistema:** Registra i prodotti nella dispensa, svuota/aggiorna la lista della spesa, salva la spesa economica e mostra un messaggio di successo.

### Flussi Alternativi
- **Alt. 1 — Lista Vuota (dal Passo 1):**
  - `1.1` **Sistema:** Rileva che non sono presenti prodotti nella lista della spesa.
  - `1.2` **Sistema:** Mostra il messaggio `"La tua lista della spesa è vuota"` e interrompe la procedura.

### Flussi di Errore
- **Err. 1 — Errore campo vuoto o data non valida (dal Passo 5):**
  - `5.1` **Sistema:** Rileva data di scadenza vuota, formato non valido oppure data antecedente a quella odierna per uno o più prodotti.
  - `5.2` **Sistema:** Mostra un messaggio di errore a schermo e blocca il salvataggio in dispensa.
  - `5.3` **Sistema:** Richiede all'utente di correggere i dati errati o mancanti prima di consentire il completamento.
  - `5.4` **Attore:** Inserisce una data di scadenza valida e invia nuovamente la conferma.

### Special Requirements
- **`RNF_R_01` (Affidabilità — ACID & Rollback):** Scritture congiunte (dispensa, lista spesa, tracciamento economico) protette da transazione ACID con rollback automatico.
- **`RNF_C_02` (Sicurezza — Anti SQL Injection):** Prevenzione rigorosa di SQL Injection tramite `PreparedStatement` su tutte le operazioni DB.
  EOF

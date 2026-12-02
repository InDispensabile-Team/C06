# Test Case Specification (TCS) — InDispensabile (C06)

- **Riferimento:** `C06_TCS`
- **Versione:** `1.0.0`
- **Data:** `01/12/2026`
- **Corso:** Ingegneria del Software — Università degli Studi di Salerno (Prof.ssa F. Ferrucci, Prof. F. Palomba)
- **Destinatario:** Docenti di Gestione dei Progetti Software 2026/2027
- **Project Managers (Approvazione):** Michele Cillo (`MC`), Salvatore De Feo (`SDF`)

## Team & Assegnazione Use Case (1:1)

| Sviluppatore | Acronimo | Contatto | Use Case Assegnato | Classe di Test (`testCategoryPartition`) | Test Case IDs |
| :--- | :---: | :--- | :--- | :--- | :--- |
| Francesco Maione | `FM` | `f.maione20@studenti.unisa.it` | `UC_GIA_01` — Generazione Piano Alimentare | `GenerazionePianoAlimentareCPTest` | `TC_GIA_GPA_01..07` |
| Mario Ionel | `MI` | `m.ionel@studenti.unisa.it` | `UC_GIA_02` — Registrazione Consumo Pasto | `RegistrazioneConsumoPastoCPTest` | `TC_GIA_RCP_01..07` |
| Mattia Della Sala | `MDS` | `m.dellasala15@studenti.unisa.it` | `UC_GDP_03` — Monitoraggio Dispensa | `MonitoraggioDispensaCPTest` | `TC_GDP_MD_01..06` |
| Walter Della Sala | `WDS` | `w.dellasala@studenti.unisa.it` | `UC_GLS_04` — Consultazione Lista Spesa | `ConsultazioneListaSpesaCPTest` | `TC_GLS_CLS_01..05` |
| Massimo Merola | `MM` | `m.merola45@studenti.unisa.it` | `UC_GLS_05` — Aggiunta Prodotto alla Lista Spesa | `AggiuntaProdottoListaSpesaCPTest` | `TC_GLS_APLS_01..05` |
| Massimo Korovskyy | `MK` | `m.korovskyy@studenti.unisa.it` | `UC_GLS_06` — Checkout Lista Spesa | `CheckoutListaSpesaCPTest` | `TC_GLS_CHK_01..06` |

## Revision History

| Data | Versione | Descrizione | Autori |
| :--- | :---: | :--- | :--- |
| `16/11/2026` | `0.1.0` | Prima formattazione del documento TCS | `MC`, `SDF` |
| `01/12/2026` | `1.0.0` | Definizione completa Category Partition e Test Case per i 6 Use Case Bottom-Level | `FM`, `MI`, `MDS`, `WDS`, `MM`, `MK` (Revisione `MC`, `SDF`) |

---

## 1.1 Generazione Piano Alimentare (`UC_GIA_01` — `FM`)
- **Metodo target ODD:** `MealPlanControl.generateWeeklyPlan(int userId)` → `AIPlanningFacade.generateWeeklyPlan(int userId)`
- **Requisiti & Scenari:** `RF_GIA_03`, `RF_GDP_01`, `RNF_P_01` (< 30s), `ODG_03`, `ODG_05` (`diets.json`), `SC_GIA_06`.

### Categorie, Scelte e Vincoli (Category Partition)

| Parametro / Dominio | Categoria | Scelte |
| :--- | :--- | :--- |
| **ID Utente (`userId`)** — `int > 0` | Validità ID `[IU]` | `IU1`: `userId <= 0` `[errore]`<br>`IU2`: `userId > 0` `[PROPERTY_IU_OK]` |
| **Stile Alimentare (`dietPreference`)** — `String` (`diets.json`) | Validità Stile `[SA]` `[if PROPERTY_IU_OK]` | `SA1`: `null`, stringa vuota o non presente in `diets.json` `[errore]`<br>`SA2`: preferenza valida presente in `diets.json` `[PROPERTY_SA_OK]` |
| **Preferenze e Scorte (DB)** — Stato DAO | Accesso DB `[DB]` `[if PROPERTY_SA_OK]` | `DB1`: errore lettura DB (`DataAccessException`) `[errore]`<br>`DB2`: dati recuperati correttamente dal DB `[PROPERTY_DB_OK]` |
| **Motore AI (Ambiente)** — Attore esterno | Disponibilità IA `[AI]` `[if PROPERTY_DB_OK]` | `AI1`: Motore AI non disponibile OR tempo di risposta >= 30s `[errore]`<br>`AI2`: Motore AI disponibile e risposta < 30s `[PROPERTY_AI_OK]` |
| **Allergeni nei Piatti (Post-IA)** — `List<Meal>` | Allergeni `[AL]` `[if PROPERTY_AI_OK]` | `AL1`: allergene utente ancora presente dopo 3 retry (`MAX_RETRIES = 3`) `[errore]`<br>`AL2`: nessun allergene presente nei 14 piatti al 1° tentativo `[PROPERTY_AL_OK]`<br>`AL3`: allergene rilevato al 1° tentativo, sostituito correttamente entro 3 retry (`UC_GIA_01` Alt. 3) `[PROPERTY_AL_RETRY_OK]` |

### Riepilogo Test Frames (`UC_GIA_01`)

| Test Case ID | Test Frame | Oracolo Sintetico |
| :--- | :--- | :--- |
| `TC_GIA_GPA_01` | `IU1` | Errato: ID Utente non valido (`<= 0`). |
| `TC_GIA_GPA_02` | `IU2, SA1` | Errato: Stile alimentare nullo, vuoto o non presente in `diets.json`. |
| `TC_GIA_GPA_03` | `IU2, SA2, DB1` | Errato: Errore lettura DB; utente invitato a riprovare più tardi. |
| `TC_GIA_GPA_04` | `IU2, SA2, DB2, AI1` | Errato: Motore AI non disponibile oppure tempo di risposta >= 30 secondi. |
| `TC_GIA_GPA_05` | `IU2, SA2, DB2, AI2, AL1` | Errato: Salvataggio bloccato — allergene ancora presente nei piatti dopo 3 retry. |
| `TC_GIA_GPA_06` | `IU2, SA2, DB2, AI2, AL2` | Corretto: `WeeklyMenu` con 14 pasti generato, salvato e privo di allergeni. |
| `TC_GIA_GPA_07` | `IU2, SA2, DB2, AI2, AL3` | Corretto: Piatto con allergene sostituito automaticamente tramite retry entro 3 tentativi; `WeeklyMenu` sicuro salvato. |

### Schede di Dettaglio (`TC_GIA_GPA_01..07`)

#### `TC_GIA_GPA_01` — Frame: `IU1`
- **Pre-condizione:** Il DB è attivo e contiene i dati dell'utente Marco (`userId = 1`), le sue scorte (`Petto di pollo 400g`, `Riso basmati 200g`), lo stile `"MEDITERRANEAN"` e l'allergene `"Lattosio"`. Viene richiesta la generazione passando un `userId` non valido (`0`).
- **Input:** `userId = 0` (`IU1`), `dietPreference = "MEDITERRANEAN"`, DB attivo, AI disponibile (< 30s), nessun allergene.
- **Oracolo:** Impossibile generare il piano settimanale; l'operazione viene bloccata per ID utente non valido (`ValidationException` / `IllegalArgumentException`) e nessun dato viene salvato.

#### `TC_GIA_GPA_02` — Frame: `IU2, SA1`
- **Pre-condizione:** Marco (`userId = 1`) è autenticato con scorte (`Petto di pollo 400g`, `Riso basmati 200g`) e allergene `"Lattosio"`, ma lo stile alimentare salvato sul profilo è `""` (stringa vuota).
- **Input:** `userId = 1` (`IU2`), `dietPreference = ""` (`SA1`), DB attivo, AI disponibile (< 30s), nessun allergene.
- **Oracolo:** La generazione del piano settimanale non viene avviata a causa dell'assenza/invalidità dello stile alimentare (`ValidationException`); nessun dato viene modificato o salvato nel DB.

#### `TC_GIA_GPA_03` — Frame: `IU2, SA2, DB1`
- **Pre-condizione:** Marco (`userId = 1`) ha stile `"MEDITERRANEAN"` e avvia la generazione, ma il database risulta irraggiungibile durante il recupero delle scorte/preferenze.
- **Input:** `userId = 1` (`IU2`), `dietPreference = "MEDITERRANEAN"` (`SA2`), DB irraggiungibile / `DataAccessException` (`DB1`), AI disponibile (< 30s).
- **Oracolo:** Impossibile prelevare le scorte/preferenze dal database; il sistema propaga/gestisce `DataAccessException` e mostra un avviso invitando l'utente a riprovare più tardi.

#### `TC_GIA_GPA_04` — Frame: `IU2, SA2, DB2, AI1`
- **Pre-condizione:** Marco (`userId = 1`, `"MEDITERRANEAN"`, scorte e allergene `"Lattosio"` su DB) avvia la generazione, ma il Motore AI è non disponibile oppure impiega >= 30s (`RNF_P_01`).
- **Input:** `userId = 1` (`IU2`), `dietPreference = "MEDITERRANEAN"` (`SA2`), DB attivo (`DB2`), Motore AI inattivo o timeout >= 30s (`AI1`).
- **Oracolo:** La generazione viene interrotta per indisponibilità/timeout del Motore AI; nessun `WeeklyMenu` incompleto viene salvato su DB e l'utente riceve un avviso di riprovare più tardi.

#### `TC_GIA_GPA_05` — Frame: `IU2, SA2, DB2, AI2, AL1`
- **Pre-condizione:** Marco (`userId = 1`, `"MEDITERRANEAN"`, allergene `"Lattosio"`) avvia la generazione. Il Motore AI risponde entro 30s, ma per tutti e 3 i tentativi di retry restituisce piatti contenenti `"Lattosio"`.
- **Input:** `userId = 1` (`IU2`), `dietPreference = "MEDITERRANEAN"` (`SA2`), DB attivo (`DB2`), AI disponibile < 30s (`AI2`), risposta AI sempre contenente `"Lattosio"` per 3 retry (`AL1`).
- **Oracolo:** Salvataggio del piano settimanale bloccato per violazione di sicurezza allergeni (`ValidationException` / errore dominio); `InDispensabileDAO.saveWeeklyMenu()` non viene invocato.

#### `TC_GIA_GPA_06` — Frame: `IU2, SA2, DB2, AI2, AL2`
- **Pre-condizione:** Marco (`userId = 1`, `"MEDITERRANEAN"`, dispensa con `Petto di pollo 400g` e `Riso basmati 200g`, allergene `"Lattosio"`) avvia la generazione; DB e Motore AI sono disponibili (< 30s).
- **Input:** `userId = 1` (`IU2`), `dietPreference = "MEDITERRANEAN"` (`SA2`), DB attivo (`DB2`), AI disponibile < 30s (`AI2`), 14 piatti privi di `"Lattosio"` (`AL2`).
- **Oracolo:** Il sistema genera, valida, salva su DB e restituisce un `WeeklyMenu` composto esattamente da 14 `Meal` (7 giorni × `LUNCH`/`DINNER`), privo di allergeni dell'utente e prioritizzando i prodotti in scadenza.

#### `TC_GIA_GPA_07` — Frame: `IU2, SA2, DB2, AI2, AL3`
- **Pre-condizione:** Come `TC_GIA_GPA_06`, ma al 1° tentativo il Motore AI include un piatto con `"Lattosio"`; alla richiesta di sostituzione (retry 1) restituisce un piatto sostitutivo sicuro.
- **Input:** `userId = 1` (`IU2`), `dietPreference = "MEDITERRANEAN"` (`SA2`), DB attivo (`DB2`), AI disponibile < 30s (`AI2`), allergene al 1° tentativo poi sostituito entro 3 retry (`AL3`).
- **Oracolo:** `AIPlanningFacade` rileva l'allergene, invoca il retry su `AIEngine`, ri-valida i 14 piatti, salva il `WeeklyMenu` sicuro su DB e lo restituisce all'utente.

---

## 1.2 Registrazione Consumo Pasto (`UC_GIA_02` — `MI`)
- **Metodo target ODD:** `MealPlanControl.recordMealConsumption(...)` → Pattern **Observer (Push)**: 1° `PantryControl.update(meal)`, 2° `ShoppingListControl.update(meal)`
- **Requisiti & Scenari:** `RF_GIA_04`, `RF_GDP_02`, `RF_GDP_06`, `RF_GDP_07`, `RF_GDP_08`, `RF_GDP_09`, `RNF_R_01` (ACID), `RNF_R_02`, `SC_GIA_07`.

### Categorie, Scelte e Vincoli (Category Partition)

| Parametro / Dominio | Categoria | Scelte |
| :--- | :--- | :--- |
| **Stato Pasto (`meal`)** — `Meal` | Validità Pasto `[SP]` | `SP1`: `meal == null` oppure `meal.isConsumed() == true` `[errore]`<br>`SP2`: `meal != null` e `isConsumed == false` `[PROPERTY_SP_OK]` |
| **Azione Utente (`ConsumedForm`)** — Conferma popup | Scelta Conferma `[AZ]` `[if PROPERTY_SP_OK]` | `AZ1`: clic su `"Annulla"` (`confirmed == false`) `[errore]`<br>`AZ2`: clic su `"Conferma Consumo"` (`confirmed == true`) `[PROPERTY_AZ_OK]` |
| **Dosi Ingredienti** — `double > 0` | Validità Dosi `[DI]` `[if PROPERTY_AZ_OK]` | `DI1`: almeno una dose `<= 0` (es. `0g` o `-50g`) `[errore]`<br>`DI2`: tutte le dosi `> 0` `[PROPERTY_DI_OK]` |
| **Ingredienti in Dispensa (DB)** — Scorte utente | Presenza DB `[ID]` `[if PROPERTY_DI_OK]` | `ID1`: uno o più ingredienti mancanti in dispensa `[errore]`<br>`ID2`: tutti gli ingredienti presenti con giacenza sufficiente `[PROPERTY_ID_OK]` |
| **Connessione / Transazione DB** — ACID (`RNF_R_01`) | Stato Connessione `[CN]` `[if PROPERTY_ID_OK]` | `CN1`: errore connessione / `SQLException` → rollback `[errore]`<br>`CN2`: transazione completata con commit OK `[PROPERTY_CN_OK]` |
| **Giacenza Residua Post-Consumo** — `quantità - dose >= 0` | Esito Scorte `[GR]` `[if PROPERTY_CN_OK]` | `GR1`: tutte le giacenze residue `> 0` `[PROPERTY_GR_POS]`<br>`GR2`: almeno un ingrediente scende a `0` → rimozione + auto-aggiunta in lista spesa (`RF_GDP_09`) `[PROPERTY_GR_ZERO]` |

### Riepilogo Test Frames (`UC_GIA_02`)

| Test Case ID | Test Frame | Oracolo Sintetico |
| :--- | :--- | :--- |
| `TC_GIA_RCP_01` | `SP1` | Errato: Pasto nullo o già consumato (`isConsumed == true`). |
| `TC_GIA_RCP_02` | `SP2, AZ1` | Annullato: Clic su `"Annulla"` dal popup; nessuna modifica su DB. |
| `TC_GIA_RCP_03` | `SP2, AZ2, DI1` | Errato: Almeno una dose modificata `<= 0`; validazione bloccata. |
| `TC_GIA_RCP_04` | `SP2, AZ2, DI2, ID1` | Errato: Ingredienti mancanti — `"Impossibile recuperare gli ingredienti: verificare la dispensa"`. |
| `TC_GIA_RCP_05` | `SP2, AZ2, DI2, ID2, CN1` | Errato: Rollback ACID (`RNF_R_01`) — `"Errore di aggiornamento dispensa: riprovare"`. |
| `TC_GIA_RCP_06` | `SP2, AZ2, DI2, ID2, CN2, GR1` | Corretto: `isConsumed = true`, scorte scalate e tutte `> 0`, nessuna aggiunta in lista spesa. |
| `TC_GIA_RCP_07` | `SP2, AZ2, DI2, ID2, CN2, GR2` | Corretto: `isConsumed = true`, ingrediente azzerato rimosso e aggiunto automaticamente alla lista spesa (`RF_GDP_09`). |

### Schede di Dettaglio (`TC_GIA_RCP_01..07`)

#### `TC_GIA_RCP_01` — Frame: `SP1`
- **Pre-condizione:** Marco (`userId = 1`) è autenticato e tenta di registrare il pasto `"Riso e Petto di Pollo"` già marcato `isConsumed = true` (oppure `meal == null`).
- **Input:** `meal = "Riso e Petto di Pollo"` con `isConsumed = true` (`SP1`), conferma `true`, dosi `Riso: 100g, Petto di pollo: 200g`, dispensa `Riso: 500g, Pollo: 400g`, DB attivo.
- **Oracolo:** Operazione rifiutata (`ValidationException` / `IllegalStateException`); nessuna modifica a pasto, dispensa o lista della spesa.

#### `TC_GIA_RCP_02` — Frame: `SP2, AZ1`
- **Pre-condizione:** Marco (`userId = 1`) ha in programma `"Riso e Petto di Pollo"` (`isConsumed = false`) e apre il popup `ConsumedForm`.
- **Input:** `meal = "Riso e Petto di Pollo"` con `isConsumed = false` (`SP2`), azione `"Annulla"` (`AZ1`), dosi `Riso: 100g, Petto di pollo: 200g`, dispensa `Riso: 500g, Pollo: 400g`, DB attivo.
- **Oracolo:** Operazione annullata senza errori; `meal.isConsumed` rimane `false` e le quantità in dispensa restano invariate (`Riso: 500g, Pollo: 400g`).

#### `TC_GIA_RCP_03` — Frame: `SP2, AZ2, DI1`
- **Pre-condizione:** Marco (`userId = 1`) apre `ConsumedForm` per `"Riso e Petto di Pollo"` (`isConsumed = false`), rettifica una dose a `0g` (o `-50g`) e clicca `"Conferma Consumo"`.
- **Input:** `meal` con `isConsumed = false` (`SP2`), azione `"Conferma Consumo"` (`AZ2`), dosi `Riso: 100g, Petto di pollo: 0g` (`DI1`), dispensa `Riso: 500g, Pollo: 400g`, DB attivo.
- **Oracolo:** Errore di validazione (`ValidationException`); la richiesta viene bloccata prima di toccare il DB e il pasto resta non consumato.

#### `TC_GIA_RCP_04` — Frame: `SP2, AZ2, DI2, ID1`
- **Pre-condizione:** Marco (`userId = 1`) conferma `"Riso e Petto di Pollo"` (`isConsumed = false`), ma `"Petto di pollo"` è assente dalla dispensa su DB.
- **Input:** `meal` con `isConsumed = false` (`SP2`), `"Conferma Consumo"` (`AZ2`), dosi `Riso: 100g, Petto di pollo: 200g` (`DI2`), dispensa `Riso: 500g` e `Petto di pollo: ASSENTE` (`ID1`), DB attivo.
- **Oracolo:** Il sistema blocca la registrazione con messaggio esatto `"Impossibile recuperare gli ingredienti: verificare la dispensa"`; pasto non consumato e nessuna scorta modificata.

#### `TC_GIA_RCP_05` — Frame: `SP2, AZ2, DI2, ID2, CN1`
- **Pre-condizione:** Marco (`userId = 1`) conferma `"Riso e Petto di Pollo"` con tutti gli ingredienti presenti, ma durante l'aggiornamento su DB si verifica un errore SQL / perdita connessione.
- **Input:** `meal` con `isConsumed = false` (`SP2`), `"Conferma Consumo"` (`AZ2`), dosi `Riso: 100g, Petto di pollo: 200g` (`DI2`), dispensa `Riso: 500g, Pollo: 400g` (`ID2`), eccezione SQL / `DataAccessException` a metà transazione (`CN1`).
- **Oracolo:** Scatta il rollback ACID (`RNF_R_01`); stato del pasto e della dispensa completamente ripristinati e messaggio esatto `"Errore di aggiornamento dispensa: riprovare"`.

#### `TC_GIA_RCP_06` — Frame: `SP2, AZ2, DI2, ID2, CN2, GR1`
- **Pre-condizione:** Marco (`userId = 1`) ha `"Riso e Petto di Pollo"` (`isConsumed = false`) e scorte sufficienti (`Riso: 500g, Petto di pollo: 400g`).
- **Input:** `meal` con `isConsumed = false` (`SP2`), `"Conferma Consumo"` (`AZ2`), dosi `Riso: 100g, Petto di pollo: 200g` (`DI2`), dispensa `Riso: 500g, Pollo: 400g` (`ID2`), commit OK (`CN2`), giacenze residue `Riso: 400g, Pollo: 200g` (`GR1`).
- **Oracolo:** `isConsumed = true`, Observer notificati nell'ordine tassativo `PantryControl` → `ShoppingListControl`, scorte scalate a `Riso: 400g` e `Pollo: 200g`, nessuna aggiunta alla lista della spesa.

#### `TC_GIA_RCP_07` — Frame: `SP2, AZ2, DI2, ID2, CN2, GR2`
- **Pre-condizione:** Marco (`userId = 1`) ha `"Riso e Petto di Pollo"` (`isConsumed = false`) con `Riso: 500g` ed esattamente `Petto di pollo: 200g`.
- **Input:** `meal` con `isConsumed = false` (`SP2`), `"Conferma Consumo"` (`AZ2`), dosi `Riso: 100g, Petto di pollo: 200g` (`DI2`), dispensa `Riso: 500g, Pollo: 200g` (`ID2`), commit OK (`CN2`), giacenza residua `Pollo: 0g` (`GR2`).
- **Oracolo:** `isConsumed = true`, `PantryControl` scala `Riso` a `400g` e rimuove `Petto di pollo` (sceso a `0g`), poi `ShoppingListControl` aggiunge automaticamente `"Petto di pollo"` alla lista della spesa attiva (`RF_GDP_09`).

---

## 1.3 Monitoraggio Dispensa (`UC_GDP_03` — `MDS`)
- **Metodo target ODD:** `PantryControl.getAvailableStock(int userId)`, `PantryControl.getExpiringItems(int userId)`, `PantryControl.addPantryItem(...)` / `updateItemQuantity(...)`
- **Requisiti & Scenari:** `RF_GDP_01`, `RF_GDP_03`, `RF_GDP_04`, `RF_GDP_05`, `RNF_U_02`, `SC_GDP_02`, `SC_GDP_03`.
- **Nota `Clock`:** nei test automatici usare un `Clock` fisso centrato su `2026-11-30` così `<= 24h`, `< oggi` e `>= oggi` restano deterministici nel tempo.

### Categorie, Scelte e Vincoli (Category Partition)

| Parametro / Dominio | Categoria | Scelte |
| :--- | :--- | :--- |
| **ID Utente (`userId`)** — `int > 0` | Validità ID `[IU]` | `IU1`: `userId <= 0` `[errore]`<br>`IU2`: `userId > 0` `[PROPERTY_IU_OK]` |
| **Connessione DB** — Stato DAO | Sincronizzazione DB `[DB]` `[if PROPERTY_IU_OK]` | `DB1`: errore connessione / DB non sincronizzato `[errore]`<br>`DB2`: DB attivo e sincronizzato `[PROPERTY_DB_OK]` |
| **Stato Scorte Dispensa (DB)** — `List<PantryItem>` | Contenuto Scorte `[SD]` `[if PROPERTY_DB_OK]` | `SD1`: dispensa vuota (`0` elementi) `[PROPERTY_SD_EMPTY]`<br>`SD2`: dispensa popolata con almeno 1 alimento in scadenza `<= 24h` `[PROPERTY_SD_EXP]` |
| **Quantità Alimento (Add/Update)** — `double > 0` | Valore Quantità `[QT]` `[if PROPERTY_SD_EXP]` | `QT1`: `quantity <= 0` (es. `0` o `-10`) `[errore]`<br>`QT2`: `quantity > 0` `[PROPERTY_QT_OK]` |
| **Data di Scadenza (Add/Update)** — `LocalDate >= oggi` (`2026-11-30`) | Validità Data `[DS]` `[if PROPERTY_QT_OK]` | `DS1`: `expirationDate == null` OR `< oggi` (es. `2026-11-29`) `[errore]`<br>`DS2`: `expirationDate >= oggi` (es. `2026-12-04`) `[PROPERTY_DS_OK]` |

### Riepilogo Test Frames (`UC_GDP_03`)

| Test Case ID | Test Frame | Oracolo Sintetico |
| :--- | :--- | :--- |
| `TC_GDP_MD_01` | `IU1` | Errato: Operazione bloccata per ID utente non valido (`<= 0`). |
| `TC_GDP_MD_02` | `IU2, DB1` | Errato: Segnalato stato offline della Dispensa per errore di sincronizzazione DB. |
| `TC_GDP_MD_03` | `IU2, DB2, SD1` | Corretto: Dispensa vuota caricata correttamente (lista vuota, nessun errore). |
| `TC_GDP_MD_04` | `IU2, DB2, SD2, QT1` | Errato: Salvataggio rifiutato con messaggio `"Dati inseriti invalidi, riprovare"`. |
| `TC_GDP_MD_05` | `IU2, DB2, SD2, QT2, DS1` | Errato: Salvataggio rifiutato con messaggio `"Dati inseriti invalidi, riprovare"`. |
| `TC_GDP_MD_06` | `IU2, DB2, SD2, QT2, DS2` | Corretto: Dispensa caricata con alert scadenza `<= 24h` e aggiunta/aggiornamento alimento salvato su DB. |

### Schede di Dettaglio (`TC_GDP_MD_01..06`)

#### `TC_GDP_MD_01` — Frame: `IU1`
- **Pre-condizione:** Il DB è attivo, ma viene richiesta la consultazione della dispensa con un `userId` non valido (`0`).
- **Input:** `userId = 0` (`IU1`), DB sincronizzato.
- **Oracolo:** Operazione fallita per `userId` non valido (`ValidationException` / `IllegalArgumentException`); nessuna query eseguita sul DAO.

#### `TC_GDP_MD_02` — Frame: `IU2, DB1`
- **Pre-condizione:** Marco (`userId = 1`) è autenticato e accede alla Dispensa, ma il database va in errore di connessione (`DataAccessException`).
- **Input:** `userId = 1` (`IU2`), DB non sincronizzato / errore connessione (`DB1`).
- **Oracolo:** Viene propagata/gestita `DataAccessException` e segnalato lo stato offline/non sincronizzato della Dispensa.

#### `TC_GDP_MD_03` — Frame: `IU2, DB2, SD1`
- **Pre-condizione:** Marco (`userId = 1`) è autenticato, il DB è sincronizzato e non ha ancora alcun alimento salvato in dispensa (`0` record).
- **Input:** `userId = 1` (`IU2`), DB attivo e sincronizzato (`DB2`), dispensa vuota (`SD1`).
- **Oracolo:** `getAvailableStock(1)` restituisce una lista vuota `[]` senza eccezioni né errori; la sezione Dispensa viene caricata regolarmente.

#### `TC_GDP_MD_04` — Frame: `IU2, DB2, SD2, QT1`
- **Pre-condizione:** Marco (`userId = 1`) visualizza la dispensa (contenente `Petto di pollo` in scadenza entro 24h) e tenta di aggiungere/rettificare `"Zucca"` con quantità `<= 0`.
- **Input:** `userId = 1` (`IU2`), DB attivo (`DB2`), dispensa con alimento in scadenza `<= 24h` (`SD2`), `foodName = "Zucca"`, `quantity = 0.0` (`QT1`), `expirationDate = 2026-12-04`.
- **Oracolo:** Salvataggio rifiutato con `ValidationException` e messaggio `"Dati inseriti invalidi, riprovare"`; nessun record inserito o modificato su DB.

#### `TC_GDP_MD_05` — Frame: `IU2, DB2, SD2, QT2, DS1`
- **Pre-condizione:** Marco (`userId = 1`, data di riferimento `Clock = 2026-11-30`) tenta di aggiungere `"Zucca"` (`500g`) con data di scadenza passata (`2026-11-29`) o nulla.
- **Input:** `userId = 1` (`IU2`), DB attivo (`DB2`), dispensa popolata (`SD2`), `quantity = 500.0` (`QT2`), `expirationDate = 2026-11-29` (`DS1`).
- **Oracolo:** Salvataggio rifiutato con `ValidationException` e messaggio `"Dati inseriti invalidi, riprovare"`; nessun record salvato su DB.

#### `TC_GDP_MD_06` — Frame: `IU2, DB2, SD2, QT2, DS2`
- **Pre-condizione:** Marco (`userId = 1`, `Clock = 2026-11-30`) ha in dispensa `Petto di pollo` in scadenza il `2026-12-01` (`<= 24h`) e aggiunge `"Zucca"` (`500g`, scadenza `2026-12-04`).
- **Input:** `userId = 1` (`IU2`), DB attivo (`DB2`), dispensa con alimento in scadenza `<= 24h` (`SD2`), `quantity = 500.0` (`QT2`), `expirationDate = 2026-12-04` (`DS2`).
- **Oracolo:** Gli alimenti in scadenza `<= 24h` sono correttamente individuati da `getExpiringItems(1)` (`Petto di pollo`) e il nuovo `PantryItem` (`Zucca`, `500g`, `2026-12-04`) viene salvato persistentemente su DB.

---

## 1.4 Consultazione Lista Spesa (`UC_GLS_04` — `WDS`)
- **Metodo target ODD:** `ShoppingListControl.getActiveShoppingList(int userId)` e `ShoppingListControl.removeItem(int userId, int itemId)`
- **Requisiti & Scenari:** `RF_GLS_01`, `RF_GLS_02`, `RF_GLS_04`, `SC_GLS_10`, `UI_03`.

### Categorie, Scelte e Vincoli (Category Partition)

| Parametro / Dominio | Categoria | Scelte |
| :--- | :--- | :--- |
| **ID Utente (`userId`)** — `int > 0` | Validità ID `[IU]` | `IU1`: `userId <= 0` `[errore]`<br>`IU2`: `userId > 0` `[PROPERTY_IU_OK]` |
| **Connessione DB** — Stato DAO | Accesso DB `[DB]` `[if PROPERTY_IU_OK]` | `DB1`: errore lettura DB (`DataAccessException`) `[errore]`<br>`DB2`: lettura fresca OK `[PROPERTY_DB_OK]` |
| **Contenuto Lista Attiva (DB)** — Numero prodotti | Stato Lista `[CL]` `[if PROPERTY_DB_OK]` | `CL1`: lista vuota (`0` prodotti) `[errore]`<br>`CL2`: numero prodotti `>= 1` `[PROPERTY_CL_OK]` |
| **Prodotto da Rimuovere (`itemId`)** — `int > 0` presente | Presenza Voce `[PR]` `[if PROPERTY_CL_OK]` | `PR1`: `itemId <= 0` oppure assente nella lista `[errore]`<br>`PR2`: `itemId > 0` e presente nella lista `[PROPERTY_PR_OK]` |

### Riepilogo Test Frames (`UC_GLS_04`)

| Test Case ID | Test Frame | Oracolo Sintetico |
| :--- | :--- | :--- |
| `TC_GLS_CLS_01` | `IU1` | Errato: ID Utente non valido (`<= 0`). |
| `TC_GLS_CLS_02` | `IU2, DB1` | Errato: Errore lettura DB (`DataAccessException`). |
| `TC_GLS_CLS_03` | `IU2, DB2, CL1` | Errato / Vuota: Messaggio esatto `"La tua lista è vuota."`. |
| `TC_GLS_CLS_04` | `IU2, DB2, CL2, PR1` | Errato: `itemId` non valido oppure assente nella lista; nessuna rimozione. |
| `TC_GLS_CLS_05` | `IU2, DB2, CL2, PR2` | Corretto: Lista consultata e voce selezionata rimossa persistentemente da DB. |

### Schede di Dettaglio (`TC_GLS_CLS_01..05`)

#### `TC_GLS_CLS_01` — Frame: `IU1`
- **Pre-condizione:** Il DB è attivo, ma viene richiesta la consultazione della lista della spesa con `userId = 0`.
- **Input:** `userId = 0` (`IU1`), DB attivo.
- **Oracolo:** Operazione rifiutata per ID utente non valido (`ValidationException` / `IllegalArgumentException`).

#### `TC_GLS_CLS_02` — Frame: `IU2, DB1`
- **Pre-condizione:** Luca (`userId = 2`) accede alla Lista della Spesa, ma il database restituisce un errore di lettura (`DataAccessException`).
- **Input:** `userId = 2` (`IU2`), errore lettura DB (`DB1`).
- **Oracolo:** Viene sollevata/gestita `DataAccessException` e notificato l'errore di lettura all'utente.

#### `TC_GLS_CLS_03` — Frame: `IU2, DB2, CL1`
- **Pre-condizione:** Luca (`userId = 2`) è autenticato e la sua lista della spesa attiva non contiene alcun prodotto (`0` elementi).
- **Input:** `userId = 2` (`IU2`), DB attivo (`DB2`), lista attiva con `0` prodotti (`CL1`).
- **Oracolo:** Il sistema rileva `0` prodotti e mostra il messaggio esatto `"La tua lista è vuota."`.

#### `TC_GLS_CLS_04` — Frame: `IU2, DB2, CL2, PR1`
- **Pre-condizione:** Luca (`userId = 2`) consulta la propria lista attiva contenente 5 prodotti (`Latte`, `Uova`, `Riso`, `Yogurt Greco alla Vaniglia`, `Tonno in scatola`) e tenta di rimuovere un `itemId` inesistente (`999`) o `<= 0`.
- **Input:** `userId = 2` (`IU2`), DB attivo (`DB2`), lista con 5 prodotti (`CL2`), `itemId = 999` (`PR1`).
- **Oracolo:** Rimozione bloccata (`ValidationException` / esito `false`); tutti e 5 i prodotti restano intatti nella lista su DB.

#### `TC_GLS_CLS_05` — Frame: `IU2, DB2, CL2, PR2`
- **Pre-condizione:** Luca (`userId = 2`) consulta la propria lista attiva con 5 prodotti (`Latte`, `Uova`, `Riso`, `Yogurt Greco alla Vaniglia` con `itemId = 4`, `Tonno in scatola`) e conferma la rimozione di `itemId = 4`.
- **Input:** `userId = 2` (`IU2`), DB attivo (`DB2`), lista con 5 prodotti (`CL2`), `itemId = 4` (`PR2`).
- **Oracolo:** `"Yogurt Greco alla Vaniglia"` viene eliminato persistentemente dal DB; la lista aggiornata contiene esattamente 4 elementi (`Latte`, `Uova`, `Riso`, `Tonno in scatola`).

---

## 1.5 Aggiunta Prodotto alla Lista Spesa (`UC_GLS_05` — `MM`)
- **Metodo target ODD:** `ShoppingListControl.addItem(int listId, String productName, double quantity, UnitType unit)`
- **Requisiti & Scenari:** `RF_GLS_03`, `RNF_C_02` (Anti SQL Injection — `PreparedStatement`), `SC_GLS_09`.

### Categorie, Scelte e Vincoli (Category Partition)

| Parametro / Dominio | Categoria | Scelte |
| :--- | :--- | :--- |
| **Nome Prodotto** — `String` (`1..100` caratteri) | Lunghezza / Presenza `[NP]` | `NP1`: `null`, vuoto, soli spazi oppure lunghezza `> 100` `[errore]`<br>`NP2`: stringa non vuota di lunghezza `1..100` `[PROPERTY_NP_OK]` |
| **Quantità da Acquistare** — `double > 0` | Valore Quantità `[QT]` `[if PROPERTY_NP_OK]` | `QT1`: `quantity <= 0` `[errore]`<br>`QT2`: `quantity > 0` `[PROPERTY_QT_OK]` |
| **Lista Attiva (DB)** — `listId > 0` e `ACTIVE` | Stato Lista `[SL]` `[if PROPERTY_QT_OK]` | `SL1`: `listId <= 0` oppure lista assente/non `ACTIVE` su DB `[errore]`<br>`SL2`: lista attiva presente su DB `[PROPERTY_SL_OK]` |
| **Sicurezza Input (`RNF_C_02`)** — Testo standard vs payload SQL | Prevenzione Injection `[SI]` `[if PROPERTY_SL_OK]` | `SI1`: payload SQL Injection (`'; DROP TABLE shopping_list_item; --`) gestito via `PreparedStatement` `[PROPERTY_SI_SQLI]`<br>`SI2`: nome prodotto standard (`"Pistacchi sgusciati"`) `[PROPERTY_SI_STD]` |

### Riepilogo Test Frames (`UC_GLS_05`)

| Test Case ID | Test Frame | Oracolo Sintetico |
| :--- | :--- | :--- |
| `TC_GLS_APLS_01` | `NP1` | Errato: Salvataggio bloccato per nome prodotto nullo, vuoto o `> 100` caratteri. |
| `TC_GLS_APLS_02` | `NP2, QT1` | Errato: Salvataggio bloccato perché la quantità è `<= 0`. |
| `TC_GLS_APLS_03` | `NP2, QT2, SL1` | Errato: Lista della spesa non trovata o non attiva; nessun salvataggio. |
| `TC_GLS_APLS_04` | `NP2, QT2, SL2, SI1` | Sicuro (`RNF_C_02`): Nessuna SQL Injection eseguita (`PreparedStatement`); tabella `shopping_list_item` intatta su H2. |
| `TC_GLS_APLS_05` | `NP2, QT2, SL2, SI2` | Corretto: `"Pistacchi sgusciati"` aggiunto alla lista attiva e salvato persistentemente su DB. |

### Schede di Dettaglio (`TC_GLS_APLS_01..05`)

#### `TC_GLS_APLS_01` — Frame: `NP1`
- **Pre-condizione:** Claudio (`userId = 3`) ha una lista della spesa attiva (`listId = 1`) e tenta di aggiungere un prodotto con nome vuoto (`""` o stringa > 100 caratteri).
- **Input:** `productName = ""` (`NP1`), `quantity = 250.0` (`GRAMS`), `listId = 1` (`ACTIVE`).
- **Oracolo:** Salvataggio bloccato (`ValidationException`) per nome prodotto non valido; la lista su DB resta invariata.

#### `TC_GLS_APLS_02` — Frame: `NP2, QT1`
- **Pre-condizione:** Claudio (`userId = 3`) ha una lista attiva (`listId = 1`) e inserisce un nome valido con quantità negativa (`-10`).
- **Input:** `productName = "Pistacchi sgusciati"` (`NP2`), `quantity = -10.0` (`QT1`), `listId = 1` (`ACTIVE`).
- **Oracolo:** Salvataggio bloccato (`ValidationException`) perché la quantità è minore o uguale a zero; nessun inserimento su DB.

#### `TC_GLS_APLS_03` — Frame: `NP2, QT2, SL1`
- **Pre-condizione:** Claudio tenta di aggiungere un prodotto indicando una lista inesistente (`listId = 999`).
- **Input:** `productName = "Pistacchi sgusciati"` (`NP2`), `quantity = 1.0` (`QT2`), `listId = 999` (`SL1`).
- **Oracolo:** Lista della spesa non trovata (`ValidationException` / `DataAccessException`); nessun salvataggio effettuato.

#### `TC_GLS_APLS_04` — Frame: `NP2, QT2, SL2, SI1`
- **Pre-condizione:** Claudio ha una lista attiva (`listId = 1`) su DB H2 in-memory e inserisce un payload SQL Injection come nome prodotto.
- **Input:** `productName = "'; DROP TABLE shopping_list_item; --"` (`NP2, SI1`), `quantity = 1.0` (`QT2`), `listId = 1` (`SL2`).
- **Oracolo:** Grazie a `PreparedStatement` (`RNF_C_02`), nessuna SQL Injection viene eseguita: il testo è trattato come semplice stringa letterale (o rifiutato in validazione) e la tabella `shopping_list_item` risulta integra con i record precedenti intatti.

#### `TC_GLS_APLS_05` — Frame: `NP2, QT2, SL2, SI2`
- **Pre-condizione:** Claudio (`userId = 3`) ha una lista della spesa attiva (`listId = 1`) contenente 5 prodotti (`Latte`, `Pane Integrale`, `Pasta`, `Petto di Pollo`, `Pomodori`) e inserisce `"Pistacchi sgusciati"`.
- **Input:** `productName = "Pistacchi sgusciati"` (`NP2, SI2`), `quantity = 1.0` (`QT2`), `listId = 1` (`SL2`).
- **Oracolo:** Il prodotto `"Pistacchi sgusciati"` viene aggiunto alla lista e salvato persistentemente su DB; la lista contiene ora 6 prodotti.

---

## 1.6 Checkout Lista Spesa (`UC_GLS_06` — `MK`)
- **Metodo target ODD:** `ShoppingListControl.checkoutShoppingList(...)` → `PantryControl.addPantryItem()` + `EconomicControl.recordExpense()` in transazione ACID tramite `InDispensabileDAO`
- **Requisiti & Scenari:** `RF_GLS_05`, `RF_GDP_04`, `RF_GEC_01`, `RNF_R_01` (ACID), `RNF_C_02`, `SC_GLS_08`, `SC_GEC_11`.
- **Nota `Clock`:** usare un `Clock` fisso centrato su `2026-10-15` (così la scadenza `2026-10-28` dello scenario `SC_GLS_08` è valida e `2026-10-10` è scaduta).

### Categorie, Scelte e Vincoli (Category Partition)

| Parametro / Dominio | Categoria | Scelte |
| :--- | :--- | :--- |
| **Stato Lista Attiva (DB)** — `ShoppingList` (`ACTIVE`) | Stato Lista `[SL]` | `SL1`: lista assente, non `ACTIVE` o vuota (`0` prodotti) `[errore]`<br>`SL2`: lista `ACTIVE` con `>= 1` prodotti selezionati `[PROPERTY_SL_OK]` |
| **Quantità Acquistata** — `double > 0` | Valore Quantità `[QT]` `[if PROPERTY_SL_OK]` | `QT1`: `quantity <= 0` (es. `0` o `-200`) `[errore]`<br>`QT2`: `quantity > 0` (es. `400.0`) `[PROPERTY_QT_OK]` |
| **Data di Scadenza** — `LocalDate >= oggi` (`2026-10-15`) | Validità Scadenza `[DS]` `[if PROPERTY_QT_OK]` | `DS1`: `expirationDate == null` OR `< oggi` (es. `2026-10-10`) `[errore]`<br>`DS2`: `expirationDate >= oggi` (es. `2026-10-28`) `[PROPERTY_DS_OK]` |
| **Importo Totale Speso** — `double >= 0` | Validità Importo `[IM]` `[if PROPERTY_DS_OK]` | `IM1`: `totalSpent < 0` (es. `-5.00`) `[errore]`<br>`IM2`: `totalSpent >= 0` (es. `20.00`) `[PROPERTY_IM_OK]` |
| **Transazione DB ACID (`RNF_R_01`)** — Commit multi-tabella | Stato Transazione `[CN]` `[if PROPERTY_IM_OK]` | `CN1`: errore SQL durante la scrittura multi-tabella → rollback `[errore]`<br>`CN2`: commit atomico riuscito su `shopping_list`, `pantry_item`, `expense_record`, `balance` `[PROPERTY_CN_OK]` |

### Riepilogo Test Frames (`UC_GLS_06`)

| Test Case ID | Test Frame | Oracolo Sintetico |
| :--- | :--- | :--- |
| `TC_GLS_CHK_01` | `SL1` | Errato: Procedura interrotta — `"La tua lista della spesa è vuota"`. |
| `TC_GLS_CHK_02` | `SL2, QT1` | Errato: Quantità acquistata `<= 0`; checkout bloccato, nessun trasferimento. |
| `TC_GLS_CHK_03` | `SL2, QT2, DS1` | Errato: Data di scadenza nulla o precedente a oggi; checkout bloccato. |
| `TC_GLS_CHK_04` | `SL2, QT2, DS2, IM1` | Errato: Importo totale negativo; checkout bloccato, nessun salvataggio. |
| `TC_GLS_CHK_05` | `SL2, QT2, DS2, IM2, CN1` | Errato: Rollback ACID (`RNF_R_01`); lista resta `ACTIVE`, nessuna modifica a dispensa né bilancio. |
| `TC_GLS_CHK_06` | `SL2, QT2, DS2, IM2, CN2` | Corretto: `"Prodotti trasferiti con successo nella tua dispensa!"`; `ShoppingList=COMPLETED`, `PantryItem` +400g, `ExpenseRecord` 20.00€, `Balance` aggiornato. |

### Schede di Dettaglio (`TC_GLS_CHK_01..06`)

#### `TC_GLS_CHK_01` — Frame: `SL1`
- **Pre-condizione:** Marco (`userId = 1`) accede al checkout ma la sua lista della spesa attiva non contiene prodotti (`0` item).
- **Input:** Lista spesa attiva vuota (`SL1`).
- **Oracolo:** Il sistema blocca la procedura e restituisce il messaggio esatto `"La tua lista della spesa è vuota"`; nessuna modifica a dispensa o bilancio.

#### `TC_GLS_CHK_02` — Frame: `SL2, QT1`
- **Pre-condizione:** Marco (`userId = 1`) ha una lista attiva contenente `"Petto di pollo"` e avvia il checkout inserendo quantità `0g`.
- **Input:** Lista attiva con `"Petto di pollo"` (`SL2`), `quantity = 0.0` (`QT1`), `expirationDate = 2026-10-28`, `totalSpent = 20.00`.
- **Oracolo:** Validazione fallita (`ValidationException`); nessun prodotto trasferito in dispensa, lista ancora `ACTIVE`, nessuna spesa registrata.

#### `TC_GLS_CHK_03` — Frame: `SL2, QT2, DS1`
- **Pre-condizione:** Marco (`userId = 1`, `Clock = 2026-10-15`) avvia il checkout per `"Petto di pollo"` (`400g`), inserendo una data di scadenza antecedente a oggi (`2026-10-10`) o vuota.
- **Input:** Lista attiva con `"Petto di pollo"` (`SL2`), `quantity = 400.0` (`QT2`), `expirationDate = 2026-10-10` (`DS1`), `totalSpent = 20.00`.
- **Oracolo:** Validazione fallita (`ValidationException`) per data di scadenza non valida/passata; salvataggio in dispensa e spesa bloccati.

#### `TC_GLS_CHK_04` — Frame: `SL2, QT2, DS2, IM1`
- **Pre-condizione:** Marco (`userId = 1`, `Clock = 2026-10-15`) inserisce quantità (`400g`) e scadenza (`2026-10-28`) valide, ma un importo totale negativo (`-5.00 €`).
- **Input:** Lista attiva con `"Petto di pollo"` (`SL2`), `quantity = 400.0` (`QT2`), `expirationDate = 2026-10-28` (`DS2`), `totalSpent = -5.00` (`IM1`).
- **Oracolo:** Validazione fallita (`ValidationException`) per importo negativo; nessuno stato alterato su DB.

#### `TC_GLS_CHK_05` — Frame: `SL2, QT2, DS2, IM2, CN1`
- **Pre-condizione:** Marco (`userId = 1`, `Clock = 2026-10-15`) conferma il checkout con tutti i dati validi, ma durante il salvataggio di `ExpenseRecord` / `Balance` si verifica un'eccezione SQL.
- **Input:** Lista attiva (`SL2`), `quantity = 400.0` (`QT2`), `expirationDate = 2026-10-28` (`DS2`), `totalSpent = 20.00` (`IM2`), fallimento SQL a metà transazione (`CN1`).
- **Oracolo:** Rollback ACID completo (`RNF_R_01`): `ShoppingList` resta `ACTIVE`, nessun `PantryItem` aggiunto, nessun `ExpenseRecord` inserito e `Balance.totalSpent` invariato.

#### `TC_GLS_CHK_06` — Frame: `SL2, QT2, DS2, IM2, CN2`
- **Pre-condizione:** Marco (`userId = 1`, `Clock = 2026-10-15`, `Balance.totalSpent = 0.00`) ha in lista attiva `"Petto di pollo"` e completa il checkout.
- **Input:** Lista attiva (`SL2`), `Petto di pollo` `quantity = 400.0` `GRAMS` (`QT2`), `expirationDate = 2026-10-28` (`DS2`), `totalSpent = 20.00` (`IM2`), transazione DB OK (`CN2`).
- **Oracolo:** Commit atomico riuscito: `PantryItem` creato/incrementato di `400g` (scadenza `2026-10-28`), `ShoppingList.status = COMPLETED` con `totalSpent = 20.00`, nuovo `ExpenseRecord(amount = 20.00)` collegato alla lista, `Balance.totalSpent` incrementato a `20.00`, messaggio di conferma `"Prodotti trasferiti con successo nella tua dispensa!"`.

# RAD 3.4.4.3 - Activity Diagrams (`AD_GLS_01`, `AD_GIA_02`, `AD_GDP_03`)

## Contesto per gli Agenti di Sviluppo e Testing
- **Documento sorgente:** Requirement Analysis Document (RAD) — Modello Comportamentale (Activity Diagrams: `AD_GDP_03_Dispensa`, `AD_GIA_02_RegistrazioneConsumoPasto`, `AD_GLS_01_ListaSpesa`).
- **Scopo del file:** Definire i flussi operativi end-to-end (ramificazioni decisionali, cicli utente, percorsi di errore e messaggi di notifica) per guidare l'implementazione dei Controller (`indispensabile.logic`), delle Servlet/JSP o API front-end e dei test di integrazione/E2E.

---

## Messaggi UI Esatti e Vincoli di Flusso Estratti
1. **`AD_GDP_03` (Gestione Dispensa):**
   - Errore validazione in aggiunta/modifica: `"Dati inseriti invalidi, riprovare"` (annulla l'operazione senza modificare il database e riporta alla pagina Dispensa).
   - Tutte e tre le operazioni (`Aggiungi prodotto`, `Modifica prodotto`, `Elimina prodotto`) mostrano un avviso di completata operazione in caso di successo; alla chiusura dell'avviso l'utente viene riportato alla pagina della Dispensa aggiornata.
   - Nota implementativa: in `Modifica prodotto` il form espone `Nome`, `Data di scadenza` e `Quantità` (allineare `PantryControl` e `InDispensabileDAO.updatePantryItem()` affinché supportino l'aggiornamento completo dei campi del `PantryItem`).
2. **`AD_GIA_02` (Registrazione Consumo Pasto):**
   - Il pulsante `"Cucinato"` apre il popup di verifica/rettifica dosi (`ConsumedForm`) con scelta `"Annulla"` (chiude senza modifiche su DB) o `"Conferma"`.
   - Errore connessione/verifica DB: rollback completo della transazione (`RNF_R_01` / `ODG_01`) e messaggio `"Errore di aggiornamento dispensa: riprovare."`.
   - Controllo post-decurtazione: se `quantità == 0` (implementare difensivamente `<= 0`), aggiunge automaticamente il prodotto alla Lista della Spesa tramite il 2° Observer (`ShoppingListControl`).
3. **`AD_GLS_01` (Gestione Lista della Spesa):**
   - Controllo iniziale su `ListSize`: se `ListSize == 0`, mostra avviso `"lista vuota"` (allineato a `"La tua lista è vuota."` in `UC_GLS_04`) e consente comunque di scegliere `"Aggiungere prodotto"` oppure uscire.
   - Se `ListSize > 0`, consente `"Rimuovi prodotti"`, `"Aggiungere prodotto"` o `"esci"`.
   - Dopo ogni aggiornamento della lista (`Aggiornare dati lista`), il flusso supporta la continuazione ciclica (`Continua operazione` → ricontrolla stato lista su DB).

---

## 1. `AD_GDP_03` — Gestione Dispensa (`AD_GDP_03_Dispensa`)
- **Mapping ODD:** `PantryGUI` ↔ `PantryControl` (`addPantryItem`, `updateItemQuantity`/update item, `removeDepletedItem`) ↔ `InDispensabileDAO`.
- **Casi d'uso / Scenari collegati:** `UC_GDP_03`, `RF_GDP_01`, `RF_GDP_03`, `RF_GDP_04`, `SC_GDP_02`, `SC_GDP_03`.

```plantuml
@startuml
title AD_GDP_03: Gestione Dispensa
skinparam shadowing false
skinparam defaultFontName Arial

|User Autenticato|
start
:Accede alla sua Dispensa;

if (Azione User Autenticato) then (Aggiungi)
    :Clicca "Aggiungi prodotto";
    |Sistema|
    :Mostra un Form di inserimento di\nNome, Data di scadenza e quantità;
    |User Autenticato|
    :Clicca il Tasto "Conferma";
    |Sistema|
    if (Controllo Superato?) then (No)
        :Annulla l'operazione e mostra un\navviso di errore:\n"Dati inseriti invalidi, riprovare";
    else (Sì)
        :Aggiunge il prodotto, aggiorna la\nDispensa e mostra un avviso di\ncompletata operazione;
        |User Autenticato|
        :Chiude l'avviso;
    endif
elseif (Modifica)
    |User Autenticato|
    :Clicca "Modifica prodotto";
    |Sistema|
    :Mostra un Form per modificare\nNome, Data di scadenza e quantità;
    |User Autenticato|
    :Clicca il Tasto "Conferma";
    |Sistema|
    if (Controllo Superato?) then (No)
        :Annulla l'operazione e mostra un\navviso di errore:\n"Dati inseriti invalidi, riprovare";
    else (Sì)
        :Modifica il prodotto, aggiorna la\nDispensa e mostra un avviso di\ncompletata operazione;
        |User Autenticato|
        :Chiude l'avviso;
    endif
else (Elimina)
    |User Autenticato|
    :Clicca "Elimina prodotto";
    |Sistema|
    :Elimina il prodotto e aggiorna la\nDispensa mostrando un avviso di\ncompletata operazione;
    |User Autenticato|
    :Chiude l'avviso;
endif

|Sistema|
:Riporta l'Utente alla pagina della\nDispensa aggiornata;
stop
@enduml
```

---

## 2. `AD_GIA_02` — Registrazione Consumo Pasto (`AD_GIA_02_RegistrazioneConsumoPasto`)
- **Mapping ODD:** `AIPlanningGUI` ↔ `MealPlanControl` (`ConcreteSubject`) → **Observer (Push)**: `PantryControl` (1°) → `ShoppingListControl` (2°) ↔ `InDispensabileDAO` (transazione ACID).
- **Casi d'uso / Scenari / Sequence collegati:** `UC_GIA_02`, `SC_GIA_07`, `SD_GIA_01`, `RF_GDP_02`, `RF_GDP_06`, `RF_GDP_07`, `RF_GDP_08`, `RF_GDP_09`.

```plantuml
@startuml
title AD_GIA_02: Registrazione Consumo Pasto
skinparam shadowing false
skinparam defaultFontName Arial

|Utente|
start
:Seleziona il pasto dal\npiano alimentare;
:Preme sul tasto "Cucinato";

|Sistema|
:Recupera la ricetta dal database e\nmostra un popup che chiede di\nverificare le dosi;

|Utente|
:Verifica le dosi proposte ed\neventualmente modifica le dosi;

if (Azione utente) then (Annulla)
    |Sistema|
    :Il popup viene chiuso e\nnon avvengono modifiche\nnella dispensa;
    stop
else (Conferma)
    |Utente|
    :Conferma il consumo\ndi quel piatto;
    |Sistema|
    :Effettua la connessione al database e\nverifica se i prodotti sono presenti\nin dispensa;
    if (Controllo superato?) then (No [errore di connessione])
        :Annulla tutte le operazioni effettuate\ne ripristina lo stato precedente;
        :Mostra messaggio\n"Errore di aggiornamento dispensa: riprovare.";
        stop
    else (Sì)
        :Salva i dati del consumo;
        :Scala la quantità dei prodotti\nnella dispensa digitale;
        if (Il prodotto è terminato?) then (sì [quantità == 0])
            :Aggiunge il prodotto\nalla lista della spesa;
        else (no [quantità > 0])
        endif
        :Mostra la notifica di conferma;
        |Utente|
        :Chiude la notifica;
        |Sistema|
        :Riporta l'utente alla pagina\ndel piano alimentare;
        stop
    endif
endif
@enduml
```

---

## 3. `AD_GLS_01` — Gestione Lista della Spesa (`AD_GLS_01_ListaSpesa`)
- **Mapping ODD:** `ShoppingListGUI` ↔ `ShoppingListControl` (`getActiveShoppingList`, `addItem`, `removeItem`) ↔ `InDispensabileDAO`.
- **Casi d'uso / Scenari / Sequence collegati:** `UC_GLS_04`, `UC_GLS_05`, `RF_GLS_01`–`04`, `SC_GLS_09`, `SC_GLS_10`, `SD_GLS_02`.

```plantuml
@startuml
title AD_GLS_01: Gestione Lista della Spesa
skinparam shadowing false
skinparam defaultFontName Arial

start
:Consultare lista della spesa;

repeat
    :Verifica stato lista;
    if (Lista contiene prodotti?) then ([ListSize == 0])
        :Mostra ack "lista vuota";
        if (Scelta operazione) then (scelta = aggiungi)
            :Aggiungere prodotto;
        else (esci)
            stop
        endif
    else ([ListSize > 0])
        :Mostra lista;
        if (Scelta operazione) then (scelta = rimuovi)
            :Rimuovi prodotti;
        elseif (scelta = aggiungi)
            :Aggiungere prodotto;
        else (scelta = esc)
            stop
        endif
    endif
    :Aggiornare dati lista;
repeat while (Continua operazione?) is (Sì) not (No / esci)

stop
@enduml
```
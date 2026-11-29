# RAD 3.4.4.2 - StateChart Diagrams (`SCD_GDP`, `SCD_GIA`, `SCD_GLS`)

## Contesto per gli Agenti di Sviluppo e Testing
- **Documento sorgente:** Requirement Analysis Document (RAD) — Modello Comportamentale a Stati (`SCD_GDP_ProdottoInDispensa`, `SCD_GIA_PianoAlimentare`, `SCD_GLS_ProdottoAcquistato`).
- **Scopo del file:** Definire il ciclo di vita formale, le guardie di transizione (`[condizione]`) e gli effetti collaterali (`/azione`) delle entità di dominio critiche (`PantryItem`, `Meal`, `ShoppingListItem`) per implementare correttamente invarianti, validazioni e test di transizione di stato.

---

## Note Critiche di Allineamento Stati (RAD → ODD / DB)
1. **`SCD_GDP_ProdottoInDispensa` (`PantryItem`):**
   - Le guardie di consumo sono: `[quantitaAttuale - quantitàConsumata > 0]` (rimane in `Prodotto Disponibile`) e `[quantitaAttuale - quantitàConsumata == 0]` (transita a `Prodotto Terminato`). In implementazione Java gestire difensivamente `<= 0` per evitare giacenze negative.
   - Sia `Prodotto Scaduto` (raggiunto quando `dataAttuale > dataScadenza`) sia `Prodotto Terminato` hanno la transizione finale `RimuoviProdotto() / aggiungiAllaListaDellaSpesa()`: rimuovere il record da `PantryItem` (`deletePantryItem`) e assicurarsi che l'alimento venga aggiunto alla `ShoppingList` attiva (`ShoppingListControl`).
2. **`SCD_GIA_PianoAlimentare` (`Meal` nel `WeeklyMenu`):**
   - Modella il ciclo di vita del singolo pasto (`Meal`): `Pianificato` → `InPreparazione` → `Consumato`.
   - Sul database (`database.sql` / `ODD 2.2`), `Meal` persiste lo stato tramite `is_consumed BOOLEAN` (`false` = `Pianificato`, `true` = `Consumato`), mentre `InPreparazione` rappresenta lo stato transitorio lato sessione/UI durante l'apertura del popup di riepilogo e rettifica dosi (`ConsumedForm`, con possibilità di tornare a `Pianificato` tramite `annullaOperazione()`).
   - La transizione di uscita `aggiornaListadellaSpesa() [quantità == 0]` è condizionale all'esaurimento di almeno un ingrediente ed è gestita dal 2° Observer (`ShoppingListControl`).
3. **`SCD_GLS_ProdottoAcquistato` (`ShoppingListItem` durante il Checkout):**
   - Modella il trasferimento durante `UC_GLS_06`: `Prodotto acquistato` (`isBought = true`) → `Prodotto in trasferimento` (form inserimento quantità/scadenza) → `Prodotto in Dispensa` (creazione/aggiornamento `PantryItem` se `[dataAttuale < dataScadenza]`).
   - Al termine del checkout: se tutti i prodotti della lista sono stati trasferiti, eseguire `svuotaLista()` (impostando `ShoppingList.status = COMPLETED`); in caso di acquisto parziale, eseguire `aggiornaLista(prodotto)` rimuovendo solo i prodotti trasferiti dalla lista attiva.

---

## 1. `SCD_GDP_ProdottoInDispensa` — Ciclo di Vita Prodotto in Dispensa (`PantryItem`)
- **Entity ODD:** `PantryItem` (`indispensabile.model`)
- **Controller ODD:** `PantryControl`, `ShoppingListControl`

```plantuml
@startuml
title SCD_GDP_ProdottoInDispensa - Ciclo di Vita PantryItem
skinparam shadowing false
skinparam defaultFontName Arial

state "Prodotto Disponibile" as Disponibile
state "Prodotto Scaduto" as Scaduto
state "Prodotto Terminato" as Terminato

[*] --> Disponibile : aggiungiInDispensa(quantità, dataScadenza)

Disponibile --> Disponibile : consumaProdotto(quantità)\n[quantitaAttuale - quantitàConsumata > 0]
Disponibile --> Scaduto : verificaScadenza(data)\n[dataAttuale > dataScadenza]
Disponibile --> Terminato : consumaProdotto(quantità)\n[quantitaAttuale - quantitàConsumata == 0]

Scaduto --> [*] : RimuoviProdotto() /\naggiungiAllaListaDellaSpesa()
Terminato --> [*] : RimuoviProdotto() /\naggiungiAllaListaDellaSpesa()
@enduml
```

---

## 2. `SCD_GIA_PianoAlimentare` — Ciclo di Vita Pasto del Piano Alimentare (`Meal`)
- **Entity ODD:** `Meal` / `WeeklyMenu` (`indispensabile.model`)
- **Controller ODD:** `MealPlanControl`, `AIPlanningFacade`, `PantryControl`, `ShoppingListControl`

```plantuml
@startuml
title SCD_GIA_PianoAlimentare - Ciclo di Vita Pasto (Meal)
skinparam shadowing false
skinparam defaultFontName Arial

state "Pianificato" as Pianificato
state "InPreparazione" as InPreparazione
state "Consumato" as Consumato

[*] --> Pianificato : GeneraIA()

Pianificato --> Pianificato : visualizzaRicetta()
Pianificato --> InPreparazione : iniziaPreparazione()

InPreparazione --> Pianificato : annullaOperazione()
InPreparazione --> InPreparazione : rettificaDosi()
InPreparazione --> Consumato : confermaConsumo() /\naggiornaDispensa()

Consumato --> [*] : aggiornaListadellaSpesa()\n[quantità == 0]
@enduml
```

---

## 3. `SCD_GLS_ProdottoAcquistato` — Ciclo di Vita Prodotto in Checkout (`ShoppingListItem`)
- **Entity ODD:** `ShoppingListItem`, `ShoppingList`, `PantryItem` (`indispensabile.model`)
- **Controller ODD:** `ShoppingListControl`, `PantryControl`

```plantuml
@startuml
title SCD_GLS_ProdottoAcquistato - Ciclo di Vita Prodotto in Checkout
skinparam shadowing false
skinparam defaultFontName Arial

state "Prodotto acquistato" as Acquistato
state "Prodotto in trasferimento" as Trasferimento
state "Prodotto in Dispensa" as InDispensa

[*] --> Acquistato : segnaAcquistato()

Acquistato --> Trasferimento : trasferimentoAcquistato(prodotto)
Trasferimento --> InDispensa : inserimentoDati(prodotto)\n[dataAttuale < dataScadenza]

InDispensa --> [*] : svuotaLista()
InDispensa --> [*] : aggiornaLista(prodotto)
@enduml
```

---

## Matrice di Verifica Transizioni per i Test Automatici (State-Transition Testing)

| Diagramma | Stato Iniziale | Evento / Guardia | Stato Destinazione / Effetto | Test Atteso |
| :--- | :--- | :--- | :--- | :--- |
| `SCD_GDP` | `Prodotto Disponibile` | `consumaProdotto(q)` `[attuale - q > 0]` | `Prodotto Disponibile` | Giacenza decrementata su DB, record mantenuto in `PantryItem`. |
| `SCD_GDP` | `Prodotto Disponibile` | `consumaProdotto(q)` `[attuale - q == 0]` | `Prodotto Terminato` → Fine | Record rimosso da `PantryItem` e inserito in `ShoppingListItem`. |
| `SCD_GDP` | `Prodotto Disponibile` | `verificaScadenza(data)` `[oggi > scadenza]` | `Prodotto Scaduto` → Fine | Segnalazione scaduto; rimozione e aggiunta a `ShoppingList`. |
| `SCD_GIA` | `InPreparazione` | `annullaOperazione()` | `Pianificato` | Nessuna modifica su `Meal.isConsumed` né su `PantryItem`. |
| `SCD_GIA` | `InPreparazione` | `confermaConsumo() / aggiornaDispensa()` | `Consumato` | `Meal.isConsumed = true`, Observer 1 scala dispensa, Observer 2 aggiunge esauriti. |
| `SCD_GLS` | `Prodotto in trasferimento` | `inserimentoDati()` `[dataAttuale < dataScadenza]` | `Prodotto in Dispensa` | Nuovo `PantryItem` salvato; rifiuto se `dataScadenza <= dataAttuale`. |
| `SCD_GLS` | `Prodotto in Dispensa` | `svuotaLista()` vs `aggiornaLista(p)` | Fine | Checkout totale → `ShoppingList.status = COMPLETED`; parziale → lista aggiornata. |

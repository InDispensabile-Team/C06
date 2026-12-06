# RAD 3.4.4.1 - Sequence Diagram `SD_GLS_03`: Checkout Lista Spesa

## Contesto per gli Agenti di Sviluppo e Testing
- **Documento sorgente:** Requirement Analysis Document (RAD) — Modello Dinamico (`SD_GLS_03`).
- **Caso d'uso e Scenario collegati:** `UC_GLS_06`, `SC_GLS_08` (es. Marco: `Petto di pollo: 400g`, scadenza `28/10/2026`, totale `€20,00`), `RF_GDP_04`, `RF_GEC_01`.
- **Descrizione RAD:** Il diagramma illustra il flusso per completare l'acquisto dei prodotti nella lista della spesa. L'utente autenticato clicca `CheckoutButton`, che istanzia `CheckoutControl` e `CheckoutForm`. Attraverso un ciclo (`loop [per ogni prodotto]`), l'utente inserisce quantità e data di scadenza per ciascun prodotto acquistato e conferma la spesa; il sistema aggiorna `ShoppingList` e `PantryItem`, poi richiede il prezzo totale tramite `PriceForm`, memorizza il valore e conclude mostrando `AcknowledgmentCheckout`.

---

## Mappatura Analisi (RAD) → Implementazione (ODD)
> **Regola per gli Agenti:** Implementare la sequenza rispettando l'architettura definitiva dell'ODD (`odd_2_1_logic_layer.md` e `odd_2_3_persistence_layer.md`):

| Partecipante RAD | Tipo | Implementazione Definitiva ODD |
| :--- | :--- | :--- |
| `CheckoutButton` | Boundary | Pulsante `"Acquista"` / `"Checkout"` in `ShoppingListGUI` |
| `CheckoutFORM` | Boundary | Form/Modale multi-riga per quantità acquistata e data di scadenza per ogni prodotto (`CheckoutForm`) |
| `PriceFORM` | Boundary | Form/Modale per l'inserimento dell'importo totale speso (`PriceForm`) |
| `AcknowledgedCheckout` *(Data Dictionary: `AcknowledgmentCheckout`)* | Boundary | Modale/Toast di conferma finale in `ShoppingListGUI` |
| `CheckoutControl` | Control | `ShoppingListControl.checkoutShoppingList(listId: int, totalSpent: double)` che coopera con `PantryControl` ed `EconomicControl.recordExpense()` |
| `ShoppingList` | Entity | `ShoppingList` aggiornata (`status = COMPLETED`, `totalSpent = prezzo`, item marcati come acquistati) |
| `PantryItem` | Entity | Nuove giacenze inserite/aggiornate in dispensa tramite `PantryControl` e `InDispensabileDAO` |

### Vincoli Implementativi e di Test
1. **Validazione nel Loop (`UC_GLS_06` — Err. 1):** Per ogni prodotto selezionato nel ciclo `loop [per ogni prodotto]`, verificare `quantity > 0` e `expirationDate != null && !expirationDate.isBefore(LocalDate.now(clock))`. Se almeno un prodotto non è valido, bloccare il salvataggio e richiedere la correzione.
2. **Persistenza Economica (`RF_GEC_01` / `SC_GLS_08`):** Alla ricezione di `submitPrezzo(prezzo)` (con `prezzo >= 0`), invocare `EconomicControl.recordExpense(userId, prezzo, listId)` per creare il record in `ExpenseRecord` e aggiornare `Balance.totalSpent`.
3. **Integrità Transazionale ACID (`RNF_R_01` / `ODG_01`):** Tutte le scritture del checkout (`ShoppingList`, `ShoppingListItem`, `PantryItem`, `ExpenseRecord`, `Balance`) devono garantire atomicità tramite transazione JDBC (`commit`/`rollback`) e utilizzare esclusivamente `PreparedStatement` (`RNF_C_02`).
4. **Messaggio UI (`SC_GLS_08`):** Al trasferimento dei prodotti in dispensa mostrare il messaggio `"Prodotti trasferiti con successo nella tua dispensa!"`.

---

## Diagramma PlantUML (`SD_GLS_03`)

```plantuml
@startuml
title SD_GLS_03: Checkout Lista Spesa
skinparam shadowing false
skinparam defaultFontName Arial

actor "UserAutenticato" as UserAutenticato
boundary CheckoutButton
control CheckoutControl
boundary "CheckoutFORM" as CheckoutForm
entity PantryItem
entity ShoppingList
boundary "PriceFORM" as PriceForm
boundary "AcknowledgedCheckout" as AckCheckout

UserAutenticato -> CheckoutButton : 1: click()
activate CheckoutButton

create CheckoutControl
CheckoutButton -->> CheckoutControl : 2: <<create>>
deactivate CheckoutButton
activate CheckoutControl

create CheckoutForm
CheckoutControl -->> CheckoutForm : 3: <<create>>
activate CheckoutForm

loop per ogni prodotto
    UserAutenticato -> CheckoutForm : 4: inserisciDettagli(quantita, dataScadenza)
end

UserAutenticato -> CheckoutForm : 5: confermaEsecuzioneSpesa()
CheckoutForm -> CheckoutControl : 6: submitData(data)

CheckoutControl -->> CheckoutForm : 7: <<destroy>>
destroy CheckoutForm

CheckoutControl -> ShoppingList : 8: aggiornaStatoProdotti()
activate ShoppingList
deactivate ShoppingList

CheckoutControl -> PantryItem : 9: inserisciInDispensa()
activate PantryItem
deactivate PantryItem

create PriceForm
CheckoutControl -->> PriceForm : 10: <<create>>
activate PriceForm

UserAutenticato -> PriceForm : 11: inserisciPrezzoTotale(prezzo)
UserAutenticato -> PriceForm : 12: confermaPrezzo()
PriceForm -> CheckoutControl : 13: submitPrezzo(prezzo)

CheckoutControl -->> PriceForm : 14: <<destroy>>
destroy PriceForm

create AckCheckout
CheckoutControl -->> AckCheckout : 15: <<create>>
activate AckCheckout

UserAutenticato -> AckCheckout : 16: dismiss()
AckCheckout -> CheckoutControl : 17: endAcknowledgment()

CheckoutControl -->> AckCheckout : 18: <<destroy>>
destroy AckCheckout
deactivate CheckoutControl
@enduml
```
# RAD 3.4.4.1 - Sequence Diagram `SD_GLS_02`: Aggiunta Prodotto Lista Spesa

## Contesto per gli Agenti di Sviluppo e Testing
- **Documento sorgente:** Requirement Analysis Document (RAD) — Modello Dinamico (`SD_GLS_02`).
- **Caso d'uso e Scenario collegati:** `UC_GLS_05`, `SC_GLS_09`, `RF_GLS_03` (es. utente Claudio che aggiunge `"Pistacchi sgusciati"`).
- **Descrizione RAD:** Il diagramma descrive il caso d'uso "Aggiungi prodotto alla lista della spesa". L'utente autenticato clicca su `ShoppingListButton`, che istanzia `ShoppingListControl`; questo apre `AddProductForm`, riceve i dati inseriti e chiude il form. Il Control salva il prodotto tramite `ShoppingListItem` e `ShoppingList`, mostra `AcknowledgmentAdd` e, dopo la chiusura da parte dell'utente, conclude l'operazione.

---

## Mappatura Analisi (RAD) → Implementazione (ODD)
> **Regola per gli Agenti:** Implementare la sequenza rispettando l'architettura definitiva dell'ODD (`odd_2_1_logic_layer.md`, `odd_2_2_model_layer.md`, `odd_2_3_persistence_layer.md`):

| Partecipante RAD | Tipo | Implementazione Definitiva ODD |
| :--- | :--- | :--- |
| `ShoppingListButton` | Boundary | Pulsante di accesso/aggiunta prodotto in `ShoppingListGUI` |
| `AddProductForm` | Boundary | Form inserimento nuovo prodotto (nome, quantità $> 0$) in `ShoppingListGUI` |
| `AcknowledgmentAdd` | Boundary | Toast/Avviso di conferma aggiunta in `ShoppingListGUI` |
| `ShoppingListControl` | Control | `ShoppingListControl.addItem(listId: int, item: ShoppingListItem)` (`indispensabile.logic`) |
| `ShoppingListItem` | Entity | `ShoppingListItem` (`indispensabile.model`), collegato a `Food` |
| `ShoppingList` | Entity | `ShoppingList` attiva dell'utente (`status = ACTIVE`), persistita tramite `InDispensabileDAO.saveShoppingList()` |

### Vincoli Implementativi e di Test
1. **Validazione Input (`UC_GLS_05` — Err. 1 / `ODG_06`):** Se il campo nome prodotto è vuoto/blank o `quantityToBuy <= 0`, bloccare il salvataggio (sollevando `IllegalArgumentException`) e mostrare un messaggio d'errore senza creare `ShoppingListItem`.
2. **Prevenzione SQL Injection (`RNF_C_02` / `ODG_02`):** Ogni operazione di ricerca/inserimento di `Food` e `ShoppingListItem` su `InDispensabileDAO` deve utilizzare esclusivamente `PreparedStatement`.
3. **Persistenza Immediata (`UC_GLS_04` / `UC_GLS_05` / `RF_GLS_03`):** Alla conferma del form, la lista su database e la vista UI devono risultare immediatamente aggiornate con il nuovo elemento.

---

## Diagramma PlantUML (`SD_GLS_02`)

```plantuml
@startuml
title SD_GLS_02: Aggiunta Prodotto Lista Spesa
skinparam shadowing false
skinparam defaultFontName Arial

actor UserAutenticato
boundary ShoppingListButton
control ShoppingListControl
boundary AddProductForm
entity ShoppingListItem
entity ShoppingList
boundary AcknowledgmentAdd

UserAutenticato -> ShoppingListButton : click()
activate ShoppingListButton

create ShoppingListControl
ShoppingListButton -->> ShoppingListControl : <<create>>
activate ShoppingListControl

create AddProductForm
ShoppingListControl -->> AddProductForm : <<create>>
activate AddProductForm

UserAutenticato -> AddProductForm : inserisciDati()
AddProductForm -> ShoppingListControl : submitData()

ShoppingListControl -->> AddProductForm : <<destroy>>
destroy AddProductForm

create ShoppingListItem
ShoppingListControl -->> ShoppingListItem : <<create>>
activate ShoppingListItem

ShoppingListControl -> ShoppingListItem : salvaProdotto(dati)
ShoppingListItem --> ShoppingListControl : ok
deactivate ShoppingListItem

ShoppingListControl -> ShoppingList : aggiungiItem(item)
activate ShoppingList
ShoppingList --> ShoppingListControl : ok
deactivate ShoppingList

create AcknowledgmentAdd
ShoppingListControl -->> AcknowledgmentAdd : <<create>>
activate AcknowledgmentAdd

UserAutenticato -> AcknowledgmentAdd : dismiss()
AcknowledgmentAdd -> ShoppingListControl : operazioneConclusa()
destroy AcknowledgmentAdd

ShoppingListControl -->> ShoppingListControl : <<destroy>>
destroy ShoppingListControl
deactivate ShoppingListButton
@enduml
```
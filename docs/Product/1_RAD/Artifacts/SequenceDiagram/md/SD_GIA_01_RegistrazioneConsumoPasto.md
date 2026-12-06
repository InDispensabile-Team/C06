# RAD 3.4.4.1 - Sequence Diagram `SD_GIA_01`: Registrazione Consumo Pasto

## Contesto per gli Agenti di Sviluppo e Testing
- **Documento sorgente:** Requirement Analysis Document (RAD) — Modello Dinamico (`SD_GIA_01`).
- **Caso d'uso e Scenario collegati:** `UC_GIA_02`, `SC_GIA_07`, `RF_GIA_04`, `RF_GDP_02`, `RF_GDP_06`, `RF_GDP_07`, `RF_GDP_09`.
- **Descrizione RAD:** Il diagramma illustra la sequenza di operazioni per registrare un pasto come consumato. L'utente autenticato preme `ConsumedButton`, che istanzia `ConsumedControl` e apre `ConsumedForm` affinché l'utente verifichi/rettifichi le dosi e confermi il consumo; le modifiche vengono gestite dal controller e propagate a dispensa e lista della spesa.

---

## Mappatura Analisi (RAD) → Implementazione (ODD)
> **Regola per gli Agenti:** Implementare la sequenza rispettando l'architettura definitiva dell'ODD (`odd_1_7_2_observer_pattern.md` e `odd_2_1_logic_layer.md`):

| Partecipante RAD | Tipo | Implementazione Definitiva ODD |
| :--- | :--- | :--- |
| `ConsumedButton` | Boundary | Pulsante `"Cucinato"` / `"Consumato"` in `AIPlanningGUI` |
| `ConsumedForm` | Boundary | Modale di riepilogo e rettifica ingredienti (`RF_GDP_06`, `RF_GDP_07`) con pulsanti `"Conferma Consumo"` e `"Annulla"` |
| `AcknowledgmentConsumed` *(nel diagramma: `acknowledgeConsumed`)* | Boundary | Toast/Modale di conferma sincronizzazione in `AIPlanningGUI` |
| `ConsumedControl` | Control | `MealPlanControl` (`ConcreteSubject` del pattern **Observer - Push Model**) |
| `PantryItem` | Entity | Gestito da `PantryControl.update(meal)` (**1° Observer registrato**) → `deductQuantities(meal)` → `InDispensabileDAO` |
| `ShoppingList` | Entity | Gestito da `ShoppingListControl.update(meal)` (**2° Observer registrato**) → `addDepletedItems(meal)` (se giacenza $= 0$) |

### Vincoli Implementativi e di Test
1. **Ordine di Propagazione (Observer):** Eseguire sempre prima il passo `5: scalaQuantità()` (`PantryControl`) e poi il passo `6: aggiungiProdotto() [quantità == 0]` (`ShoppingListControl`).
2. **Aggiornamento Entità `Meal`:** Prima della notifica agli observer, aggiornare `Meal.isConsumed = true` su DB (`InDispensabileDAO.updateMealStatus()`).
3. **Transazione ACID (`RNF_R_01` / `ODG_01`):** L'intera sequenza di scrittura (`Meal`, `PantryItem`, `ShoppingListItem`) deve essere protetta da transazione JDBC con `rollback` automatico in caso di errore.
4. **Flusso Alternativo Annullamento:** Se l'utente chiude/annulla `ConsumedForm`, distruggere/chiudere la modale senza invocare `submitData(data)` né alterare il DB.

---

## Diagramma PlantUML (`SD_GIA_01`)

```plantuml
@startuml
title SD_GIA_01: Registrazione Consumo Pasto
skinparam shadowing false
skinparam defaultFontName Arial

actor UserAutenticato
boundary ConsumedButton
control "ConsumedControl" as ConsumedControl
boundary "ConsumedForm" as ConsumedForm
entity PantryItem
entity ShoppingList
boundary "AcknowledgmentConsumed" as AckConsumed

UserAutenticato -> ConsumedButton : 1: click()
activate ConsumedButton

create ConsumedControl
ConsumedButton -->> ConsumedControl : <<create>>
deactivate ConsumedButton
activate ConsumedControl

create ConsumedForm
ConsumedControl -->> ConsumedForm : <<create>>
deactivate ConsumedControl
activate ConsumedForm

UserAutenticato -> ConsumedForm : 2: verificaDosi()
UserAutenticato -> ConsumedForm : 3: confermaConsumo()

ConsumedForm -> ConsumedControl : 4: submitData(data)
activate ConsumedControl

ConsumedControl -->> ConsumedForm : <<destroy>>
destroy ConsumedForm

ConsumedControl -> PantryItem : 5: scalaQuantità()
activate PantryItem
deactivate PantryItem

ConsumedControl -> ShoppingList : 6: aggiungiProdotto() [quantità == 0]
activate ShoppingList
deactivate ShoppingList

create AckConsumed
ConsumedControl -->> AckConsumed : <<create>>
deactivate ConsumedControl
activate AckConsumed

UserAutenticato -> AckConsumed : 7: dismiss()
AckConsumed -> ConsumedControl : 8: endAcknowledgment()
activate ConsumedControl

ConsumedControl -->> AckConsumed : <<destroy>>
destroy AckConsumed
destroy ConsumedControl
@enduml
```
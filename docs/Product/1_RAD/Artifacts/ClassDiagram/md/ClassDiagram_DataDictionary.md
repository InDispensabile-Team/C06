# RAD 3.4.3 - Modello ad Oggetti di Analisi (Class Diagram v1) e Data Dictionary

## Contesto per gli Agenti di Sviluppo e Testing
- **Documento sorgente:** Requirement Analysis Document (RAD) — Prima versione del Class Diagram (Analysis Object Model) e Data Dictionary (Entity, Boundary e Control Object).
- **Scopo del file:**
  - Documentare le entità concettuali originarie, le relazioni di composizione (`*--`) e i nomi standard dei componenti UI (**Boundary Object**) da usare come riferimento per il Presentation Layer (HTML5/CSS3/JS + Bootstrap) e per i selettori/ID dei test E2E.
  - Chiarire come i tipi e i **Control Object** della fase di analisi (RAD) siano stati consolidati nella progettazione definitiva (**SDD 4.2** e **ODD 2.1–2.3**).

---

## Regole di Risoluzione Conflitti (RAD → ODD) per gli Agenti
1. **Source of Truth per il Codice Backend:** In fase di implementazione Java/SQL, **l'ODD (`odd_2_1`, `odd_2_2`, `odd_2_3`) e `database.sql` prevalgono** sul Class Diagram di analisi qui riportato:
   - Gli attributi tipizzati come `String` nel RAD (`ShoppingList.status`, `WeeklyMenu.dietPreference`, `Meal.day`, `Meal.time`, `Food.category`, `Food.unitType`) sono stati raffinati in `enum` dedicati in `indispensabile.model.enums` (`ODD 2.3`).
   - I 6 Control Object granulari del RAD (`SignUpControl`, `AddFoodControl`, `DietControl`, `ConsumedControl`, `ShoppingListControl`, `CheckoutControl`) **non devono essere creati come classi separate**: sono stati accorpati nei 5 Controller di sottosistema + Facade dell'ODD (vedi tabella di mappatura nella Sezione 4).
2. **Correzioni di Refusi del Dizionario RAD Originale:**
   - `ShoppingListItem.quatityToBuy` → corretto in **`quantityToBuy`** (coerente col diagramma e con `ODD 2.3`).
   - `PantryItem.isBought` (refuso da copia-incolla nel dizionario RAD) → corretto in **`expirationDate`** (`LocalDate`, coerente col diagramma, con `database.sql` e con `ODD 2.3`).
3. **Uso dei Boundary Object:** I 18 Boundary Object elencati nella Sezione 3 definiscono gli elementi di interazione chiave del Front-End (pulsanti, form, modali di conferma e avvisi `Acknowledgment*`) da collegare alle Servlet/API e da verificare nei test UI/E2E.

---

## 1. Analysis Class Diagram (Prima Versione — RAD)

Modello concettuale iniziale delle 11 classi Entity, delle relative composizioni (`*--`) e associazioni dirette (`-->`) prima della ristrutturazione con `enum`, metodi e Design Pattern dell'ODD.

```plantuml
@startuml
title RAD: Analysis Class Diagram v1 (Entity Objects) - InDispensabile
skinparam classAttributeIconSize 0
skinparam shadowing false
skinparam defaultFontName Arial
skinparam linetype ortho

class User {
    - id: int
    - username: String
    - email: String
    - password: String
}

class Allergen {
    - id: int
    - name: String
}

class Balance {
    - id: int
    - totalSpent: double
}

class ShoppingList {
    - id: int
    - creationDate: LocalDate
    - totalSpent: double
    - status: String
}

class WeeklyMenu {
    - id: int
    - startDate: LocalDate
    - endDate: LocalDate
    - dietPreference: String
}

class ExpenseRecord {
    - id: int
    - date: LocalDate
    - amount: double
}

class PantryItem {
    - id: int
    - quantity: double
    - expirationDate: LocalDate
}

class Meal {
    - id: int
    - name: String
    - recipeProcedure: String
    - totalKcal: double
    - day: String
    - time: String
    - isConsumed: boolean
}

class ShoppingListItem {
    - id: int
    - quantityToBuy: double
    - isBought: boolean
}

class RecipeIngredient {
    - id: int
    - requiredQuantity: double
}

class Food {
    - id: int
    - name: String
    - category: String
    - unitType: String
    - kcalPerUnit: double
}

' Relazioni da User
User "1" --> "0..*" Allergen : has >
User "1" *-- "1" Balance : owns >
User "1" *-- "0..*" ShoppingList : owns >
User "1" *-- "0..*" PantryItem : owns >
User "1" *-- "0..*" WeeklyMenu : generates >

' Relazioni Balance & ShoppingList
Balance "1" *-- "0..*" ExpenseRecord : tracks >
ShoppingList "1" --> "0..1" ExpenseRecord : generates >
ShoppingList "1" *-- "1..*" ShoppingListItem : contains >

' Relazioni WeeklyMenu & Meal
WeeklyMenu "0..*" --> "0..*" PantryItem : prioritizedItems >
WeeklyMenu "1" *-- "14" Meal : contains >
Meal "1" *-- "1..*" RecipeIngredient : composed of >

' Relazioni verso Food
ShoppingListItem "0..*" --> "1" Food : refers to >
PantryItem "0..*" --> "1" Food : refers to >
RecipeIngredient "0..*" --> "1" Food : refers to >
@enduml
```

---

## 2. Data Dictionary — Entity Objects

| Entity Object | Attributi (RAD v1) | Evoluzione in ODD 2.3 | Descrizione |
| :--- | :--- | :--- | :--- |
| **`User`** | `id`, `username`, `email`, `password` | Invariato + hashing `jBCrypt` (`ODG_02`) | Rappresenta l'utente che utilizza il sistema software. |
| **`ShoppingList`** | `id`, `creationDate`, `totalSpent`, `status` | `status: ShoppingListStatus` (enum) | Rappresenta la lista dei prodotti da acquistare / acquistati dall'utente. |
| **`ShoppingListItem`** | `id`, `quantityToBuy` *(RAD typo: `quatityToBuy`)*, `isBought` | Invariato + metodi di dominio | Singola voce (alimento e quantità) che l'utente desidera acquistare. |
| **`Food`** | `id`, `name`, `category`, `unitType`, `kcalPerUnit` | `category: FoodCategory`, `unitType: UnitType` (enum) | Rappresenta l'alimento di catalogo presente in dispensa, nella lista della spesa e nelle ricette. |
| **`PantryItem`** | `id`, `quantity`, `expirationDate` *(RAD dizionario typo: `isBought`)* | Invariato + `decreaseQuantity()`, `isExpiringWithin24Hours()` | Rappresenta una specifica giacenza di alimento nella dispensa dell'utente. |
| **`Balance`** | `id`, `totalSpent` | Invariato + `addExpense()` | Bilancio aggregato dei costi alimentari sostenuti dall'utente. |
| **`Allergen`** | `id`, `name` | Invariato | Allergene, intolleranza o esclusione registrata nel profilo dell'utente. |
| **`WeeklyMenu`** | `id`, `startDate`, `endDate`, `dietPreference` | `dietPreference: DietType` (enum / configurabile `DG_05`) | Piano alimentare settimanale generato per l'utente (composto da 14 `Meal`). |
| **`Meal`** | `id`, `name`, `recipeProcedure`, `totalKcal`, `day`, `time`, `isConsumed` | `day: DayOfWeek`, `time: MealType` (enum) | Singolo pasto (`LUNCH`/`DINNER`) pianificato all'interno del `WeeklyMenu`. |
| **`RecipeIngredient`** | `id`, `requiredQuantity` | Invariato | Ingrediente (con dose richiesta) che compone la ricetta di un `Meal`. |
| **`ExpenseRecord`** | `id`, `date`, `amount` | Invariato (`shopping_list_id` nullable per spese manuali) | Singola spesa alimentare registrata dall'utente. |

---

## 3. Data Dictionary — Boundary Objects (Presentation Layer / UI)

Questi 18 componenti definiscono i punti di interazione utente del **Presentation Layer (`HTML5/CSS3/JS + Bootstrap`)** e i corrispondenti target per i test funzionali/E2E.

| Boundary Object | Vista SDD di Appartenenza | Tipo UI | Descrizione |
| :--- | :--- | :--- | :--- |
| **`SignUpButton`** | `AuthProfileGUI` | Pulsante | Avvia il processo di registrazione (`SC_GPR_01`). |
| **`SignUpForm`** | `AuthProfileGUI` | Form | Modulo per inserire credenziali, dati anagrafici e allergie in registrazione. |
| **`AcknowledgmentSignUp`** | `AuthProfileGUI` | Avviso / Toast | Conferma della registrazione avvenuta con successo. |
| **`AddFoodButton`** | `PantryGUI` | Pulsante | Avvia il processo di aggiunta manuale di un alimento alla Dispensa (`SC_GDP_03`). |
| **`FoodForm`** | `PantryGUI` | Form | Inserimento dettagli dell'alimento da aggiungere in Dispensa (nome, quantità, scadenza). |
| **`FoodAcknowledgment`** | `PantryGUI` | Avviso / Toast | Conferma del corretto inserimento dell'alimento in Dispensa. |
| **`DietButton`** | `AIPlanningGUI` | Pulsante | Seleziona/modifica lo stile alimentare preferito (`SC_GIA_04`). |
| **`AcknowledgmentDiet`** | `AIPlanningGUI` | Avviso / Toast | Conferma del salvataggio della dieta preferita. |
| **`ConsumedButton`** | `AIPlanningGUI` | Pulsante | Avvia la conferma del consumo di un pasto (`UC_GIA_02`, `SC_GIA_07`). |
| **`ConsumedForm`** | `AIPlanningGUI` | Form / Modale | Popup di riepilogo e rettifica ingredienti del pasto consumato (`UC_GDP_06`, `UC_GDP_07`). |
| **`AcknowledgmentConsumed`** | `AIPlanningGUI` | Avviso / Toast | Conferma del pasto registrato come consumato e della sincronizzazione con la Dispensa. |
| **`ShoppingListButton`** | `ShoppingListGUI` | Pulsante | Apre la visualizzazione della lista della spesa (`UC_GLS_04`). |
| **`AddProductForm`** | `ShoppingListGUI` | Form | Inserimento dei dati di un nuovo prodotto da aggiungere manualmente alla lista della spesa (`UC_GLS_05`, `SC_GLS_09`). |
| **`AcknowledgmentAdd`** | `ShoppingListGUI` | Avviso / Toast | Conferma dell'avvenuta aggiunta del prodotto alla lista della spesa. |
| **`CheckoutButton`** | `ShoppingListGUI` | Pulsante | Avvia la conferma di acquisto dei prodotti dalla lista della spesa (`UC_GLS_06`, `SC_GLS_08`). |
| **`CheckoutForm`** | `ShoppingListGUI` | Form | Inserimento quantità acquistata e nuova data di scadenza per i prodotti in checkout. |
| **`PriceForm`** | `ShoppingListGUI` / `EconomicGUI` | Form | Inserimento dell'importo totale speso per la rendicontazione economica (`SC_GLS_08`, `SC_GEC_11`). |
| **`AcknowledgmentCheckout`** | `ShoppingListGUI` | Avviso / Toast | Conferma del trasferimento dei prodotti in Dispensa e del completamento del checkout. |

---

## 4. Data Dictionary — Control Objects (Analisi RAD → Consolidamento ODD)

> **Nota per gli Agenti:** Implementare le classi della colonna **Mapping Definitivo ODD** (non creare i 6 Control granulari del RAD come classi distinte).

| Control Object (RAD) | Descrizione (RAD) | Mapping Definitivo ODD (`indispensabile.logic`) |
| :--- | :--- | :--- |
| **`SignUpControl`** | Gestisce la funzionalità dedicata alla registrazione di un Utente. | `AuthProfileControl.registerUser()` + `setExclusions()` |
| **`AddFoodControl`** | Gestisce la funzionalità dedicata all'aggiunta di un alimento in Dispensa. | `PantryControl.addPantryItem()` |
| **`DietControl`** | Gestisce la funzionalità dedicata alla scelta della Dieta preferita. | `AuthProfileControl` (preferenze dieta) + `AIPlanningFacade` |
| **`ConsumedControl`** | Gestisce la funzionalità dedicata al consumo di un pasto. | `MealPlanControl.recordMealConsumption()` + **Observer** (`PantryControl`, `ShoppingListControl`) |
| **`ShoppingListControl`** | Gestisce la funzionalità dedicata alla visualizzazione della lista della spesa. | `ShoppingListControl.getActiveShoppingList()`, `addItem()`, `removeItem()` |
| **`CheckoutControl`** | Gestisce la funzionalità dedicata alla conferma dell'acquisto di un prodotto dalla lista della spesa. | `ShoppingListControl.checkoutShoppingList()` → `PantryControl` + `EconomicControl.recordExpense()` |
# ODD 1.7.2 - Design Pattern Observer - Modello Push (GoF Behavioral Pattern)

## Contesto per l'Agente di Sviluppo
- **Progetto:** InDispensabile (WebApp Java/Jakarta Servlet su Apache Tomcat, architettura 3-Tier + MVC).
- **Package coinvolti:** `indispensabile.logic` (`Subject`, `Observer`, `MealPlanControl`, `PantryControl`, `ShoppingListControl`), `indispensabile.persistence` (`InDispensabileDAO`), `indispensabile.model` (`Meal`, `WeeklyMenu`, `PantryItem`, `ShoppingList`).
- **Casi d'uso coinvolti:** `UC_GIA_02` (Registrazione Consumo Pasto), `RF_GDP_02` (Aggiornamento Automatico Dispensa), `RF_GDP_09` (Auto-aggiunta ingredienti esauriti in Lista della Spesa).
- **Obiettivi progettuali soddisfatti:** `ODG_05` (Loose Coupling ed estensibilità Open/Closed), `ODG_04` (Separazione MVC), `ODG_01` (Consistenza transazionale tra pasto consumato, dispensa e spesa).

## Mappatura dei Ruoli GoF
- **Subject (Superclasse Astratta):** Mantiene la lista ordinata privata `-observers: List<Observer>` e fornisce le implementazioni concrete di `attach(o: Observer)`, `detach(o: Observer)` e `notifyObservers(meal: Meal)`.
- **ConcreteSubject (`MealPlanControl`):** Estende `Subject`. Mantiene `-consumedMeal: Meal` e `-weeklyMenu: WeeklyMenu`. Quando viene invocato `recordMealConsumption(meal: Meal)`, aggiorna lo stato del pasto (`isConsumed = true`), persiste la modifica e richiama il metodo ereditato `notifyObservers(meal)` in modalità **Push**.
- **Observer (Interfaccia Java):** Espone il contratto pubblico `+update(meal: Meal): void`.
- **ConcreteObserver 1 (`PantryControl` — 1° registrato):** Implementa `Observer`. All'invocazione di `update(meal)`, richiama il metodo privato `-deductQuantities(meal)` per scalare le dosi degli ingredienti consumati su database tramite `-pantryDAO: InDispensabileDAO`.
- **ConcreteObserver 2 (`ShoppingListControl` — 2° registrato):** Implementa `Observer`. All'invocazione di `update(meal)`, richiama il metodo privato `-addDepletedItems(meal)` per verificare gli ingredienti arrivati a giacenza zero e inserirli automaticamente nella lista della spesa attiva tramite `-shoppingDAO: InDispensabileDAO`.

## Flusso di Esecuzione (Runtime)
1. In fase di bootstrap/inizializzazione dell'applicazione, i due osservatori vengono registrati su `MealPlanControl` **nel seguente ordine tassativo**:
   ```java
   mealPlanControl.attach(pantryControl);       // 1° registrato
   mealPlanControl.attach(shoppingListControl); // 2° registrato
   ```
2. L'utente conferma il consumo del pasto dalla GUI (`UC_GIA_02`), invocando `mealPlanControl.recordMealConsumption(meal)`.
3. `MealPlanControl` valida le pre-condizioni (pasto non nullo e `isConsumed == false`), imposta `meal.setConsumed(true)` e salva lo stato tramite DAO.
4. `MealPlanControl` chiama il metodo ereditato `notifyObservers(meal)`.
5. `Subject.notifyObservers(meal)` itera sequenzialmente su `observers` invocando `o.update(meal)`:
   - **Step 1 (`PantryControl`):** esegue `deductQuantities(meal)` decurtando le quantità dei `RecipeIngredient` dai `PantryItem` su DB (e rimuovendo/azzerando gli elementi esauriti).
   - **Step 2 (`ShoppingListControl`):** esegue `addDepletedItems(meal)` leggendo lo stato aggiornato dal DB e aggiungendo alla `ShoppingList` attiva gli alimenti esauriti (`RF_GDP_09`).

## Vincoli Implementativi Obbligatori
- **Modello Push puro:** I `ConcreteObserver` ricevono `meal: Meal` direttamente come argomento di `update(meal: Meal)` e **non** devono mantenere alcun riferimento né dipendenza diretta verso `MealPlanControl` (vietato introdurre chiamate *Pull* tipo `getConsumedMeal()`).
- **Garanzia sull'Ordine di Notifica:** Utilizzare una struttura `List<Observer>` che preservi l'ordine di inserimento (es. `ArrayList<Observer>` o `CopyOnWriteArrayList<Observer>` per thread-safety) assicurando che `PantryControl` esegua sempre prima di `ShoppingListControl`.
- **Nessun Override Inutile:** `MealPlanControl` non deve ridefinire `notifyObservers(meal: Meal)` ma ereditarlo direttamente da `Subject`.
- **Coerenza Transazionale (`ODG_01`):** In caso di errore SQL durante la decurtazione o l'aggiornamento della lista della spesa, gestire il rollback per evitare stati disallineati tra `Meal.isConsumed`, `PantryItem` e `ShoppingListItem`.

## Diagramma PlantUML

```plantuml
@startuml
title ODD: Design Pattern Observer (Push Model) - InDispensabile
skinparam classAttributeIconSize 0
skinparam shadowing false
skinparam defaultFontName Arial

abstract class Subject {
    - observers: List<Observer>
    + attach(o: Observer): void
    + detach(o: Observer): void
    + notifyObservers(meal: Meal): void
}

interface Observer <<interface>> {
    + update(meal: Meal): void
}

class MealPlanControl <<Control>> {
    - consumedMeal: Meal
    - weeklyMenu: WeeklyMenu
    + recordMealConsumption(meal: Meal): void
}

class ShoppingListControl <<Control>> {
    - shoppingDAO: InDispensabileDAO
    + update(meal: Meal): void
    - addDepletedItems(meal: Meal): void
}

class PantryControl <<Control>> {
    - pantryDAO: InDispensabileDAO
    + update(meal: Meal): void
    - deductQuantities(meal: Meal): void
}

Subject "1" o-right-> "0..*" Observer : observers
MealPlanControl -up-|> Subject
ShoppingListControl .up.|> Observer
PantryControl .up.|> Observer

note bottom of MealPlanControl
    ConcreteSubject:
    Alla conferma del pasto (UC_GIA_02)
    invoca notifyObservers(meal).
end note

note bottom of ShoppingListControl
    ConcreteObserver 2 (2° registrato):
    Controlla gli ingredienti a zero
    e li aggiunge alla spesa (RF_GDP_09).
end note

note bottom of PantryControl
    ConcreteObserver 1 (1° registrato):
    Decurta le dosi consumate
    aggiornando la dispensa su DB.
end note
@enduml
```

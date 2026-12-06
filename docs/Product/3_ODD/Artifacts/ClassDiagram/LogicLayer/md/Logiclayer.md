# ODD 2.1 - Logic Layer (`indispensabile.logic`)

## Contesto per l'Agente di Sviluppo
- **Progetto:** InDispensabile (WebApp Java 17 / Jakarta Servlet su Apache Tomcat, architettura 3-Tier + MVC).
- **Package di destinazione:** `indispensabile.logic` (con sottopackage `exception/` e `validator/`).
- **Responsabilità:** Gestisce la logica applicativa (Controller), il servizio di integrazione con il motore IA (`AIEngine`) e l'orchestrazione tramite i Design Pattern GoF **Observer** e **Facade**. Nessun import `jakarta.servlet.*` e nessuna query SQL in questo package.

## Vincoli Architetturali e Note Implementative
1. **Design Pattern Observer (Modello Push):**
   - `Subject` è una classe astratta che mantiene `List<Observer>` e implementa `attach`, `detach`, `notifyObservers`.
   - `MealPlanControl` estende `Subject` (`ConcreteSubject`) e, al consumo di un pasto (`UC_GIA_02` / `RF_GIA_04`), invoca `notifyObservers(meal)`.
   - `PantryControl` e `ShoppingListControl` implementano `Observer`.
   - **Ordine di registrazione obbligatorio:** all'avvio, registrare tramite `attach()` **prima** `PantryControl` e **poi** `ShoppingListControl`, in modo che la decurtazione delle giacenze su DB (`RF_GDP_02`/`RF_GDP_08`) avvenga prima del controllo degli ingredienti esauriti (`RF_GDP_09`).
2. **Design Pattern Facade:**
   - `AIPlanningFacade` espone un'interfaccia unificata per `MealPlanControl` orchestrando `AuthProfileControl`, `PantryControl`, `AIEngine` e `InDispensabileDAO` per `UC_GIA_01` (`RF_GIA_03`, `ODG_05`), includendo verifica anti-allergeni sui piatti restituiti da `AIEngine` con retry automatico.
3. **Prestazioni e Sicurezza:**
   - Le invocazioni ad `AIEngine` devono essere gestite in modo asincrono (tempo massimo < 30 secondi, `ODG_03`) utilizzando strutture dati efficienti (`HashMap`) per il matching degli ingredienti.
   - `AuthProfileControl` traccia i tentativi di accesso falliti per bloccare l'account per 15 minuti al raggiungimento di 3 errori consecutivi (`>= 3`, `ODG_02`) e valida i vincoli di robustezza password tramite `PasswordValidator` (`ODG_06`).
4. **Regole Riconciliate Vincolanti:**
   - **Stili alimentari dinamici (`ODG_05` / `RNF_S_01`):** `AuthProfileControl.getDietaryProfile(int)` restituisce `String` e `AIEngine.generateWeeklyMenu(...)` accetta `diet: String` (valori caricati da `src/main/resources/diets.json`, con `DietType` come insieme dei valori predefiniti).
   - **Spese manuali (`RF_GEC_02`):** `EconomicControl.recordExpense(int userId, double amount, Integer listId)` accetta `listId` nullable (`Integer`); passare `null` per spese non associate a una `ShoppingList`.
   - **Quantità in dispensa:** `PantryControl` valida `quantity > 0` in ingresso (`addPantryItem` / `updateItemQuantity`), mentre l'Entity `PantryItem` e il DB ammettono `>= 0` come stato transitorio prima della rimozione automatica via Observer.
   - **Eccezioni di dominio e validatori:** `ValidationException`, `AuthenticationException`, `AccountLockedException`, `DataAccessException` in `indispensabile.logic.exception`; `PasswordValidator` e `DateValidator` in `indispensabile.logic.validator`.

## Diagramma PlantUML

```plantuml
@startuml
title ODD 2.1: Class Diagram - Logic Layer (indispensabile.logic)
skinparam classAttributeIconSize 0
skinparam shadowing false
skinparam defaultFontName Arial
skinparam packageStyle rectangle
skinparam nodesep 35
skinparam ranksep 45
skinparam linetype polyline

package "indispensabile.logic" {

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
        - planningFacade: AIPlanningFacade
        - consumedMeal: Meal
        - weeklyMenu: WeeklyMenu
        + generateWeeklyPlan(userId: int): WeeklyMenu
        + getExpirationSuggestions(userId: int): List<Meal>
        + recordMealConsumption(meal: Meal): void
    }

    class AIPlanningFacade <<Facade>> {
        - authProfileControl: AuthProfileControl
        - pantryControl: PantryControl
        - aiEngine: AIEngine
        - indispensabileDAO: InDispensabileDAO
        + generateWeeklyPlan(userId: int): WeeklyMenu
        + getExpirationSuggestions(userId: int): List<Meal>
    }

    class AuthProfileControl <<Control>> {
        - authDAO: InDispensabileDAO
        - failedLoginAttempts: Map<String, Integer>
        + registerUser(username: String, email: String, password: String): User
        + login(email: String, password: String): User
        + logout(userId: int): void
        + getDietaryProfile(userId: int): String
        + getUserAllergens(userId: int): List<Allergen>
        + setExclusions(userId: int, allergens: List<Allergen>): void
    }

    class PantryControl <<Control>> {
        - pantryDAO: InDispensabileDAO
        + update(meal: Meal): void
        - deductQuantities(meal: Meal): void
        + getExpiringItems(userId: int): List<PantryItem>
        + getAvailableStock(userId: int): List<PantryItem>
        + addPantryItem(userId: int, item: PantryItem): void
        + updateItemQuantity(itemId: int, quantity: double): void
        + removeDepletedItem(itemId: int): void
    }

    class ShoppingListControl <<Control>> {
        - shoppingDAO: InDispensabileDAO
        - economicControl: EconomicControl
        + update(meal: Meal): void
        - addDepletedItems(meal: Meal): void
        + getActiveShoppingList(userId: int): ShoppingList
        + addItem(listId: int, item: ShoppingListItem): void
        + removeItem(itemId: int): void
        + checkoutShoppingList(listId: int, totalSpent: double): void
    }

    class EconomicControl <<Control>> {
        - economicDAO: InDispensabileDAO
        + recordExpense(userId: int, amount: double, listId: Integer): ExpenseRecord
        + updateExpense(recordId: int, amount: double): void
        + calculateTotalSpent(userId: int): double
        + calculateMonthlyAverage(userId: int): double
        + calculateAnnualAverage(userId: int): double
        + getSpendingTrends(userId: int): Map<String, Double>
    }

    class AIEngine <<Service>> {
        + generateWeeklyMenu(expiringItems: List<PantryItem>, diet: String, allergens: List<Allergen>): WeeklyMenu
        + suggestMealsFromExpiring(expiringItems: List<PantryItem>, allergens: List<Allergen>): List<Meal>
    }

    ' Pattern Observer (Push Model)
    Subject "1" o-right-> "0..*" Observer : observers
    MealPlanControl -up-|> Subject
    PantryControl .up.|> Observer
    ShoppingListControl .up.|> Observer

    ' Pattern Facade
    MealPlanControl ..> AIPlanningFacade : <<uses>>
    AIPlanningFacade --> AuthProfileControl
    AIPlanningFacade --> PantryControl
    AIPlanningFacade --> AIEngine

    ' Cooperazione Checkout Spesa -> Modulo Economico
    ShoppingListControl ..> EconomicControl : <<uses>>
}
@enduml
```

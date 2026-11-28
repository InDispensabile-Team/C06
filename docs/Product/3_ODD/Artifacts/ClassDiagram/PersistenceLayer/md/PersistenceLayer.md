# ODD 2.3 - Persistence Layer (`indispensabile.persistence`)

## Contesto per l'Agente di Sviluppo
- **Progetto:** InDispensabile (WebApp Java/Jakarta Servlet + MySQL InnoDB via JDBC).
- **Package di destinazione:** `indispensabile.persistence`
- **Responsabilità:** Centralizza tutte le operazioni CRUD verso il database relazionale MySQL tramite il pattern Data Access Object (`InDispensabileDAO`), disaccoppiando completamente i Controller dai dettagli SQL.

## Vincoli Architetturali e Note Implementative
1. **Integrità Transazionale ACID (`ODG_01`):**
   - Le operazioni di scrittura multiple (es. checkout della lista della spesa, decurtazione ingredienti al consumo del pasto, salvataggio `WeeklyMenu` + `Meal` + `RecipeIngredient`) devono disabilitare `autoCommit` ed eseguire `commitTransaction()` o `rollbackTransaction()` espliciti nei blocchi `catch`.
   - Rilasciare sempre le risorse JDBC (`ResultSet`, `PreparedStatement`, `Connection`) nel blocco `finally` (o con `try-with-resources`).
   - Incapsulare le `SQLException` a basso livello in eccezioni di dominio dedicate da propagare ai Controller.
2. **Prevenzione SQL Injection (`ODG_02`):**
   - Utilizzare **esclusivamente** `java.sql.PreparedStatement` con parametri bindati; è vietata la concatenazione di stringhe nelle query SQL.
3. **Mapping Schema SQL:**
   - Le colonne del database MySQL (`database.sql`) adottano la convenzione `snake_case` (es. `expiration_date`, `total_spent`, `quantity_to_buy`, `required_quantity`, `is_consumed`), mentre gli attributi Java delle Entity adottano `camelCase`.

## Diagramma PlantUML

```plantuml
@startuml
title ODD 2.2: Class Diagram - Persistence Layer (indispensabile.persistence)
skinparam classAttributeIconSize 0
skinparam shadowing false
skinparam defaultFontName Arial
skinparam packageStyle rectangle
skinparam nodesep 35
skinparam ranksep 45
hide empty members

package "indispensabile.logic (Client)" {
    class AIPlanningFacade <<Facade>>
    class AuthProfileControl <<Control>>
    class PantryControl <<Control>>
    class ShoppingListControl <<Control>>
    class EconomicControl <<Control>>
}

package "indispensabile.persistence" {
    class InDispensabileDAO <<DAO>> {
        - connection: Connection
        + openConnection(): Connection
        + closeConnection(): void
        - beginTransaction(): void
        - commitTransaction(): void
        - rollbackTransaction(): void
        -- User & Profile --
        + saveUser(user: User): void
        + findUserByEmail(email: String): User
        + findAllergensByUser(userId: int): List<Allergen>
        + saveAllergens(userId: int, allergens: List<Allergen>): void
        -- Pantry --
        + savePantryItem(item: PantryItem): void
        + updatePantryItem(item: PantryItem): void
        + deletePantryItem(itemId: int): void
        + findPantryByUser(userId: int): List<PantryItem>
        + findExpiringItems(userId: int): List<PantryItem>
        -- WeeklyMenu & Meal --
        + saveWeeklyMenu(menu: WeeklyMenu): void
        + updateMealStatus(mealId: int, isConsumed: boolean): void
        -- ShoppingList & Economic --
        + saveShoppingList(list: ShoppingList): void
        + findActiveShoppingList(userId: int): ShoppingList
        + saveExpenseRecord(record: ExpenseRecord): void
        + updateExpenseRecord(record: ExpenseRecord): void
        + findExpensesByUser(userId: int): List<ExpenseRecord>
    }
}

package "JDBC / DBMS" {
    interface "java.sql.Connection" as Connection <<interface>>
    interface "java.sql.PreparedStatement" as PreparedStatement <<interface>>
}

package "indispensabile.model" as ModelPkg {
    class "Domain Entities" as Entities <<Entity>>
}

AIPlanningFacade --> InDispensabileDAO : <<uses>>
AuthProfileControl --> InDispensabileDAO : <<uses>>
PantryControl --> InDispensabileDAO : <<uses>>
ShoppingListControl --> InDispensabileDAO : <<uses>>
EconomicControl --> InDispensabileDAO : <<uses>>

InDispensabileDAO --> Connection : manages
InDispensabileDAO ..> PreparedStatement : <<uses>> (Anti SQL-Injection)
InDispensabileDAO ..> Entities : <<persists>>

note right of InDispensabileDAO
    Garantisce proprietà ACID (ODG_01)
    tramite commit/rollback espliciti
    e prevenzione SQL Injection (ODG_02)
    mediante PreparedStatement.
end note
@enduml
```

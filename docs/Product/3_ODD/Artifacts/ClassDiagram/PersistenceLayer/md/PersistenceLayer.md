# ODD 2.3 - Persistence Layer (`indispensabile.persistence`)

## Contesto per l'Agente di Sviluppo
- **Progetto:** InDispensabile (WebApp Java 17 / Jakarta Servlet + H2 in modalità MySQL / MySQL 8 InnoDB via JDBC).
- **Package di destinazione:** `indispensabile.persistence`
- **Responsabilità:** Centralizza tutte le operazioni CRUD verso il database relazionale tramite il pattern Data Access Object (`InDispensabileDAO`) e la gestione delle connessioni (`DBConnection`), disaccoppiando completamente i Controller dai dettagli SQL.

## Vincoli Architetturali e Note Implementative
1. **Integrità Transazionale ACID (`ODG_01`):**
   - Le operazioni di scrittura multiple (es. registrazione utente + creazione `Balance`, checkout della lista della spesa, decurtazione ingredienti al consumo del pasto, salvataggio `WeeklyMenu` + `Meal` + `RecipeIngredient`) devono disabilitare `autoCommit` ed eseguire `commitTransaction()` o `rollbackTransaction()` espliciti nei blocchi `catch`.
   - Rilasciare sempre le risorse JDBC (`ResultSet`, `PreparedStatement`, `Connection`) nel blocco `finally` (o con `try-with-resources`).
   - Incapsulare ogni `SQLException` a basso livello nell'eccezione di dominio `indispensabile.logic.exception.DataAccessException` propagata ai Controller.
2. **Prevenzione SQL Injection (`ODG_02`):**
   - Utilizzare **esclusivamente** `java.sql.PreparedStatement` con parametri bindati (`?`); è vietato l'uso di `java.sql.Statement` e la concatenazione di stringhe nelle query SQL.
3. **Mapping Schema SQL e Precisione Monetaria:**
   - Le colonne del database (`schema.sql` / `database.sql`) adottano la convenzione `snake_case` (es. `expiration_date`, `total_spent`, `quantity_to_buy`, `required_quantity`, `is_consumed`, `shopping_list_id`), mentre gli attributi Java delle Entity adottano `camelCase`. Racchiudere sempre la tabella `` `user` `` tra backtick per compatibilità H2/MySQL.
   - Gli importi monetari memorizzati come `DECIMAL(10,2)` sul DB (`Balance.total_spent`, `ShoppingList.total_spent`, `ExpenseRecord.amount`) sono letti e scritti da `InDispensabileDAO` mediante `java.math.BigDecimal` con arrotondamento a 2 cifre decimali (`RoundingMode.HALF_UP`) nella conversione verso/da `double` del Model.
   - `ExpenseRecord.shopping_list_id` è nullable: usare `setNull(idx, Types.INTEGER)` quando `shoppingListId == null` (spese manuali `RF_GEC_02`).
4. **Inizializzazione Dual-Mode (`DBConnection`):**
   - In modalità **H2 locale** (default quando `config.properties` manca o punta a H2), esegue in modo idempotente `schema.sql` e `seed.sql` all'avvio.
   - In modalità **MySQL 8** (produzione/demo), non esegue auto-init salvo esplicito flag `db.init=true`.

## Diagramma PlantUML

```plantuml
@startuml
title ODD 2.3: Class Diagram - Persistence Layer (indispensabile.persistence)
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

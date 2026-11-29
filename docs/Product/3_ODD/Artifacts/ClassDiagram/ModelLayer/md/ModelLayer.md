# ODD 2.2 - Domain Model Layer (`indispensabile.model`)

## Contesto per l'Agente di Sviluppo
- **Progetto:** InDispensabile (WebApp Java 17 / Jakarta EE 10 Servlet).
- **Package di destinazione:**
    - `indispensabile.model` (11 classi Entity)
    - `indispensabile.model.enums` (6 tipi enumerativi)
- **Responsabilità:** Definisce le entità persistenti del dominio applicativo, i loro attributi incapsulati, i metodi di dominio e le relazioni strutturali mappate sullo schema relazionale (`schema.sql` / `database.sql`). Nessun import `java.sql.*` o `jakarta.servlet.*`.

## Vincoli Architetturali e Note Implementative
1. **Information Hiding e Sicurezza (`ODG_02`):**
    - Tutti gli attributi devono essere `private`.
    - `User.setPassword(String rawPassword)` e `User.verifyPassword(String rawPassword)` gestiscono l'hashing/verifica sicura tramite `jBCrypt`. `User.setPasswordHash(String hashedPassword)` consente al DAO di valorizzare l'hash letto dal DB senza eseguire un doppio hashing.
    - `User` espone inoltre gli attributi persistenti di supporto a profilazione, protezione brute-force (`>= 3` tentativi errati -> blocco 15 minuti), onboarding (`ODG_04` / `RNF_U_02`) e recupero password (`RF_GPR_06`): `dietPreference`, `temporaryExclusions`, `failedLoginAttempts`, `lockoutUntil`, `onboardingCompleted`, `resetToken`, `resetTokenExpiry`.
2. **Estendibilità Stili Alimentari (`ODG_05` / `RNF_S_01`):**
    - `dietPreference` in `User` e `WeeklyMenu` è di tipo `String` (alimentato dinamicamente da `src/main/resources/diets.json` senza ricompilazione), mentre l'enum `DietType` definisce l'insieme dei 6 valori predefiniti.
3. **Design by Contract e Validazione (`ODG_06`):**
    - Validare le pre-condizioni nei setter e nei metodi di dominio sollevando `IllegalArgumentException` o `IllegalStateException`:
        - `PantryItem.quantity >= 0` (il valore `0` è ammesso a livello Entity/DB come stato transitorio al consumo del pasto prima della rimozione automatica via Observer; `PantryControl` impone `quantity > 0` in fase di inserimento utente).
        - `ShoppingListItem.quantityToBuy > 0`, `RecipeIngredient.requiredQuantity > 0`, `ExpenseRecord.amount >= 0`.
    - `ExpenseRecord.shoppingListId` è `Integer` (nullable) per supportare sia il checkout della lista spesa sia la spesa manuale (`RF_GEC_02`).
    - Documentare classi e metodi pubblici tramite Javadoc (`@param`, `@return`, `@throws`) e tag contrattuali (`@pre`, `@post`, `@invariant`).
4. **Coerenza con il Dominio:**
    - Un `WeeklyMenu` contiene esattamente 14 `Meal` (7 giorni × pranzo/cena).
    - `PantryItem.isExpiringWithin24Hours()` verifica la soglia di notifica scadenza (`<= 24` ore).

## Diagramma PlantUML

```plantuml
@startuml
title ODD 2.2: Class Diagram - Domain Model Layer (indispensabile.model)
skinparam classAttributeIconSize 0
skinparam shadowing false
skinparam defaultFontName Arial
skinparam packageStyle rectangle
skinparam nodesep 35
skinparam ranksep 45
skinparam linetype polyline

package "indispensabile.model.enums" {

    enum FoodCategory {
        FRUIT
        VEGETABLE
        MEAT
        FISH
        DAIRY
        CEREAL
        LEGUME
        SWEETS
        BEVERAGE
        OTHER
    }

    enum DietType {
        OMNIVORE
        VEGETARIAN
        VEGAN
        MEDITERRANEAN
        HEALTHY
        KETOGENIC
    }

    enum UnitType {
        GRAMS
        KILOGRAMS
        MILLILITERS
        LITERS
        PIECES
    }

    enum ShoppingListStatus {
        DRAFT
        ACTIVE
        COMPLETED
        CANCELLED
    }

    enum DayOfWeek {
        MONDAY
        TUESDAY
        WEDNESDAY
        THURSDAY
        FRIDAY
        SATURDAY
        SUNDAY
    }

    enum MealType {
        LUNCH
        DINNER
    }
}

package "indispensabile.model" {

    class User <<Entity>> {
        - id: int
        - username: String
        - email: String
        - password: String
        - dietPreference: String
        - temporaryExclusions: String
        - failedLoginAttempts: int
        - lockoutUntil: LocalDateTime
        - onboardingCompleted: boolean
        - resetToken: String
        - resetTokenExpiry: LocalDateTime
        + getId(): int
        + getUsername(): String
        + getEmail(): String
        + setPassword(rawPassword: String): void
        + setPasswordHash(hashedPassword: String): void
        + verifyPassword(rawPassword: String): boolean
        + getDietPreference(): String
        + setDietPreference(dietPreference: String): void
        + isOnboardingCompleted(): boolean
        + setOnboardingCompleted(completed: boolean): void
    }

    class Allergen <<Entity>> {
        - id: int
        - name: String
        + getId(): int
        + getName(): String
        + setName(name: String): void
    }

    class Balance <<Entity>> {
        - id: int
        - totalSpent: double
        + getId(): int
        + getTotalSpent(): double
        + addExpense(amount: double): void
    }

    class ExpenseRecord <<Entity>> {
        - id: int
        - date: LocalDate
        - amount: double
        - shoppingListId: Integer
        + getId(): int
        + getDate(): LocalDate
        + getAmount(): double
        + setAmount(amount: double): void
        + getShoppingListId(): Integer
        + setShoppingListId(shoppingListId: Integer): void
    }

    class ShoppingList <<Entity>> {
        - id: int
        - creationDate: LocalDate
        - totalSpent: double
        - status: ShoppingListStatus
        + getId(): int
        + getCreationDate(): LocalDate
        + getStatus(): ShoppingListStatus
        + setStatus(status: ShoppingListStatus): void
        + getTotalSpent(): double
        + setTotalSpent(totalSpent: double): void
    }

    class ShoppingListItem <<Entity>> {
        - id: int
        - quantityToBuy: double
        - isBought: boolean
        + getId(): int
        + getQuantityToBuy(): double
        + setQuantityToBuy(quantity: double): void
        + isBought(): boolean
        + markAsBought(): void
    }

    class PantryItem <<Entity>> {
        - id: int
        - quantity: double
        - expirationDate: LocalDate
        + getId(): int
        + getQuantity(): double
        + setQuantity(quantity: double): void
        + decreaseQuantity(amount: double): void
        + getExpirationDate(): LocalDate
        + isExpiringWithin24Hours(): boolean
    }

    class WeeklyMenu <<Entity>> {
        - id: int
        - startDate: LocalDate
        - endDate: LocalDate
        - dietPreference: String
        + getId(): int
        + getStartDate(): LocalDate
        + getEndDate(): LocalDate
        + getDietPreference(): String
        + setDietPreference(dietPreference: String): void
    }

    class Meal <<Entity>> {
        - id: int
        - name: String
        - recipeProcedure: String
        - totalKcal: double
        - day: DayOfWeek
        - time: MealType
        - isConsumed: boolean
        + getId(): int
        + getName(): String
        + getRecipeProcedure(): String
        + getTotalKcal(): double
        + getDay(): DayOfWeek
        + getTime(): MealType
        + isConsumed(): boolean
        + setConsumed(consumed: boolean): void
    }

    class RecipeIngredient <<Entity>> {
        - id: int
        - requiredQuantity: double
        + getId(): int
        + getRequiredQuantity(): double
        + setRequiredQuantity(quantity: double): void
    }

    class Food <<Entity>> {
        - id: int
        - name: String
        - category: FoodCategory
        - unitType: UnitType
        - kcalPerUnit: double
        + getId(): int
        + getName(): String
        + getCategory(): FoodCategory
        + getUnitType(): UnitType
        + getKcalPerUnit(): double
    }

    ' Associazioni e molteplicità (coerenti con SDD 4.2)
    User "1" -- "0..*" Allergen : has >
    User "1" -- "1" Balance : owns >
    User "1" -- "0..*" ShoppingList : owns >
    User "1" -- "0..*" PantryItem : owns >
    User "1" -- "0..*" WeeklyMenu : generates >

    Balance "1" -- "0..*" ExpenseRecord : tracks >
    ShoppingList "1" -- "0..1" ExpenseRecord : generates >
    ShoppingList "1" -- "1..*" ShoppingListItem : contains >

    WeeklyMenu "0..*" -- "0..*" PantryItem : prioritizedItems >
    WeeklyMenu "1" -- "14" Meal : contains >
    Meal "1" -- "1..*" RecipeIngredient : composed of >

    ShoppingListItem "0..*" -- "1" Food : refers to >
    PantryItem "0..*" -- "1" Food : refers to >
    RecipeIngredient "0..*" -- "1" Food : refers to >
}
@enduml
```

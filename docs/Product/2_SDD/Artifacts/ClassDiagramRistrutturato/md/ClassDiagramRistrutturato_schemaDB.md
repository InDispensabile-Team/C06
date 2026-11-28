# SDD 4.2 - Class Diagram Ristrutturato e Schema Relazionale Database

## Contesto per gli Agenti di Sviluppo e Testing
- **Documento sorgente:** System Design Document (SDD) — Sezione `4.2 Class Diagram Ristrutturato` e tabelle di mapping relazionale (12 tabelle).
- **Scopo del file:** Fornire la specifica completa del modello dati ristrutturato (11 Entity + 6 Enum) e lo schema relazionale delle 12 tabelle su **MySQL 8 (InnoDB)** / **H2 (`MODE=MySQL`)**, già allineato a `schema.sql`, `database.sql`, `ODD 2.2/2.3` e ai requisiti del RAD.

---

## Regole Critiche di Riconciliazione per gli Agenti (`SDD 4.2` ↔ `schema.sql` / `database.sql` ↔ `ODD`)
Quando si scrive codice JDBC (`InDispensabileDAO`) o migrazioni SQL, applicare le seguenti regole vincolanti:
1. **Convenzione Nomi Colonne:** Le query JDBC devono usare sempre i nomi esatti in **`snake_case` inglese** definiti in `schema.sql` e `database.sql` (`email`, `name`, `expiration_date`, `total_spent`, `quantity_to_buy`, `required_quantity`, `is_consumed`, `shopping_list_id`, `failed_login_attempts`, `lockout_until`, `onboarding_completed`, `reset_token`, `reset_token_expiry`).
2. **`ExpenseRecord.shopping_list_id` (Spese Manuali `RF_GEC_02` + Molteplicità `0..1`):**
   - La colonna è **`INT NULL`**, con vincolo **`UNIQUE (shopping_list_id)`** e **`ON DELETE SET NULL`** (consente spese manuali non associate a una lista della spesa ed evita conflitti con `ON DELETE CASCADE` su `User`).
3. **`User.diet_preference` e `WeeklyMenu.diet_preference` (`DG_05` / `ODG_05` / `RNF_S_01`):**
   - Definiti su DB come **`VARCHAR(100) NOT NULL`** (e come `String` nel Model Java) per consentire il caricamento dinamico di nuovi stili alimentari dal file esterno `src/main/resources/diets.json` senza `ALTER TABLE` o ricompilazione. L'enum `DietType` rappresenta l'insieme degli stili predefiniti.
4. **Nomi Tabella Ponte & Foreign Key:**
   - Tabella ponte normalizzata senza accento: **`weekly_menu_pantry`**.
   - In `pantry_item`, le chiavi esterne sono esplicitamente `FK(user.id)` su `user_id` e `FK(food.id)` su `food_id`.
5. **Vincoli di Dominio (`CHECK`):**
   - `pantry_item.quantity >= 0` (il valore `0` rappresenta lo stato transitorio al consumo del pasto prima della rimozione automatica tramite Observer; `PantryControl` impone comunque `quantity > 0` in fase di inserimento manuale).
   - `shopping_list_item.quantity_to_buy > 0`, `recipe_ingredient.required_quantity > 0`, `expense_record.amount >= 0`.

---

## 1. Diagramma PlantUML (`SDD 4.2 Class Diagram Ristrutturato`)

```plantuml
@startuml
title SDD 4.2: Class Diagram Ristrutturato - InDispensabile
skinparam classAttributeIconSize 0
skinparam shadowing false
skinparam defaultFontName Arial
skinparam linetype ortho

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

class User {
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
}

class Allergen {
    - id: int
    - name: String
}

class Balance {
    - id: int
    - totalSpent: double
}

class ExpenseRecord {
    - id: int
    - date: LocalDate
    - amount: double
    - shoppingListId: Integer
}

class ShoppingList {
    - id: int
    - creationDate: LocalDate
    - totalSpent: double
    - status: ShoppingListStatus
}

class ShoppingListItem {
    - id: int
    - quantityToBuy: double
    - isBought: boolean
}

class PantryItem {
    - id: int
    - quantity: double
    - expirationDate: LocalDate
}

class WeeklyMenu {
    - id: int
    - startDate: LocalDate
    - endDate: LocalDate
    - dietPreference: String
}

class Meal {
    - id: int
    - name: String
    - recipeProcedure: String
    - totalKcal: double
    - day: DayOfWeek
    - time: MealType
    - isConsumed: boolean
}

class RecipeIngredient {
    - id: int
    - requiredQuantity: double
}

class Food {
    - id: int
    - name: String
    - category: FoodCategory
    - unitType: UnitType
    - kcalPerUnit: double
}

' Associazioni e Composizioni
User "1" --> "0..*" Allergen : has >
User "1" *-- "1" Balance : owns >
User "1" *-- "0..*" ShoppingList : owns >
User "1" *-- "0..*" PantryItem : owns >
User "1" *-- "0..*" WeeklyMenu : generates >

Balance "1" *-- "0..*" ExpenseRecord : tracks >
ShoppingList "1" --> "0..1" ExpenseRecord : generates >
ShoppingList "1" *-- "1..*" ShoppingListItem : contains >

WeeklyMenu "0..*" --> "0..*" PantryItem : prioritizedItems >
WeeklyMenu "1" *-- "14" Meal : contains >
Meal "1" *-- "1..*" RecipeIngredient : composed of >

ShoppingListItem "0..*" --> "1" Food : refers to >
PantryItem "0..*" --> "1" Food : refers to >
RecipeIngredient "0..*" --> "1" Food : refers to >
@enduml
```

---

## 2. Tabelle dello Schema Relazionale (12 Tabelle — `ENGINE=InnoDB`)

### 2.1 `User`
| Nome (SDD) | Colonna SQL (`schema.sql` / `database.sql`) | Tipo | Vincolo | Key |
| :--- | :--- | :--- | :--- | :--- |
| `Id` | `id` | `INT` | `NOT NULL, AUTO_INCREMENT` | `PK` |
| `Username` | `username` | `VARCHAR(255)` | `NOT NULL` | — |
| `E-mail` | `email` | `VARCHAR(255)` | `NOT NULL, UNIQUE` | — |
| `Password` | `password` | `VARCHAR(255)` | `NOT NULL` *(hash jBCrypt)* | — |
| `DietPreference` | `diet_preference` | `VARCHAR(100)` | `NOT NULL, DEFAULT 'OMNIVORE'` *(valori da `diets.json`)* | — |
| `TemporaryExclusions` | `temporary_exclusions` | `TEXT` | `NULL` | — |
| `FailedLoginAttempts` | `failed_login_attempts` | `INT` | `NOT NULL, DEFAULT 0` | — |
| `LockoutUntil` | `lockout_until` | `TIMESTAMP` | `NULL` *(blocco 15 min se `>= 3` fallimenti)* | — |
| `OnboardingCompleted` | `onboarding_completed` | `BOOLEAN` | `NOT NULL, DEFAULT FALSE` *(`RNF_U_02`)* | — |
| `ResetToken` | `reset_token` | `VARCHAR(255)` | `NULL` *(`RF_GPR_06`)* | — |
| `ResetTokenExpiry` | `reset_token_expiry` | `TIMESTAMP` | `NULL` *(`RF_GPR_06`)* | — |

---

### 2.2 `Allergen`
| Nome (SDD) | Colonna SQL (`schema.sql` / `database.sql`) | Tipo | Vincolo | Key |
| :--- | :--- | :--- | :--- | :--- |
| `Id` | `id` | `INT` | `NOT NULL, AUTO_INCREMENT` | `PK` |
| `Name` | `name` | `VARCHAR(255)` | `NOT NULL` | — |
| `User_Id` | `user_id` | `INT` | `NOT NULL` | `FK(user.id)` |

---

### 2.3 `Balance`
| Nome (SDD) | Colonna SQL (`schema.sql` / `database.sql`) | Tipo | Vincolo | Key |
| :--- | :--- | :--- | :--- | :--- |
| `Id` | `id` | `INT` | `NOT NULL, AUTO_INCREMENT` | `PK` |
| `TotalSpent` | `total_spent` | `DECIMAL(10,2)` | `NOT NULL, DEFAULT 0.00` | — |
| `User_Id` | `user_id` | `INT` | `NOT NULL, UNIQUE` | `FK(user.id)` |

---

### 2.4 `ExpenseRecord` *(SDD: `Expense Record`)*
| Nome (SDD) | Colonna SQL (`schema.sql` / `database.sql`) | Tipo | Vincolo | Key |
| :--- | :--- | :--- | :--- | :--- |
| `Id` | `id` | `INT` | `NOT NULL, AUTO_INCREMENT` | `PK` |
| `Date` | `date` | `DATE` | `NOT NULL` | — |
| `Amount` | `amount` | `DECIMAL(10,2)` | `NOT NULL, CHECK (amount >= 0)` | — |
| `Balance_Id` | `balance_id` | `INT` | `NOT NULL` | `FK(balance.id)` |
| `Shopping_list_Id` | `shopping_list_id` | `INT` | `NULL, UNIQUE, ON DELETE SET NULL` *(nullable per `RF_GEC_02` spese manuali)* | `FK(shopping_list.id)` |

---

### 2.5 `Food`
| Nome (SDD) | Colonna SQL (`schema.sql` / `database.sql`) | Tipo | Vincolo | Key |
| :--- | :--- | :--- | :--- | :--- |
| `Id` | `id` | `INT` | `NOT NULL, AUTO_INCREMENT` | `PK` |
| `Name` | `name` | `VARCHAR(255)` | `NOT NULL` | — |
| `Category` | `category` | `ENUM(FoodCategory)` | `NOT NULL` | — |
| `UnitType` | `unit_type` | `ENUM(UnitType)` | `NOT NULL` | — |
| `KcalPerUnit` | `kcal_per_unit` | `DOUBLE` | `NOT NULL` | — |

---

### 2.6 `PantryItem`
| Nome (SDD) | Colonna SQL (`schema.sql` / `database.sql`) | Tipo | Vincolo | Key |
| :--- | :--- | :--- | :--- | :--- |
| `Id` | `id` | `INT` | `NOT NULL, AUTO_INCREMENT` | `PK` |
| `Quantity` | `quantity` | `DOUBLE` | `NOT NULL, CHECK (quantity >= 0)` *(`0` stato transitorio Observer; `> 0` in input su `PantryControl`)* | — |
| `ExpirationDate` | `expiration_date` | `DATE` | `NOT NULL` | — |
| `User_Id` | `user_id` | `INT` | `NOT NULL` | `FK(user.id)` |
| `Food_Id` | `food_id` | `INT` | `NOT NULL` | `FK(food.id)` |

---

### 2.7 `ShoppingList`
| Nome (SDD) | Colonna SQL (`schema.sql` / `database.sql`) | Tipo | Vincolo | Key |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `id` | `INT` | `NOT NULL, AUTO_INCREMENT` | `PK` |
| `creationDate` | `creation_date` | `DATE` | `NOT NULL` | — |
| `totalSpent` | `total_spent` | `DECIMAL(10,2)` | `NOT NULL, DEFAULT 0.00` | — |
| `status` | `status` | `ENUM(ShoppingListStatus)` | `NOT NULL, DEFAULT 'DRAFT'` | — |
| `user_id` | `user_id` | `INT` | `NOT NULL` | `FK(user.id)` |

---

### 2.8 `ShoppingListItem`
| Nome (SDD) | Colonna SQL (`schema.sql` / `database.sql`) | Tipo | Vincolo | Key |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `id` | `INT` | `NOT NULL, AUTO_INCREMENT` | `PK` |
| `quantityToBuy` | `quantity_to_buy` | `DOUBLE` | `NOT NULL, CHECK (quantity_to_buy > 0)` | — |
| `isBought` | `is_bought` | `BOOLEAN` | `NOT NULL, DEFAULT FALSE` | — |
| `shopping_list_id` | `shopping_list_id` | `INT` | `NOT NULL` | `FK(shopping_list.id)` |
| `food_id` | `food_id` | `INT` | `NOT NULL` | `FK(food.id)` |

---

### 2.9 `WeeklyMenu`
| Nome (SDD) | Colonna SQL (`schema.sql` / `database.sql`) | Tipo | Vincolo | Key |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `id` | `INT` | `NOT NULL, AUTO_INCREMENT` | `PK` |
| `startDate` | `start_date` | `DATE` | `NOT NULL` | — |
| `endDate` | `end_date` | `DATE` | `NOT NULL` | — |
| `dietPreference` | `diet_preference` | `VARCHAR(100)` | `NOT NULL` *(alimentato dinamicamente da `diets.json`, `DG_05` / `RNF_S_01`; `DietType` come preset)* | — |
| `user_id` | `user_id` | `INT` | `NOT NULL` | `FK(user.id)` |

---

### 2.10 `Weekly_Menu_Pantry`
| Nome (SDD) | Colonna SQL (`schema.sql` / `database.sql`) | Tipo | Vincolo | Key |
| :--- | :--- | :--- | :--- | :--- |
| `weekly_menu_id` | `weekly_menu_id` | `INT` | `NOT NULL` | `PK, FK(weekly_menu.id)` |
| `pantry_item_id` | `pantry_item_id` | `INT` | `NOT NULL` | `PK, FK(pantry_item.id)` |

---

### 2.11 `Meal`
| Nome (SDD) | Colonna SQL (`schema.sql` / `database.sql`) | Tipo | Vincolo | Key |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `id` | `INT` | `NOT NULL, AUTO_INCREMENT` | `PK` |
| `name` | `name` | `VARCHAR(255)` | `NOT NULL` | — |
| `recipeProcedure` | `recipe_procedure` | `TEXT` | `NULL` | — |
| `totalKcal` | `total_kcal` | `DOUBLE` | `NOT NULL` | — |
| `day` | `day` | `ENUM(DayOfWeek)` | `NOT NULL` | — |
| `time` | `time` | `ENUM('LUNCH', 'DINNER')` | `NOT NULL` | — |
| `isConsumed` | `is_consumed` | `BOOLEAN` | `NOT NULL, DEFAULT FALSE` | — |
| `weekly_menu_id` | `weekly_menu_id` | `INT` | `NOT NULL` | `FK(weekly_menu.id)` |

---

### 2.12 `RecipeIngredient`
| Nome (SDD) | Colonna SQL (`schema.sql` / `database.sql`) | Tipo | Vincolo | Key |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `id` | `INT` | `NOT NULL, AUTO_INCREMENT` | `PK` |
| `requiredQuantity` | `required_quantity` | `DOUBLE` | `NOT NULL, CHECK (required_quantity > 0)` | — |
| `meal_id` | `meal_id` | `INT` | `NOT NULL` | `FK(meal.id)` |
| `food_id` | `food_id` | `INT` | `NOT NULL` | `FK(food.id)` |

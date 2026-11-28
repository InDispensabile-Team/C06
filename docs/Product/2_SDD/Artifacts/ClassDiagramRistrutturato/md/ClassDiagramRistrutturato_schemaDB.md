# SDD 4.2 - Class Diagram Ristrutturato e Schema Relazionale Database

## Contesto per gli Agenti di Sviluppo e Testing
- **Documento sorgente:** System Design Document (SDD v1.0) — Sezione `4.2 Class Diagram Ristrutturato` e tabelle di mapping relazionale (12 tabelle).
- **Scopo del file:** Fornire la specifica completa del modello dati ristrutturato (11 Entity + 6 Enum) e lo schema relazionale delle 12 tabelle su **MySQL (InnoDB)**, includendo le regole di riconciliazione obbligatorie con `database.sql`, `ODD 2.3` e i requisiti del RAD.

---

## Regole Critiche di Riconciliazione per gli Agenti (`SDD 4.2` ↔ `database.sql` ↔ `ODD`)
Quando si scrive codice JDBC (`InDispensabileDAO`) o migrazioni SQL, applicare le seguenti correzioni già validate in fase di QA:
1. **Convenzione Nomi Colonne:** Nelle tabelle SDD alcune colonne compaiono in `PascalCase`/`camelCase` o italiano (`E-mail`, `Nome`, `ExpirationDate`), mentre **`database.sql` adotta `snake_case` inglese** su tutte le colonne (`email`, `name`, `expiration_date`, `total_spent`, `quantity_to_buy`, `required_quantity`, `is_consumed`, `shopping_list_id`, ecc.). **Le query JDBC devono usare sempre i nomi esatti di `database.sql` (`snake_case`).**
2. **`ExpenseRecord.shopping_list_id` (Spese Manuali + Molteplicità `0..1`):**
   - Per supportare `RF_GEC_02` (*Aggiunta Spesa Manuale*) e la molteplicità `0..1` del Class Diagram, la colonna deve essere **`INT NULL`**, con vincolo **`UNIQUE (shopping_list_id)`** e **`ON DELETE SET NULL`** (evitando `ON DELETE RESTRICT` che confligge con il `CASCADE` su `User`).
3. **`WeeklyMenu.diet_preference` (`DG_05` / `RNF_S_01`):**
   - Nell'SDD è indicato come `ENUM(DietType)`. Per consentire il caricamento dinamico di nuovi stili alimentari da file esterno senza `ALTER TABLE` o ricompilazione (`RNF_S_01`), su MySQL usare **`VARCHAR(100) NOT NULL`** validando i valori lato Java tramite il loader di configurazione.
4. **Nomi Tabella Ponte & Foreign Key:**
   - Normalizzare `Weekly_Menù_Pantry` (con accento nell'SDD) in **`Weekly_Menu_Pantry`** (come in `database.sql`).
   - In `PantryItem`, le chiavi esterne sono esplicitamente `FK(User.id)` su `user_id` e `FK(Food.id)` su `food_id`.
5. **Vincoli di Dominio Consigliati (MySQL 8 `CHECK`):** `PantryItem.quantity > 0`, `ShoppingListItem.quantity_to_buy > 0`, `RecipeIngredient.required_quantity > 0`, `ExpenseRecord.amount >= 0`.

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
    - dietPreference: DietType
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
| Nome (SDD) | Colonna SQL (`database.sql`) | Tipo | Vincolo | Key |
| :--- | :--- | :--- | :--- | :--- |
| `Id` | `id` | `INT` | `NOT NULL, AUTO_INCREMENT` | `PK` |
| `Username` | `username` | `VARCHAR(255)` | `NOT NULL` | — |
| `E-mail` | `email` | `VARCHAR(255)` | `NOT NULL, UNIQUE` | — |
| `Password` | `password` | `VARCHAR(255)` | `NOT NULL` *(hash jBCrypt)* | — |

*(Opzionale per `DG_02` su DB: `failed_attempts INT NOT NULL DEFAULT 0`, `lockout_until DATETIME NULL`; per `RNF_U_02`: `onboarding_completed BOOLEAN NOT NULL DEFAULT FALSE`.)*

---

### 2.2 `Allergen`
| Nome (SDD) | Colonna SQL (`database.sql`) | Tipo | Vincolo | Key |
| :--- | :--- | :--- | :--- | :--- |
| `Id` | `id` | `INT` | `NOT NULL, AUTO_INCREMENT` | `PK` |
| `Name` | `name` | `VARCHAR(255)` | `NOT NULL` | — |
| `User_Id` | `user_id` | `INT` | `NOT NULL` | `FK(User.id)` |

---

### 2.3 `Balance`
| Nome (SDD) | Colonna SQL (`database.sql`) | Tipo | Vincolo | Key |
| :--- | :--- | :--- | :--- | :--- |
| `Id` | `id` | `INT` | `NOT NULL, AUTO_INCREMENT` | `PK` |
| `TotalSpent` | `total_spent` | `DECIMAL(10,2)` | `NOT NULL, DEFAULT 0.00` | — |
| `User_Id` | `user_id` | `INT` | `NOT NULL, UNIQUE` | `FK(User.id)` |

---

### 2.4 `ExpenseRecord` *(SDD: `Expense Record`)*
| Nome (SDD) | Colonna SQL (`database.sql`) | Tipo | Vincolo | Key |
| :--- | :--- | :--- | :--- | :--- |
| `Id` | `id` | `INT` | `NOT NULL, AUTO_INCREMENT` | `PK` |
| `Date` | `date` | `DATE` | `NOT NULL` | — |
| `Amount` | `amount` | `DECIMAL(10,2)` | `NOT NULL` *(CHECK `>= 0`)* | — |
| `Balance_Id` | `balance_id` | `INT` | `NOT NULL` | `FK(Balance.id)` |
| `Shopping_list_Id` | `shopping_list_id` | `INT` | `NULL, UNIQUE` *(in SDD: `NOT NULL`; reso `NULL` per `RF_GEC_02` spese manuali)* | `FK(ShoppingList.id)` |

---

### 2.5 `Food`
| Nome (SDD) | Colonna SQL (`database.sql`) | Tipo | Vincolo | Key |
| :--- | :--- | :--- | :--- | :--- |
| `Id` | `id` | `INT` | `NOT NULL, AUTO_INCREMENT` | `PK` |
| `Nome` | `name` | `VARCHAR(255)` | `NOT NULL` | — |
| `Category` | `category` | `ENUM(FoodCategory)` | `NOT NULL` | — |
| `UnitType` | `unit_type` | `ENUM(UnitType)` | `NOT NULL` | — |
| `KcalPerUnit` | `kcal_per_unit` | `DOUBLE` | `NOT NULL` | — |

---

### 2.6 `PantryItem`
| Nome (SDD) | Colonna SQL (`database.sql`) | Tipo | Vincolo | Key |
| :--- | :--- | :--- | :--- | :--- |
| `Id` | `id` | `INT` | `NOT NULL, AUTO_INCREMENT` | `PK` |
| `Quantity` | `quantity` | `DOUBLE` | `NOT NULL` *(CHECK `> 0`)* | — |
| `ExpirationDate` | `expiration_date` | `DATE` | `NOT NULL` | — |
| `User_Id` | `user_id` | `INT` | `NOT NULL` | `FK(User.id)` |
| `Food_Id` | `food_id` | `INT` | `NOT NULL` | `FK(Food.id)` |

---

### 2.7 `ShoppingList`
| Nome (SDD) | Colonna SQL (`database.sql`) | Tipo | Vincolo | Key |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `id` | `INT` | `NOT NULL, AUTO_INCREMENT` | `PK` |
| `creationDate` | `creation_date` | `DATE` | `NOT NULL` | — |
| `totalSpent` | `total_spent` | `DECIMAL(10,2)` | `NOT NULL, DEFAULT 0.00` | — |
| `status` | `status` | `ENUM(ShoppingListStatus)` | `NOT NULL, DEFAULT 'DRAFT'` | — |
| `user_id` | `user_id` | `INT` | `NOT NULL` | `FK(User.id)` |

---

### 2.8 `ShoppingListItem`
| Nome (SDD) | Colonna SQL (`database.sql`) | Tipo | Vincolo | Key |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `id` | `INT` | `NOT NULL, AUTO_INCREMENT` | `PK` |
| `quantityToBuy` | `quantity_to_buy` | `DOUBLE` | `NOT NULL` *(CHECK `> 0`)* | — |
| `isBought` | `is_bought` | `BOOLEAN` | `NOT NULL, DEFAULT FALSE` | — |
| `shopping_list_id` | `shopping_list_id` | `INT` | `NOT NULL` | `FK(ShoppingList.id)` |
| `food_id` | `food_id` | `INT` | `NOT NULL` | `FK(Food.id)` |

---

### 2.9 `WeeklyMenu`
| Nome (SDD) | Colonna SQL (`database.sql`) | Tipo | Vincolo | Key |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `id` | `INT` | `NOT NULL, AUTO_INCREMENT` | `PK` |
| `startDate` | `start_date` | `DATE` | `NOT NULL` | — |
| `endDate` | `end_date` | `DATE` | `NOT NULL` | — |
| `dietPreference` | `diet_preference` | `ENUM(DietType)` *(consigliato `VARCHAR(100)` per `DG_05`)* | `NOT NULL` | — |
| `user_id` | `user_id` | `INT` | `NOT NULL` | `FK(User.id)` |

---

### 2.10 `Weekly_Menu_Pantry` *(SDD: `Weekly_Menù_Pantry`)*
| Nome (SDD) | Colonna SQL (`database.sql`) | Tipo | Vincolo | Key |
| :--- | :--- | :--- | :--- | :--- |
| `weekly_menu_id` | `weekly_menu_id` | `INT` | `NOT NULL` | `PK, FK(WeeklyMenu.id)` |
| `pantry_item_id` | `pantry_item_id` | `INT` | `NOT NULL` | `PK, FK(PantryItem.id)` |

---

### 2.11 `Meal`
| Nome (SDD) | Colonna SQL (`database.sql`) | Tipo | Vincolo | Key |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `id` | `INT` | `NOT NULL, AUTO_INCREMENT` | `PK` |
| `name` | `name` | `VARCHAR(255)` | `NOT NULL` | — |
| `recipeProcedure` | `recipe_procedure` | `TEXT` | `NULL` | — |
| `totalKcal` | `total_kcal` | `DOUBLE` | `NOT NULL` | — |
| `day` | `day` | `ENUM(DayOfWeek)` | `NOT NULL` | — |
| `time` | `time` | `ENUM('LUNCH', 'DINNER')` | `NOT NULL` | — |
| `isConsumed` | `is_consumed` | `BOOLEAN` | `NOT NULL, DEFAULT FALSE` | — |
| `weekly_menu_id` | `weekly_menu_id` | `INT` | `NOT NULL` | `FK(WeeklyMenu.id)` |

---

### 2.12 `RecipeIngredient`
| Nome (SDD) | Colonna SQL (`database.sql`) | Tipo | Vincolo | Key |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `id` | `INT` | `NOT NULL, AUTO_INCREMENT` | `PK` |
| `requiredQuantity` | `required_quantity` | `DOUBLE` | `NOT NULL` *(CHECK `> 0`)* | — |
| `meal_id` | `meal_id` | `INT` | `NOT NULL` | `FK(Meal.id)` |
| `food_id` | `food_id` | `INT` | `NOT NULL` | `FK(Food.id)` |
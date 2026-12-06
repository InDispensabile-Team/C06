# Contesto Locale — Model Layer (`indispensabile.model`)
- Fonte di verità: `docs/Product/3_ODD/Artifacts/ClassDiagram/ModelLayer/**/*.md` e `docs/Product/2_SDD/Artifacts/ClassDiagramRistrutturato/md/ClassDiagramRistrutturato_schemaDB.md`.
- Contiene esattamente **11 Entity** (`User`, `Allergen`, `Balance`, `ExpenseRecord`, `Food`, `PantryItem`, `ShoppingList`, `ShoppingListItem`, `WeeklyMenu`, `Meal`, `RecipeIngredient`) e **6 Enum** in `enums/` (`FoodCategory`, `DietType`, `UnitType`, `ShoppingListStatus`, `DayOfWeek`, `MealType`).
- Tutti gli attributi sono `private` (Information Hiding). Validare gli invarianti nei setter (es. `quantity >= 0`, `amount >= 0`, `requiredQuantity > 0`).
- `PantryItem` espone `isExpiringWithin24Hours()` per `RF_GDP_05`.
- `ExpenseRecord.shoppingListId` è `Integer` (nullable) per supportare sia checkout sia spesa manuale (`RF_GEC_02`).
- **Vietato** importare `java.sql.*` o `jakarta.servlet.*` in questo package.

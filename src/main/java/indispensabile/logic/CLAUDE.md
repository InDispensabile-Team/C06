# Contesto Locale — Logic Layer (`indispensabile.logic`)
- Fonte di verità: `docs/Product/3_ODD/Artifacts/` (Logic Layer, Facade Pattern, Observer Pattern).
- I 5 Controller principali sono: `AuthProfileControl`, `PantryControl`, `MealPlanControl`, `ShoppingListControl`, `EconomicControl`.
- **Facade:** `AIPlanningFacade` coordina `AuthProfileControl`, `PantryControl`, `AIEngine` e `InDispensabileDAO` per `UC_GIA_03`. Implementare verifica anti-allergeni sui piatti restituiti da `AIEngine` con retry automatico se rilevato un allergene utente.
- **Observer (Push):** `Subject` (astratta) + `Observer` (interfaccia con `update(Meal meal)`). `MealPlanControl` estende `Subject`; registrare SEMPRE `PantryControl` per 1° e `ShoppingListControl` per 2°.
- Validatori dedicati in `validator/` (`PasswordValidator`, `DateValidator`) ed eccezioni di dominio in `exception/`.
- **Vietato** importare `jakarta.servlet.*` o scrivere query SQL in questo package.

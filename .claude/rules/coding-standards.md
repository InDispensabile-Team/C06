# Coding Standards & Linee Guida Implementative (ODD 1.8)

## 1. Convenzioni di Naming
- **Classi & Enum:** `UpperCamelCase` (`PantryItem`, `InDispensabileDAO`, `AIPlanningFacade`).
- **Metodi & Variabili Java:** `lowerCamelCase` (`expirationDate`, `recordMealConsumption`).
- **Costanti ed Enum values:** `UPPER_SNAKE_CASE` (`MEDITERRANEAN`, `COMPLETED`, `LUNCH`).
- **Tabelle e colonne DB:** `lower_snake_case` (`pantry_item`, `expiration_date`, `shopping_list_id`).
    - Il mapping `snake_case` (DB) ↔ `camelCase` (Java) avviene **esclusivamente** in `InDispensabileDAO`.

## 2. Separazione delle Responsabilità (3-Tier MVC)
- **Servlet (`presentation`):** leggono i parametri HTTP, controllano la sessione (`AuthFilter`), invocano un metodo del Controller in `logic` e fanno forward/redirect alla view o restituiscono JSON. **Vietato** scrivere SQL o business logic nelle Servlet o nelle JSP.
- **Controller (`logic`):** implementano regole di dominio, validazioni e coordinamento pattern. Non importano mai classi `jakarta.servlet.*`.
- **DAO (`persistence`):** incapsula tutte le query JDBC e gestisce connessioni/transazioni. Non contiene logica di presentazione.
- **Model (`model`):** attributi rigorosamente `private`, getter/setter con controlli di coerenza (es. quantità `>= 0`), nessun import JDBC o Servlet.

## 3. Contratti e Javadoc
- Ogni metodo pubblico di `logic` e `persistence` deve includere Javadoc conciso con precondizioni (`@pre`), postcondizioni (`@post`) ed eccezioni lanciate (`@throws`).
- Usare eccezioni di dominio dedicate in `indispensabile.logic.exception` (es. `ValidationException`, `AuthenticationException`, `AccountLockedException`, `DataAccessException`) invece di `RuntimeException` generiche.

## 4. Standard di Testing (Category Partition + Mockito + JaCoCo)
- Ogni Controller e Validatore deve avere test unitari dedicati in `src/test/java/indispensabile/...`.
- Per ogni metodo con validazione input o condizioni di bordo, applicare **Category Partition** tramite `@ParameterizedTest` + `@CsvSource` o `@MethodSource`, documentando in un commento in testa al test le classi di equivalenza e i boundary values.
- Usare **Mockito** per isolare `InDispensabileDAO` e `AIEngine` nei test unitari; usare `Mockito.inOrder(...)` per verificare l'ordine degli Observer (`PantryControl` prima di `ShoppingListControl`).
- Per i test di integrazione su `InDispensabileDAO`, usare un database H2 in-memory pulito (`jdbc:h2:mem:testdb;MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1`) inizializzato con `schema.sql` prima di ogni suite.

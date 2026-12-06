# ODD 1.7.1 - Design Pattern Facade (GoF Structural Pattern)

## Contesto per l'Agente di Sviluppo
- **Progetto:** InDispensabile (WebApp Java/Jakarta Servlet su Apache Tomcat, architettura 3-Tier + MVC).
- **Package coinvolti:** `indispensabile.logic` (Facade, Controller, `AIEngine`), `indispensabile.persistence` (`InDispensabileDAO`), `indispensabile.model` (Entity ed Enum).
- **Caso d'uso principale:** `UC_GIA_01` (Generazione Piano Alimentare Settimanale) e suggerimenti anti-spreco su alimenti in scadenza.
- **Obiettivi progettuali soddisfatti:** `ODG_05` (Alta Coesione e Basso Accoppiamento), `ODG_03` (Asincronia e prestazioni < 30 secondi), `ODG_01` (Persistenza transazionale ACID).

## Mappatura dei Ruoli GoF
- **Client (`MealPlanControl`):** Invoca esclusivamente i metodi ad alto livello esposti dalla Facade (`generateWeeklyPlan`, `getExpirationSuggestions`) tramite il riferimento privato `-planningFacade: AIPlanningFacade`, senza dipendere direttamente dai sottosistemi interni.
- **Facade (`AIPlanningFacade`):** Fornisce un'interfaccia unificata e incapsula l'orchestrazione tra profilazione, dispensa, motore IA e persistenza.
- **Sottosistemi Orchestrati:**
  - `AuthProfileControl`: fornisce stile alimentare (`String`, caricato da `diets.json`) e allergeni/esclusioni (`List<Allergen>`).
  - `PantryControl`: fornisce gli alimenti disponibili in dispensa con priorità a quelli prossimi alla scadenza (`List<PantryItem>`).
  - `AIEngine`: interagisce con le API esterne del motore IA (con serializzazione/deserializzazione JSON tramite Jackson/Gson) per elaborare il `WeeklyMenu` o i pasti suggeriti.
  - `InDispensabileDAO`: persiste in modo atomico il `WeeklyMenu` generato (insieme ai 14 `Meal` e relativi `RecipeIngredient`) su MySQL InnoDB.

## Flusso di Esecuzione (Runtime)
1. `MealPlanControl` riceve la richiesta dal Presentation Layer (`AIPlanningGUI`) e invoca `planningFacade.generateWeeklyPlan(userId)`.
2. `AIPlanningFacade` chiama `authProfileControl.getDietaryProfile(userId)` e `authProfileControl.getUserAllergens(userId)`.
3. `AIPlanningFacade` chiama `pantryControl.getExpiringItems(userId)` per ottenere le scorte in scadenza da prioritizzare.
4. `AIPlanningFacade` invoca `aiEngine.generateWeeklyMenu(expiringItems, diet, allergens)`.
5. `AIPlanningFacade` verifica che nei 14 piatti restituiti non siano presenti allergeni dell'utente (con retry automatico fino a 3 tentativi in caso di violazione, `UC_GIA_01` Alt. 3), poi rende persistente il risultato chiamando `indispensabileDAO.saveWeeklyMenu(menu)`.
6. `AIPlanningFacade` restituisce l'istanza `WeeklyMenu` a `MealPlanControl`.

*(Flusso analogo per `getExpirationSuggestions(userId)`: recupera allergeni e scorte in scadenza, invoca `aiEngine.suggestMealsFromExpiring(expiringItems, allergens)` e restituisce `List<Meal>`).*

## Vincoli Implementativi Obbligatori
- **Asincronia (`ODG_03`):** L'invocazione verso `AIEngine` deve essere eseguita in modo non bloccante (es. `CompletableFuture` / thread dedicato) con timeout coerente al vincolo di risposta inferiore ai 30 secondi.
- **Validazione Contratti (`ODG_06`):** Validare `userId > 0` in ingresso sollevando `IllegalArgumentException` in caso di violazione.
- **Gestione Errori e ACID (`ODG_01`):** Se il salvataggio in `InDispensabileDAO.saveWeeklyMenu(menu)` fallisce, eseguire rollback esplicito e propagare un'eccezione di dominio verso `MealPlanControl` senza alterare lo stato in memoria.
- **Incapsulamento:** Nessuna classe del Presentation Layer o `MealPlanControl` deve importare o invocare direttamente `AIEngine`.

## Diagramma PlantUML

```plantuml
@startuml
title ODD: Design Pattern Facade - InDispensabile (GoF Structural Pattern)
skinparam classAttributeIconSize 0
skinparam shadowing false
skinparam defaultFontName Arial
skinparam linetype ortho

class MealPlanControl <<Control>> {
    - planningFacade: AIPlanningFacade
    + generateWeeklyPlan(userId: int): WeeklyMenu
    + getExpirationSuggestions(userId: int): List<Meal>
}

class AIPlanningFacade <<Facade>> {
    - authProfileControl: AuthProfileControl
    - pantryControl: PantryControl
    - aiEngine: AIEngine
    - indispensabileDAO: InDispensabileDAO
    + generateWeeklyPlan(userId: int): WeeklyMenu
    + getExpirationSuggestions(userId: int): List<Meal>
}

package "Sottosistemi Orchestrati" {
    class AuthProfileControl <<Control>> {
        + getDietaryProfile(userId: int): String
        + getUserAllergens(userId: int): List<Allergen>
    }

    class PantryControl <<Control>> {
        + getExpiringItems(userId: int): List<PantryItem>
    }

    class AIEngine <<Service>> {
        + generateWeeklyMenu(expiringItems: List<PantryItem>, diet: String, allergens: List<Allergen>): WeeklyMenu
        + suggestMealsFromExpiring(expiringItems: List<PantryItem>, allergens: List<Allergen>): List<Meal>
    }

    class InDispensabileDAO <<DAO>> {
        + saveWeeklyMenu(menu: WeeklyMenu): void
    }
}

MealPlanControl --> AIPlanningFacade : <<uses>>
AIPlanningFacade --> AuthProfileControl
AIPlanningFacade --> PantryControl
AIPlanningFacade --> AIEngine
AIPlanningFacade --> InDispensabileDAO

note right of AIPlanningFacade
    Espone un'interfaccia unificata per UC_GIA_01
    e coordina i sottosistemi interni (ODG_05).
end note
@enduml
```

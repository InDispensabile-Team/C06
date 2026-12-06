# SDD 3.2.1 - Diagramma dei Sottosistemi (`InDispensabile`)

## Contesto per gli Agenti di Sviluppo e Testing
- **Documento sorgente:** System Design Document (SDD v1.0) — Sezione `3.2.1 Diagramma dei Sottosistemi`.
- **Scopo del file:** Formalizzare le dipendenze dirette (`<<uses>>`) tra i **6 sottosistemi** della piattaforma per preservare **Alta Coesione** e **Basso Accoppiamento** durante la creazione dei package Java e l'iniezione delle dipendenze.

---

## Matrice delle Dipendenze tra Sottosistemi

| Sottosistema Sorgente | Dipende da (Target) | Motivazione Architetturale | Implementazione ODD Corrispondente |
| :--- | :--- | :--- | :--- |
| **`AuthProfileSubsystem`** | `StorageSubsystem` | Persistenza account, credenziali cifrate e lista allergeni. | `AuthProfileControl` → `InDispensabileDAO` |
| **`PantrySubsystem`** | `AuthProfileSubsystem`, `StorageSubsystem` | Verifica sessione/utente autenticato e operazioni CRUD su `PantryItem`. | `PantryControl` → `InDispensabileDAO` |
| **`AIPlanningSubsystem`** | `AuthProfileSubsystem`, `PantrySubsystem` (`<<uses>>`), `StorageSubsystem` | Recupero profilo dietetico/allergeni, lettura scorte in scadenza, salvataggio `WeeklyMenu` e sincronizzazione consumo pasto. | Orchestrato via **Facade** (`AIPlanningFacade`) e **Observer** (`MealPlanControl` → `PantryControl`, `ShoppingListControl`) |
| **`ShoppingListSubsystem`** | `AuthProfileSubsystem`, `PantrySubsystem` (`<<uses>>`), `EconomicSubsystem` (`<<uses>>`), `StorageSubsystem` | Checkout lista spesa: trasferisce prodotti in dispensa (`PantrySubsystem`) e registra l'importo speso (`EconomicSubsystem`). | `ShoppingListControl` → `PantryControl`, `EconomicControl`, `InDispensabileDAO` |
| **`EconomicSubsystem`** | `AuthProfileSubsystem`, `StorageSubsystem` | Controllo utente autenticato e persistenza/aggregazione di `Balance` ed `ExpenseRecord`. | `EconomicControl` → `InDispensabileDAO` |
| **`StorageSubsystem`** | *(nessuna dipendenza applicativa)* | Strato di persistenza isolato verso MySQL (`InDispensabileDAO`). | `InDispensabileDAO` (`indispensabile.persistence`) |

### Vincolo Anti-Accoppiamento Circolare per gli Agenti
- Nel consumo pasto (`UC_GIA_02`), `AIPlanningSubsystem` **non** deve introdurre dipendenze concrete dirette verso `ShoppingListSubsystem` o `PantrySubsystem`: usare il pattern **Observer (Modello Push)** (`odd_1_7_2_observer_pattern.md`) per mantenere il grafo aciclico.
- Nella generazione del piano (`UC_GIA_01`), centralizzare le dipendenze di `AIPlanningSubsystem` dentro `AIPlanningFacade` (`odd_1_7_1_facade_pattern.md`).

---

## Diagramma PlantUML (`3.2.1 Diagramma dei Sottosistemi`)

```plantuml
@startuml
title SDD 3.2.1: Diagramma dei Sottosistemi - InDispensabile
skinparam shadowing false
skinparam defaultFontName Arial
skinparam componentStyle uml2

component "Gestione Profilazione\n(AuthProfileSubsystem)" as AuthSub
component "Gestione Dispensa Digitale\n(PantrySubsystem)" as PantrySub
component "Gestione Piano Alimentare AI\n(AIPlanningSubsystem)" as AISub
component "InDispensabile DAO\n(StorageSubsystem)" as StorageSub
component "Gestione Tracciabilità Economica\n(EconomicSubsystem)" as EconomicSub
component "Gestione Lista Della Spesa\n(ShoppingListSubsystem)" as ShoppingSub

' Dipendenze verso Profilazione (sessione / profilo utente)
PantrySub ..> AuthSub
AISub ..> AuthSub
ShoppingSub ..> AuthSub
EconomicSub ..> AuthSub

' Dipendenze funzionali <<uses>> tra sottosistemi di business
AISub ..> PantrySub : <<uses>>
ShoppingSub ..> PantrySub : <<uses>>
ShoppingSub ..> EconomicSub : <<uses>>

' Dipendenze uniformi verso lo strato di persistenza DAO
AuthSub ..> StorageSub
PantrySub ..> StorageSub
AISub ..> StorageSub
ShoppingSub ..> StorageSub
EconomicSub ..> StorageSub
@enduml
```

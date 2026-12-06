# RAD 3.4.2.3 - Bottom-Level Use Case Diagrams (`InDispensabile`)

## Contesto per gli Agenti di Sviluppo e Testing
- **Documento sorgente:** Requirement Analysis Document (`C06_RAD v1.0.0`) — Sezione `3.4.2.3 Diagrammi BottomLevel` (`UCD_GIA_01`, `UCD_GIA_02`, `UCD_GDP_03`, `UCD_GLS_04`, `UCD_GLS_05`, `UCD_GLS_06`).
- **Scopo del file:** Modellare le relazioni operative `<<include>>` (esecuzione obbligatoria) ed `<<extend>>` (esecuzione condizionale o opzionale) dei 6 casi d'uso principali del sistema, guidando l'orchestrazione tra Controller, Design Pattern (Facade/Observer) e interfacce utente.
- **File correlato:** Per i flussi passo-passo, i casi d'errore e i requisiti non funzionali di ciascun diagramma, consultare `UseCase.md`.

---

## Riepilogo Relazioni `<<include>>` ed `<<extend>>`

| Diagramma | Caso d'Uso Base | Relazioni `<<include>>` (Obbligatorie) | Relazioni `<<extend>>` (Condizionali / Opzionali) |
| :--- | :--- | :--- | :--- |
| `UCD_GIA_01` | Generazione Piano Alimentare (`UC_GIA_01` / `RF_GIA_03`) | `Monitoraggio Dispensa` (`UC_GDP_03` / `RF_GDP_01`) | `Selezione Stile Alimentare` (`RF_GIA_01`), `Impostazione Esclusioni` (`RF_GIA_02`) |
| `UCD_GIA_02` | Registrazione Consumo Pasto (`UC_GIA_02` / `RF_GIA_04`) | `Aggiornamento Dispensa` (`RF_GDP_02`) | `Auto-Aggiunta a Lista Spesa` (`RF_GDP_09`) |
| `UCD_GDP_03` | Monitoraggio Dispensa (`UC_GDP_03` / `RF_GDP_01`) | — | `Aggiunta Manuale` (`RF_GDP_04`), `Rettifica Manuale` (`RF_GDP_03`) |
| `UCD_GLS_04` | Consultazione Lista Spesa (`UC_GLS_04` / `RF_GLS_01`) | — | `Aggiunta Prodotto` (`UC_GLS_05` / `RF_GLS_03`), `Rimozione Prodotto` (`RF_GLS_04`) |
| `UCD_GLS_05` | Aggiunta Prodotto alla Lista Spesa (`UC_GLS_05` / `RF_GLS_03`) | — | Estende direttamente `Consultazione Lista Spesa` (`UC_GLS_04`) |
| `UCD_GLS_06` | Checkout Lista Spesa (`UC_GLS_06` / `RF_GLS_05`) | `Registrazione in Dispensa` (`RF_GDP_04`), `Tracciamento Economico Spesa` (`RF_GEC_01`) | — |

---

## 1. `UCD_GIA_01` — Generazione Piano Alimentare (`UC_GIA_01`)
- **Mapping ODD:** Implementato tramite il pattern **Facade** (`MealPlanControl` → `AIPlanningFacade` → `PantryControl` + `AuthProfileControl` + `AIEngine` + `InDispensabileDAO`).

```plantuml
@startuml
title UCD_GIA_01 - Generazione Piano Alimentare (Bottom-Level)
left to right direction
skinparam shadowing false
skinparam defaultFontName Arial

actor "UserAutenticato" as AuthUser

rectangle "Gestione Intelligenza\nArtificiale e Pianificazione" {
    usecase "Generazione Piano\nAlimentare" as UC_GIA_01
    usecase "Monitoraggio\nDispensa" as UC_GDP_03
    usecase "Selezione Stile\nAlimentare" as RF_GIA_01
    usecase "Impostazione\nEsclusioni" as RF_GIA_02
}

AuthUser -- UC_GIA_01
UC_GIA_01 ..> UC_GDP_03 : <<include>>
RF_GIA_01 ..> UC_GIA_01 : <<extend>>
RF_GIA_02 ..> UC_GIA_01 : <<extend>>
@enduml
```

---

## 2. `UCD_GIA_02` — Registrazione Consumo Pasto (`UC_GIA_02`)
- **Mapping ODD:** Implementato tramite il pattern **Observer (Push Model)**: `MealPlanControl` (`ConcreteSubject`) notifica in ordine `PantryControl` (`<<include>>` Aggiornamento Dispensa, `RF_GDP_02`) e `ShoppingListControl` (`<<extend>>` Auto-Aggiunta a Lista Spesa se quantità = 0, `RF_GDP_09`).

```plantuml
@startuml
title UCD_GIA_02 - Registrazione Consumo Pasto (Bottom-Level)
left to right direction
skinparam shadowing false
skinparam defaultFontName Arial

actor "UserAutenticato" as AuthUser

rectangle "Gestione Intelligenza\nArtificiale e Pianificazione" {
    usecase "Registrazione\nConsumo Pasto" as UC_GIA_02
    usecase "Aggiornamento\nDispensa" as RF_GDP_02
    usecase "Auto-Aggiunta a\nLista Spesa" as RF_GDP_09
}

AuthUser -- UC_GIA_02
UC_GIA_02 ..> RF_GDP_02 : <<include>>
RF_GDP_09 ..> UC_GIA_02 : <<extend>>
@enduml
```

---

## 3. `UCD_GDP_03` — Monitoraggio Dispensa (`UC_GDP_03`)
- **Mapping ODD:** Gestito da `PantryControl.getAvailableStock()`, esteso da `addPantryItem()` (`Aggiunta Manuale`, `RF_GDP_04`) e `updateItemQuantity()` / rettifica scadenza (`Rettifica Manuale`, `RF_GDP_03`).

```plantuml
@startuml
title UCD_GDP_03 - Monitoraggio Dispensa (Bottom-Level)
left to right direction
skinparam shadowing false
skinparam defaultFontName Arial

actor "UserAutenticato" as AuthUser

rectangle "Gestione\nDispensa" {
    usecase "Monitoraggio\nDispensa" as UC_GDP_03
    usecase "Aggiunta Manuale" as RF_GDP_04
    usecase "Rettifica Manuale" as RF_GDP_03
}

AuthUser -- UC_GDP_03
RF_GDP_04 ..> UC_GDP_03 : <<extend>>
RF_GDP_03 ..> UC_GDP_03 : <<extend>>
@enduml
```

---

## 4. `UCD_GLS_04` — Consultazione Lista Spesa (`UC_GLS_04`)
- **Mapping ODD:** Gestito da `ShoppingListControl.getActiveShoppingList()`, con azioni opzionali verso `addItem()` (`UC_GLS_05` / `RF_GLS_03`) e `removeItem()` (`RF_GLS_04`).

```plantuml
@startuml
title UCD_GLS_04 - Consultazione Lista Spesa (Bottom-Level)
left to right direction
skinparam shadowing false
skinparam defaultFontName Arial

actor "UserAutenticato" as AuthUser

rectangle "Gestione Lista\ndella Spesa" {
    usecase "Consultazione Lista\nSpesa" as UC_GLS_04
    usecase "Aggiunta Prodotto" as UC_GLS_05
    usecase "Rimozione\nProdotto" as RF_GLS_04
}

AuthUser -- UC_GLS_04
UC_GLS_05 ..> UC_GLS_04 : <<extend>>
RF_GLS_04 ..> UC_GLS_04 : <<extend>>
@enduml
```

---

## 5. `UCD_GLS_05` — Aggiunta Prodotto alla Lista Spesa (`UC_GLS_05`)
- **Mapping ODD:** Gestito da `ShoppingListControl.addItem()`, che estende la vista `Consultazione Lista Spesa` (`UC_GLS_04`).

```plantuml
@startuml
title UCD_GLS_05 - Aggiunta Prodotto alla Lista Spesa (Bottom-Level)
left to right direction
skinparam shadowing false
skinparam defaultFontName Arial

actor "UserAutenticato" as AuthUser

rectangle "Gestione Lista\ndella Spesa" {
    usecase "Aggiunta\nProdotto alla Lista\nSpesa" as UC_GLS_05
    usecase "Consultazione Lista\nSpesa" as UC_GLS_04
}

AuthUser -- UC_GLS_05
UC_GLS_05 ..> UC_GLS_04 : <<extend>>
@enduml
```

---

## 6. `UCD_GLS_06` — Checkout Lista Spesa (`UC_GLS_06`)
- **Mapping ODD:** Implementato in modo transazionale ACID (`ODG_01`) da `ShoppingListControl.checkoutShoppingList()`, coordinando `PantryControl` (`Registrazione in Dispensa`, `RF_GDP_04`) ed `EconomicControl` (`Tracciamento Economico Spesa`, `RF_GEC_01`).

```plantuml
@startuml
title UCD_GLS_06 - Checkout Lista Spesa (Bottom-Level)
left to right direction
skinparam shadowing false
skinparam defaultFontName Arial

actor "UserAutenticato" as AuthUser

rectangle "Gestione Lista\ndella Spesa" {
    usecase "Checkout Lista\nSpesa" as UC_GLS_06
    usecase "Registrazione in\nDispensa" as RF_GDP_04
    usecase "Tracciamento\nEconomico Spesa" as RF_GEC_01
}

AuthUser -- UC_GLS_06
UC_GLS_06 ..> RF_GDP_04 : <<include>>
UC_GLS_06 ..> RF_GEC_01 : <<include>>
@enduml
```

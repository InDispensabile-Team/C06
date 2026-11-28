# RAD 3.4.2.3 - Bottom-Level Use Case Diagrams (`InDispensabile`)

## Contesto per gli Agenti di Sviluppo e Testing
- **Documento sorgente:** Requirement Analysis Document (RAD) — Sezione `3.4.2.3 Diagrammi Bottom Level`.
- **Scopo del file:** Modellare le relazioni operative `<<include>>` (esecuzione obbligatoria) ed `<<extend>>` (esecuzione condizionale o opzionale) dei 6 casi d'uso principali del sistema, guidando l'orchestrazione tra Controller, Design Pattern (Facade/Observer) e interfacce utente.
- **File correlato:** Per i flussi passo-passo, i casi d'errore e i requisiti non funzionali di ciascun diagramma, consultare `rad_3_4_2_3_use_cases_specifiche.md`.

---

## Riepilogo Relazioni `<<include>>` ed `<<extend>>`

| Diagramma | Caso d'Uso Base | Relazioni `<<include>>` (Obbligatorie) | Relazioni `<<extend>>` (Condizionali / Opzionali) |
| :--- | :--- | :--- | :--- |
| `UCD_GIA_03` | Generazione Piano Alimentare | `Monitoraggio Dispensa` | `Selezione Stile Alimentare`, `Impostazione Esclusioni` |
| `UCD_GIA_04` | Registrazione Consumo Pasto | `Aggiornamento Dispensa` (`UC_GDP_02`) | `Auto-Aggiunta a Lista Spesa` (`UC_GDP_09`) |
| `UCD_GLS_05` | Checkout Lista Spesa | `Registrazione in Dispensa` (`UC_GDP_04`), `Tracciamento Economico Spesa` (`UC_GEC_01`) | — |
| `UCD_GLS_01` | Consultazione Lista Spesa | — | `Aggiunta Prodotto` (`UC_GLS_03`), `Rimozione Prodotto` (`UC_GLS_04`) |
| `UCD_GDP_01` | Monitoraggio Dispensa | — | `Aggiunta Manuale` (`UC_GDP_04`), `Rettifica Manuale` (`UC_GDP_03`) |
| `UCD_GLS_03` | Aggiunta Prodotto alla Lista Spesa | — | Estende direttamente `Consultazione Lista Spesa` (`UC_GLS_01`) |

---

## 1. `UCD_GIA_03` — Generazione Piano Alimentare
- **Mapping ODD:** Implementato tramite il pattern **Facade** (`MealPlanControl` → `AIPlanningFacade` → `PantryControl` + `AuthProfileControl` + `AIEngine` + `InDispensabileDAO`).

```plantuml
@startuml
title UCD_GIA_03 - Generazione Piano Alimentare (Bottom-Level)
left to right direction
skinparam shadowing false
skinparam defaultFontName Arial

actor "UserAutenticato" as AuthUser

rectangle "Gestione Intelligenza\nArtificiale e Pianificazione" {
    usecase "Generazione Piano\nAlimentare" as UC_GIA_03
    usecase "Monitoraggio\nDispensa" as UC_GDP_01
    usecase "Selezione Stile\nAlimentare" as UC_GIA_01
    usecase "Impostazione\nEsclusioni" as UC_GIA_02
}

AuthUser -- UC_GIA_03
UC_GIA_03 ..> UC_GDP_01 : <<include>>
UC_GIA_01 ..> UC_GIA_03 : <<extend>>
UC_GIA_02 ..> UC_GIA_03 : <<extend>>
@enduml
```

---

## 2. `UCD_GIA_04` — Registrazione Consumo Pasto
- **Mapping ODD:** Implementato tramite il pattern **Observer (Push Model)**: `MealPlanControl` (`ConcreteSubject`) notifica in ordine `PantryControl` (`<<include>>` Aggiornamento Dispensa) e `ShoppingListControl` (`<<extend>>` Auto-Aggiunta a Lista Spesa se quantità $= 0$).

```plantuml
@startuml
title UCD_GIA_04 - Registrazione Consumo Pasto (Bottom-Level)
left to right direction
skinparam shadowing false
skinparam defaultFontName Arial

actor "UserAutenticato" as AuthUser

rectangle "Gestione Intelligenza\nArtificiale e Pianificazione" {
    usecase "Registrazione\nConsumo Pasto" as UC_GIA_04
    usecase "Aggiornamento\nDispensa" as UC_GDP_02
    usecase "Auto-Aggiunta a\nLista Spesa" as UC_GDP_09
}

AuthUser -- UC_GIA_04
UC_GIA_04 ..> UC_GDP_02 : <<include>>
UC_GDP_09 ..> UC_GIA_04 : <<extend>>
@enduml
```

---

## 3. `UCD_GLS_05` — Checkout Lista Spesa
- **Mapping ODD:** Implementato in modo transazionale ACID (`ODG_01`) da `ShoppingListControl.checkoutShoppingList()`, coordinando `PantryControl` (`Registrazione in Dispensa`) ed `EconomicControl` (`Tracciamento Economico Spesa`).

```plantuml
@startuml
title UCD_GLS_05 - Checkout Lista Spesa (Bottom-Level)
left to right direction
skinparam shadowing false
skinparam defaultFontName Arial

actor "UserAutenticato" as AuthUser

rectangle "Gestione Lista\ndella Spesa" {
    usecase "Checkout Lista\nSpesa" as UC_GLS_05
    usecase "Registrazione in\nDispensa" as UC_GDP_04
    usecase "Tracciamento\nEconomico Spesa" as UC_GEC_01
}

AuthUser -- UC_GLS_05
UC_GLS_05 ..> UC_GDP_04 : <<include>>
UC_GLS_05 ..> UC_GEC_01 : <<include>>
@enduml
```

---

## 4. `UCD_GLS_01` — Consultazione Lista Spesa
- **Mapping ODD:** Gestito da `ShoppingListControl.getActiveShoppingList()`, con azioni opzionali verso `addItem()` e `removeItem()`.

```plantuml
@startuml
title UCD_GLS_01 - Consultazione Lista Spesa (Bottom-Level)
left to right direction
skinparam shadowing false
skinparam defaultFontName Arial

actor "UserAutenticato" as AuthUser

rectangle "Gestione Lista\ndella Spesa" {
    usecase "Consultazione Lista\nSpesa" as UC_GLS_01
    usecase "Aggiunta Prodotto" as UC_GLS_03
    usecase "Rimozione\nProdotto" as UC_GLS_04
}

AuthUser -- UC_GLS_01
UC_GLS_03 ..> UC_GLS_01 : <<extend>>
UC_GLS_04 ..> UC_GLS_01 : <<extend>>
@enduml
```

---

## 5. `UCD_GDP_01` — Monitoraggio Dispensa
- **Mapping ODD:** Gestito da `PantryControl.getAvailableStock()`, esteso da `addPantryItem()` (`Aggiunta Manuale`) e `updateItemQuantity()` / rettifica scadenza (`Rettifica Manuale`).

```plantuml
@startuml
title UCD_GDP_01 - Monitoraggio Dispensa (Bottom-Level)
left to right direction
skinparam shadowing false
skinparam defaultFontName Arial

actor "UserAutenticato" as AuthUser

rectangle "Gestione\nDispensa" {
    usecase "Monitoraggio\nDispensa" as UC_GDP_01
    usecase "Aggiunta Manuale" as UC_GDP_04
    usecase "Rettifica Manuale" as UC_GDP_03
}

AuthUser -- UC_GDP_01
UC_GDP_04 ..> UC_GDP_01 : <<extend>>
UC_GDP_03 ..> UC_GDP_01 : <<extend>>
@enduml
```

---

## 6. `UCD_GLS_03` — Aggiunta Prodotto alla Lista Spesa
- **Mapping ODD:** Gestito da `ShoppingListControl.addItem()`, che estende la vista `Consultazione Lista Spesa` (`UC_GLS_01`).

```plantuml
@startuml
title UCD_GLS_03 - Aggiunta Prodotto alla Lista Spesa (Bottom-Level)
left to right direction
skinparam shadowing false
skinparam defaultFontName Arial

actor "UserAutenticato" as AuthUser

rectangle "Gestione Lista\ndella Spesa" {
    usecase "Aggiunta\nProdotto alla Lista\nSpesa" as UC_GLS_03
    usecase "Consultazione Lista\nSpesa" as UC_GLS_01
}

AuthUser -- UC_GLS_03
UC_GLS_03 ..> UC_GLS_01 : <<extend>>
@enduml
```
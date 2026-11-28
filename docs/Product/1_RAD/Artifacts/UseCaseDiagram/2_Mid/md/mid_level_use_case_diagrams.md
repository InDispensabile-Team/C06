# RAD 3.4.2.2 - Mid-Level Use Case Diagrams

## Contesto per gli Agenti di Sviluppo e Testing
- **Documento sorgente:** Requirement Analysis Document (RAD) — Modello dei Casi d'Uso Mid-Level (`UCD_GPR_01`, `UCD_GIA_01`, `UCD_GDP_01`, `UCD_GLS_01`, `UCD_GEC_01`).
- **Scopo del file:** Dettagliare l'intera superficie funzionale dei 5 sottosistemi applicativi di **InDispensabile**, collegando i 29 casi d'uso agli scenari (`rad_3_4_1_scenari.md`), ai diagrammi Bottom-Level (`rad_3_4_2_3_bottom_level_ucd.md`) e ai componenti dell'ODD (`indispensabile.logic`).
- **File correlato:** Per la gerarchia degli attori e le politiche RBAC consultare `rad_3_4_2_1_top_level_ucd.md`.

---

## Note Critiche di Allineamento per gli Agenti (RAD ↔ DB ↔ ODD)
1. **Conferma Spese Manuali (`UCD_GEC_01` → `database.sql`):** Il diagramma `UCD_GEC_01` include esplicitamente il caso d'uso **`Aggiunta Spesa Manuale`**. Di conseguenza, nella tabella `ExpenseRecord` di `database.sql`, la colonna `shopping_list_id` **deve essere `NULL`** (con vincolo `UNIQUE` e `ON DELETE SET NULL`), e `EconomicControl.recordExpense()` deve accettare `Integer listId` opzionale (`null` per spese manuali).
2. **Funzionalità Profilo Aggiuntive (`UCD_GPR_01` → `AuthProfileControl`):** Oltre a `registerUser`, `login`, `logout` e `setExclusions`, `UCD_GPR_01` richiede `Recupero Password`, `Visualizzazione Profilo`, `Modifica Profilo` e `Creazione Lista Allergeni`. Prevedere i relativi endpoint Servlet/metodi di supporto su `AuthProfileControl` e `InDispensabileDAO`.
3. **Flusso Consumo Pasto e Rettifica (`UCD_GIA_04` + `UCD_GDP_01`):** I casi d'uso `Avviso Riepilogo` e `Rettifica Ingredienti` di `UCD_GDP_01` si attivano sul front-end/controller prima della conferma definitiva del consumo (`MealPlanControl.recordMealConsumption(meal)`), permettendo all'utente di rettificare le dosi effettive prima che il pattern **Observer** notifichi `PantryControl` (`Aggiornamento Automatico Dispensa`, `Rimozione per Esaurimento`) e `ShoppingListControl` (`Auto-aggiunta a Lista Spesa`).
4. **Correzione refuso RAD:** Nel diagramma originale `UCD_GDP_01` il caso d'uso `Auto-aggiunta a Lista Spsesa` contiene un refuso tipografico, normalizzato di seguito in **`Auto-aggiunta a Lista Spesa`**.

---

## 1. `UCD_GPR_01` — Gestione Profilazione (`AuthProfileSubsystem`)
- **Controller ODD di riferimento:** `AuthProfileControl` (`indispensabile.logic`)
- **Scenari collegati:** `SC_GPR_01`
- **Design Goals critici:** `DG_02`/`ODG_02` (Brute-force lockout 15 min dopo 3 tentativi, hashing password `jBCrypt`, GDPR), `DG_06`/`ODG_06` (validazione robustezza password).

```plantuml
@startuml
title UCD_GPR_01 - Gestione Profilazione
left to right direction
skinparam shadowing false
skinparam defaultFontName Arial

actor "UserNonAutenticato" as Guest
actor "UserAutenticato" as AuthUser

rectangle "Gestione Profilazione" {
    usecase "Registrazione\nUser" as UC_GPR_01
    usecase "Autenticazione\n(Login)" as UC_GPR_02
    usecase "Recupero\nPassword" as UC_GPR_03
    usecase "Visualizzazione\nProfilo" as UC_GPR_04
    usecase "Modifica Profilo" as UC_GPR_05
    usecase "Creazione Lista\nAllergeni" as UC_GPR_06
    usecase "Disconnessione\n(Logout)" as UC_GPR_07
}

Guest -- UC_GPR_01
Guest -- UC_GPR_02
Guest -- UC_GPR_03

UC_GPR_04 -- AuthUser
UC_GPR_05 -- AuthUser
UC_GPR_06 -- AuthUser
UC_GPR_07 -- AuthUser
@enduml
```

---

## 2. `UCD_GIA_01` — Gestione Intelligenza Artificiale e Pianificazione (`AIPlanningSubsystem`)
- **Controller/Pattern ODD di riferimento:** `MealPlanControl`, `AIPlanningFacade` (Facade), `AIEngine`, `Subject` (Observer)
- **Scenari collegati:** `SC_GIA_01`, `SC_GIA_02`, `SC_GIA_03`, `SC_GIA_04`
- **Design Goals critici:** `DG_03`/`ODG_03` (generazione piano asincrona $< 30$ s), `DG_05`/`ODG_05` (caricamento dinamico stili alimentari, Facade e Observer).

```plantuml
@startuml
title UCD_GIA_01 - Gestione Intelligenza Artificiale e Pianificazione
left to right direction
skinparam shadowing false
skinparam defaultFontName Arial

actor "UserAutenticato" as AuthUser

rectangle "Gestione Intelligenza\nArtificiale e Pianificazione" {
    usecase "Selezione Stile\nAlimentare" as UC_GIA_01
    usecase "Impostazione\nEsclusioni\nTemporanee" as UC_GIA_02
    usecase "Generazione\nPiano Alimentare" as UC_GIA_03
    usecase "Registrazione\nConsumo Pasto" as UC_GIA_04
}

AuthUser -- UC_GIA_01
AuthUser -- UC_GIA_02
AuthUser -- UC_GIA_03
AuthUser -- UC_GIA_04
@enduml
```

---

## 3. `UCD_GDP_01` — Gestione Dispensa (`PantrySubsystem`)
- **Controller/Pattern ODD di riferimento:** `PantryControl` (ConcreteObserver 1 registrato per primo)
- **Scenari collegati:** `SC_GDP_04`, `SC_GDP_05`, `SC_GIA_04` (trigger automatico)
- **Design Goals critici:** `DG_01`/`ODG_01` (transazioni ACID e rollback su aggiornamento scorte), notifica scadenza $\le 24$ ore (`PantryItem.isExpiringWithin24Hours()`).

```plantuml
@startuml
title UCD_GDP_01 - Gestione Dispensa
left to right direction
skinparam shadowing false
skinparam defaultFontName Arial

actor "UserAutenticato" as AuthUser

rectangle "Gestione Dispensa" {
    usecase "Monitoraggio\nDispensa" as UC_GDP_01
    usecase "Aggiornamento\nAutomatico\nDispensa" as UC_GDP_02
    usecase "Modifica\nManuale Dispensa" as UC_GDP_03
    usecase "Aggiunta\nManuale Dispensa" as UC_GDP_04
    usecase "Notifica\nScadenza" as UC_GDP_05
    usecase "Avviso\nRiepilogo" as UC_GDP_06
    usecase "Rettifica\nIngredienti" as UC_GDP_07
    usecase "Rimozione per\nEsaurimento" as UC_GDP_08
    usecase "Auto-aggiunta a Lista\nSpesa" as UC_GDP_09
}

AuthUser -- UC_GDP_01
AuthUser -- UC_GDP_02
AuthUser -- UC_GDP_03
AuthUser -- UC_GDP_04
AuthUser -- UC_GDP_05
AuthUser -- UC_GDP_06
AuthUser -- UC_GDP_07
AuthUser -- UC_GDP_08
AuthUser -- UC_GDP_09
@enduml
```

---

## 4. `UCD_GLS_01` — Gestione Lista della Spesa (`ShoppingListSubsystem`)
- **Controller/Pattern ODD di riferimento:** `ShoppingListControl` (ConcreteObserver 2 registrato per secondo)
- **Scenari collegati:** `SC_GLS_02`, `SC_GLS_03`, `SC_GLS_04`
- **Design Goals critici:** `DG_01`/`ODG_01` (checkout atomico: svuotamento/completamento lista + inserimento `PantryItem` + registrazione `ExpenseRecord`).

```plantuml
@startuml
title UCD_GLS_01 - Gestione Lista della Spesa
left to right direction
skinparam shadowing false
skinparam defaultFontName Arial

actor "UserAutenticato" as AuthUser

rectangle "Gestione Lista della Spesa" {
    usecase "Consultazione\nLista della Spesa" as UC_GLS_01
    usecase "Aggiornamento\nLista Spesa" as UC_GLS_02
    usecase "Aggiunta\nProdotto alla Lista\nSpesa" as UC_GLS_03
    usecase "Rimozione\nProdotto Lista\nSpesa" as UC_GLS_04
    usecase "Checkout Lista\nSpesa" as UC_GLS_05
}

AuthUser -- UC_GLS_01
AuthUser -- UC_GLS_02
AuthUser -- UC_GLS_03
AuthUser -- UC_GLS_04
AuthUser -- UC_GLS_05
@enduml
```

---

## 5. `UCD_GEC_01` — Gestione Economica (`EconomicSubsystem`)
- **Controller/UI ODD di riferimento:** `EconomicControl`, `Balance`, `ExpenseRecord`, COTS `Chart.js`
- **Scenari collegati:** `SC_GEC_01`, `SC_GEC_03`
- **Note funzionali:** Supporta sia spese provenienti dal checkout della lista (`Tracciamento Economico Spesa`) sia spese inserite autonomamente (`Aggiunta Spesa Manuale`), oltre alle aggregazioni grafiche mensili e annuali.

```plantuml
@startuml
title UCD_GEC_01 - Gestione Economica
left to right direction
skinparam shadowing false
skinparam defaultFontName Arial

actor "UserAutenticato" as AuthUser

rectangle "Gestione Economica" {
    usecase "Tracciamento\nEconomico Spesa" as UC_GEC_01
    usecase "Aggiunta Spesa\nManuale" as UC_GEC_02
    usecase "Calcolo Media\nMensile" as UC_GEC_03
    usecase "Calcolo Media\nAnnuale" as UC_GEC_04
}

AuthUser -- UC_GEC_01
AuthUser -- UC_GEC_02
AuthUser -- UC_GEC_03
AuthUser -- UC_GEC_04
@enduml
```

---

## Riepilogo Copertura Funzionale per Agenti (29 Casi d'Uso Totali)

| Diagramma | Sottosistema | N° Casi d'Uso | Attori Abilitati |
| :--- | :--- | :---: | :--- |
| `UCD_GPR_01` | Gestione Profilazione | 7 | `UserNonAutenticato` (3), `UserAutenticato` (4) |
| `UCD_GIA_01` | Gestione IA e Pianificazione | 4 | `UserAutenticato` |
| `UCD_GDP_01` | Gestione Dispensa | 9 | `UserAutenticato` |
| `UCD_GLS_01` | Gestione Lista della Spesa | 5 | `UserAutenticato` |
| `UCD_GEC_01` | Gestione Economica | 4 | `UserAutenticato` |
# RAD 3.4.2.2 - Mid-Level Use Case Diagrams

## Contesto per gli Agenti di Sviluppo e Testing
- **Documento sorgente:** Requirement Analysis Document (`C06_RAD v1.0.0`) — Sezione `3.4.2.2 Diagrammi Mid Level` (`UCD_MID_GPR_01`, `UCD_MID_GIA_01`, `UCD_MID_GDP_01`, `UCD_MID_GLS_01`, `UCD_MID_GEC_01`).
- **Scopo del file:** Dettagliare l'intera superficie funzionale dei 5 sottosistemi applicativi di **InDispensabile**, collegando i 29 casi d'uso/requisiti (`RF_*`) agli scenari (`SC_GPR_01`–`SC_GEC_12`), ai 6 diagrammi Bottom-Level (`UC_GIA_01`–`UC_GLS_06`) e ai componenti dell'ODD (`indispensabile.logic`).
- **File correlato:** Per la gerarchia degli attori e le politiche RBAC consultare `top_level_use_case_diagram.md` (`UCD_Top_01`).

---

## Note Critiche di Allineamento per gli Agenti (RAD ↔ DB ↔ ODD)
1. **Conferma Spese Manuali (`UCD_MID_GEC_01` → `database.sql`):** Il diagramma `UCD_MID_GEC_01` include esplicitamente **`Aggiunta Spesa Manuale`** (`RF_GEC_02`). Di conseguenza, nella tabella `expense_record` di `schema.sql`/`database.sql`, la colonna `shopping_list_id` **deve essere `NULL`** (con vincolo `UNIQUE` e `ON DELETE SET NULL`), e `EconomicControl.recordExpense()` deve accettare `Integer listId` opzionale (`null` per spese manuali).
2. **Funzionalità Profilo Aggiuntive (`UCD_MID_GPR_01` → `AuthProfileControl`):** Oltre a `registerUser`, `login`, `logout` e `setExclusions`, `UCD_MID_GPR_01` richiede `Recupero Password` (`RF_GPR_06`, tramite `reset_token`/`reset_token_expiry` su `user`), `Visualizzazione Profilo`, `Modifica Profilo` e `Creazione Lista Allergeni`.
3. **Flusso Consumo Pasto e Rettifica (`UC_GIA_02` + `UCD_MID_GDP_01`):** I casi d'uso `Avviso Riepilogo` (`RF_GDP_06`) e `Rettifica Ingredienti` (`RF_GDP_07`) si attivano sul front-end/controller prima della conferma definitiva del consumo (`MealPlanControl.recordMealConsumption(meal)`), permettendo all'utente di rettificare le dosi effettive prima che il pattern **Observer** notifichi `PantryControl` (`RF_GDP_02`, `RF_GDP_08`) e `ShoppingListControl` (`RF_GDP_09`).
4. **Correzione refuso RAD:** Nel diagramma originale `UCD_MID_GDP_01` il caso d'uso `Auto-aggiunta a Lista Spsesa` contiene un refuso tipografico, normalizzato di seguito in **`Auto-aggiunta a Lista Spesa`**.

---

## 1. `UCD_MID_GPR_01` — Gestione Profilazione (`AuthProfileSubsystem`)
- **Controller ODD di riferimento:** `AuthProfileControl` (`indispensabile.logic`)
- **Scenari collegati:** `SC_GPR_01`
- **Design Goals critici:** `DG_02`/`ODG_02` (Brute-force lockout 15 min al raggiungimento di 3 tentativi errati consecutivi, hashing password `jBCrypt`, GDPR), `DG_06`/`ODG_06` (validazione robustezza password).

```plantuml
@startuml
title UCD_MID_GPR_01 - Gestione Profilazione
left to right direction
skinparam shadowing false
skinparam defaultFontName Arial

actor "UserNonAutenticato" as Guest
actor "UserAutenticato" as AuthUser

rectangle "Gestione Profilazione" {
    usecase "Registrazione
User" as RF_GPR_01
    usecase "Autenticazione
(Login)" as RF_GPR_02
    usecase "Recupero
Password" as RF_GPR_06
    usecase "Visualizzazione
Profilo" as RF_GPR_04
    usecase "Modifica Profilo" as RF_GPR_05
    usecase "Creazione Lista
Allergeni" as RF_GPR_07
    usecase "Disconnessione
(Logout)" as RF_GPR_03
}

Guest -- RF_GPR_01
Guest -- RF_GPR_02
Guest -- RF_GPR_06

RF_GPR_04 -- AuthUser
RF_GPR_05 -- AuthUser
RF_GPR_07 -- AuthUser
RF_GPR_03 -- AuthUser
@enduml
```

---

## 2. `UCD_MID_GIA_01` — Gestione Intelligenza Artificiale e Pianificazione (`AIPlanningSubsystem`)
- **Controller/Pattern ODD di riferimento:** `MealPlanControl`, `AIPlanningFacade` (Facade), `AIEngine`, `Subject` (Observer)
- **Scenari collegati:** `SC_GIA_04`, `SC_GIA_05`, `SC_GIA_06`, `SC_GIA_07`
- **Use Case Bottom-Level:** `UC_GIA_01` (Generazione Piano Alimentare), `UC_GIA_02` (Registrazione Consumo Pasto)
- **Design Goals critici:** `DG_03`/`ODG_03` (generazione piano asincrona < 30 s), `DG_05`/`ODG_05` (caricamento dinamico stili alimentari da `diets.json`, Facade e Observer).

```plantuml
@startuml
title UCD_MID_GIA_01 - Gestione Intelligenza Artificiale e Pianificazione
left to right direction
skinparam shadowing false
skinparam defaultFontName Arial

actor "UserAutenticato" as AuthUser

rectangle "Gestione Intelligenza
Artificiale e Pianificazione" {
    usecase "Selezione Stile
Alimentare" as RF_GIA_01
    usecase "Impostazione
Esclusioni
Temporanee" as RF_GIA_02
    usecase "Generazione
Piano Alimentare
(UC_GIA_01)" as RF_GIA_03
    usecase "Registrazione
Consumo Pasto
(UC_GIA_02)" as RF_GIA_04
}

AuthUser -- RF_GIA_01
AuthUser -- RF_GIA_02
AuthUser -- RF_GIA_03
AuthUser -- RF_GIA_04
@enduml
```

---

## 3. `UCD_MID_GDP_01` — Gestione Dispensa (`PantrySubsystem`)
- **Controller/Pattern ODD di riferimento:** `PantryControl` (ConcreteObserver 1 registrato per primo)
- **Scenari collegati:** `SC_GDP_02`, `SC_GDP_03`, `SC_GIA_07` (trigger automatico)
- **Use Case Bottom-Level:** `UC_GDP_03` (Monitoraggio Dispensa)
- **Design Goals critici:** `DG_01`/`ODG_01` (transazioni ACID e rollback su aggiornamento scorte), notifica scadenza <= 24 ore (`PantryItem.isExpiringWithin24Hours()`).

```plantuml
@startuml
title UCD_MID_GDP_01 - Gestione Dispensa
left to right direction
skinparam shadowing false
skinparam defaultFontName Arial

actor "UserAutenticato" as AuthUser

rectangle "Gestione Dispensa" {
    usecase "Monitoraggio
Dispensa
(UC_GDP_03)" as RF_GDP_01
    usecase "Aggiornamento
Automatico
Dispensa" as RF_GDP_02
    usecase "Modifica
Manuale Dispensa" as RF_GDP_03
    usecase "Aggiunta
Manuale Dispensa" as RF_GDP_04
    usecase "Notifica
Scadenza" as RF_GDP_05
    usecase "Avviso
Riepilogo" as RF_GDP_06
    usecase "Rettifica
Ingredienti" as RF_GDP_07
    usecase "Rimozione per
Esaurimento" as RF_GDP_08
    usecase "Auto-aggiunta a Lista
Spesa" as RF_GDP_09
}

AuthUser -- RF_GDP_01
AuthUser -- RF_GDP_02
AuthUser -- RF_GDP_03
AuthUser -- RF_GDP_04
AuthUser -- RF_GDP_05
AuthUser -- RF_GDP_06
AuthUser -- RF_GDP_07
AuthUser -- RF_GDP_08
AuthUser -- RF_GDP_09
@enduml
```

---

## 4. `UCD_MID_GLS_01` — Gestione Lista della Spesa (`ShoppingListSubsystem`)
- **Controller/Pattern ODD di riferimento:** `ShoppingListControl` (ConcreteObserver 2 registrato per secondo)
- **Scenari collegati:** `SC_GLS_08`, `SC_GLS_09`, `SC_GLS_10`
- **Use Case Bottom-Level:** `UC_GLS_04` (Consultazione Lista Spesa), `UC_GLS_05` (Aggiunta Prodotto alla Lista Spesa), `UC_GLS_06` (CheckOut Lista Spesa)
- **Design Goals critici:** `DG_01`/`ODG_01` (checkout atomico: svuotamento/completamento lista + inserimento `PantryItem` + registrazione `ExpenseRecord`).

```plantuml
@startuml
title UCD_MID_GLS_01 - Gestione Lista della Spesa
left to right direction
skinparam shadowing false
skinparam defaultFontName Arial

actor "UserAutenticato" as AuthUser

rectangle "Gestione Lista della Spesa" {
    usecase "Consultazione
Lista della Spesa
(UC_GLS_04)" as RF_GLS_01
    usecase "Aggiornamento
Lista Spesa" as RF_GLS_02
    usecase "Aggiunta
Prodotto alla Lista
Spesa (UC_GLS_05)" as RF_GLS_03
    usecase "Rimozione
Prodotto Lista
Spesa" as RF_GLS_04
    usecase "Checkout Lista
Spesa (UC_GLS_06)" as RF_GLS_05
}

AuthUser -- RF_GLS_01
AuthUser -- RF_GLS_02
AuthUser -- RF_GLS_03
AuthUser -- RF_GLS_04
AuthUser -- RF_GLS_05
@enduml
```

---

## 5. `UCD_MID_GEC_01` — Gestione Economica (`EconomicSubsystem`)
- **Controller/UI ODD di riferimento:** `EconomicControl`, `Balance`, `ExpenseRecord`, COTS `Chart.js`
- **Scenari collegati:** `SC_GEC_11`, `SC_GEC_12`
- **Note funzionali:** Supporta sia spese provenienti dal checkout della lista (`Tracciamento Economico Spesa`, `RF_GEC_01`) sia spese inserite autonomamente (`Aggiunta Spesa Manuale`, `RF_GEC_02`), oltre alle aggregazioni grafiche mensili e annuali (`RF_GEC_03`, `RF_GEC_04`).

```plantuml
@startuml
title UCD_MID_GEC_01 - Gestione Economica
left to right direction
skinparam shadowing false
skinparam defaultFontName Arial

actor "UserAutenticato" as AuthUser

rectangle "Gestione Economica" {
    usecase "Tracciamento
Economico Spesa" as RF_GEC_01
    usecase "Aggiunta Spesa
Manuale" as RF_GEC_02
    usecase "Calcolo Media
Mensile" as RF_GEC_03
    usecase "Calcolo Media
Annuale" as RF_GEC_04
}

AuthUser -- RF_GEC_01
AuthUser -- RF_GEC_02
AuthUser -- RF_GEC_03
AuthUser -- RF_GEC_04
@enduml
```

---

## Riepilogo Copertura Funzionale per Agenti (29 RF / 6 UC Bottom-Level)

| Diagramma Mid-Level | Sottosistema | N° Funzionalità (`RF`) | UC Bottom-Level Collegati | Attori Abilitati |
| :--- | :--- | :---: | :--- | :--- |
| `UCD_MID_GPR_01` | Gestione Profilazione | 7 | — (`SC_GPR_01`) | `UserNonAutenticato` (3), `UserAutenticato` (4) |
| `UCD_MID_GIA_01` | Gestione IA e Pianificazione | 4 | `UC_GIA_01`, `UC_GIA_02` | `UserAutenticato` |
| `UCD_MID_GDP_01` | Gestione Dispensa | 9 | `UC_GDP_03` | `UserAutenticato` |
| `UCD_MID_GLS_01` | Gestione Lista della Spesa | 5 | `UC_GLS_04`, `UC_GLS_05`, `UC_GLS_06` | `UserAutenticato` |
| `UCD_MID_GEC_01` | Gestione Economica | 4 | — (`SC_GEC_11`, `SC_GEC_12`) | `UserAutenticato` |

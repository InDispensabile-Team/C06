# RAD 3.4.2.1 - Top-Level Use Case Diagram (`UCD_Top_01`)

## Contesto per gli Agenti di Sviluppo e Testing
- **Documento sorgente:** Requirement Analysis Document (RAD) — Modello dei Casi d'Uso Top-Level (`UCD_Top_01`).
- **Scopo del file:** Definire la vista di alto livello del sistema **InDispensabile**, la gerarchia degli attori (`User`, `UserNonAutenticato`, `UserAutenticato`), i 5 sottosistemi funzionali e i confini di autorizzazione (RBAC).
- **File correlati:** Per il dettaglio dei singoli casi d'uso di ciascun sottosistema consultare `rad_3_4_2_2_mid_level_ucd.md`; per le relazioni `<<include>>`/`<<extend>>` consultare `rad_3_4_2_3_bottom_level_ucd.md`.

---

## Regole di Controllo Accessi (RBAC)
1. **`User` (Attore astratto):** Generalizzazione di tutti gli utenti della piattaforma.
2. **`UserNonAutenticato` (Guest):** Può accedere **esclusivamente** alle rotte pubbliche del sottosistema `Gestione Profilazione` (`Registrazione User`, `Autenticazione (Login)`, `Recupero Password`). Qualsiasi richiesta verso gli altri 4 sottosistemi deve essere intercettata da un filtro di autenticazione (es. `AuthFilter` su Apache Tomcat) con redirect alla pagina di login o stato HTTP `401/403`.
3. **`UserAutenticato`:** Dispone di una sessione HTTP valida e accede alle funzionalità riservate di `Gestione Profilazione` (`Visualizzazione Profilo`, `Modifica Profilo`, `Creazione Lista Allergeni`, `Disconnessione (Logout)`) e a tutti i moduli applicativi (`GIA`, `GDP`, `GLS`, `GEC`). Ogni query al database deve filtrare strettamente per `user_id` di sessione.

---

## Top-Level Use Case Diagram (`UCD_Top_01`)

Rappresenta la gerarchia degli attori e i cinque sottosistemi funzionali del sistema **InDispensabile**.

```plantuml
@startuml
title UCD_Top_01 - Top-Level Use Case Diagram (Sistema InDispensabile)
left to right direction
skinparam shadowing false
skinparam defaultFontName Arial
skinparam packageStyle folder

actor "User" as U
actor "UserNonAutenticato" as Guest
actor "UserAutenticato" as AuthUser

U <|-- Guest
U <|-- AuthUser

rectangle "Sistema InDispensabile" {
    folder "GESTIONE PROFILAZIONE" as GPR
    folder "GESTIONE INTELLIGENZA\nARTIFICIALE E PIANIFICAZIONE" as GIA
    folder "GESTIONE DISPENSA" as GDP
    folder "GESTIONE LISTA DELLA\nSPESA" as GLS
    folder "GESTIONE ECONOMICA" as GEC
}

Guest -- GPR

AuthUser -- GPR
AuthUser -- GIA
AuthUser -- GDP
AuthUser -- GLS
AuthUser -- GEC
@enduml
```

---

## Mappatura Sottosistemi Top-Level → Architettura SDD/ODD

| Acronimo | Sottosistema RAD | Sottosistema SDD | Controller / Facade ODD | Accesso Consentito |
| :---: | :--- | :--- | :--- | :--- |
| `GPR` | Gestione Profilazione | `AuthProfileSubsystem` | `AuthProfileControl` | `UserNonAutenticato`, `UserAutenticato` |
| `GIA` | Gestione Intelligenza Artificiale e Pianificazione | `AIPlanningSubsystem` | `MealPlanControl`, `AIPlanningFacade`, `AIEngine` | Solo `UserAutenticato` |
| `GDP` | Gestione Dispensa | `PantrySubsystem` | `PantryControl` | Solo `UserAutenticato` |
| `GLS` | Gestione Lista della Spesa | `ShoppingListSubsystem` | `ShoppingListControl` | Solo `UserAutenticato` |
| `GEC` | Gestione Economica | `EconomicSubsystem` | `EconomicControl` | Solo `UserAutenticato` |
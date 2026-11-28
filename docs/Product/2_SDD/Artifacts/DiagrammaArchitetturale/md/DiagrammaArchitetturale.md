# SDD 3.2.2 - Diagramma Architetturale (3-Tier + MVC)

## Contesto per gli Agenti di Sviluppo e Testing
- **Documento sorgente:** System Design Document (SDD v1.0) — Sezione `3.2.2 Diagramma Architetturale`.
- **Scopo del file:** Definire la separazione rigorosa in tre livelli fisici/logici (**Presentation Tier**, **Logic Tier**, **Data Tier**) per impedire violazioni di layering (es. query SQL nelle JSP/Servlet di vista o logica HTML nei DAO).

---

## Regole di Separazione tra i Livelli (Layering Rules)
1. **Presentation Tier (`*GUI`):**
   - Componenti: `AuthProfileGUI`, `PantryGUI`, `AIPlanningGUI`, `ShoppingListGUI`, `EconomicGUI`.
   - Stack: HTML5, CSS3, JavaScript, Bootstrap 5, Chart.js (per `EconomicGUI`).
   - **Regola:** Ogni GUI comunica **esclusivamente** con il proprio modulo del Logic Tier (via richieste HTTP/HTTPS o fetch JSON). Nessuna logica di business o accesso diretto al database (`ODG_04`).
2. **Logic Tier (Business Logic):**
   - Componenti: `GestioneProfilazione`, `GestioneDispensaDigitale`, `GestionePianoAlimentareAI`, `GestioneListaDellaSpesa`, `GestioneTracciabilitàEconomica`.
   - Stack: Java / Jakarta Servlet su Apache Tomcat (`indispensabile.logic`).
   - **Regola:** Coordina validazioni, contratti (`ODG_06`), interazioni tra moduli (tramite **Facade** e **Observer** in ODD) e accede ai dati **esclusivamente** tramite `InDispensabileDAO`.
3. **Data Tier (Storage):**
   - Componenti: `InDispensabileDAO` + `Database MySQL` (InnoDB) tramite driver **JDBC** (`MySQL Connector/J`).
   - **Regola:** Unico punto autorizzato a eseguire query SQL (`PreparedStatement`, `ODG_02`) e a gestire transazioni `commit`/`rollback` (`ODG_01`).

> **Nota di pulizia grafica rispetto allo screenshot SDD:** Il typo `GestioneTracciabiilitàEconomica` è stato normalizzato in **`GestioneTracciabilitàEconomica`** e l'artefatto grafico di una freccia verde isolata è stato rimosso.

---

## Diagramma PlantUML (`3.2.2 Diagramma Architetturale`)

```plantuml
@startuml
title SDD 3.2.2: Diagramma Architetturale (3-Tier MVC) - InDispensabile
skinparam shadowing false
skinparam defaultFontName Arial
skinparam componentStyle uml2
skinparam rectangleStyle roundcorner

rectangle "PRESENTATION TIER" as PresentationTier {
    component "AuthProfileGUI" <<component>> as AuthGUI
    component "PantryGUI" <<component>> as PantryGUI
    component "AIPlanningGUI" <<component>> as AIGUI
    component "ShoppingListGUI" <<component>> as ShoppingGUI
    component "EconomicGUI" <<component>> as EconomicGUI
}

rectangle "LOGIC TIER (BUSINESS LOGIC)" as LogicTier {
    component "GestioneProfilazione" <<component>> as AuthLogic
    component "GestioneDispensa\nDigitale" <<component>> as PantryLogic
    component "GestionePianoAlimentareAI" <<component>> as AILogic
    component "GestioneLista\nDellaSpesa" <<component>> as ShoppingLogic
    component "GestioneTracciabilitàEconomica" <<component>> as EconomicLogic
}

rectangle "DATA TIER (STORAGE)" as DataTier {
    component "InDispensabileDAO" <<component>> as DAO
    database "Database MySQL" as DB
}

' Presentation -> Logic
AuthGUI --> AuthLogic
PantryGUI --> PantryLogic
AIGUI --> AILogic
ShoppingGUI --> ShoppingLogic
EconomicGUI --> EconomicLogic

' Cooperazione orizzontale nel Logic Tier (implementata con Facade/Observer in ODD)
AuthLogic <-> PantryLogic
PantryLogic <-> AILogic
AILogic <-> ShoppingLogic
ShoppingLogic <-> EconomicLogic

' Logic -> Data Tier
AuthLogic --> DAO
PantryLogic --> DAO
AILogic --> DAO
ShoppingLogic --> DAO
EconomicLogic --> DAO

' DAO -> MySQL via JDBC
DAO -> DB : JDBC
@enduml
```
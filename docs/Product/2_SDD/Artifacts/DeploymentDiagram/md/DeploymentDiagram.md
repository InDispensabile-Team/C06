# SDD 3 & 4.1 - Architettura Proposta, Mapping HW/SW e Deployment Diagram

## Contesto per gli Agenti di Sviluppo e Testing
- **Documento sorgente:** System Design Document (SDD v1.0) — Capitoli `3.1`, `3.2`, `3.3` (`3.3.1 Deployment Diagram`) e `4.1`.
- **Scopo del file:** Definire lo stile architetturale **3-Tier + MVC**, le responsabilità dei **6 sottosistemi**, la topologia fisica di deployment (**Client Browser → Apache Tomcat/JDBC → MySQL**) e gli obiettivi dello strato di persistenza.
- **File correlati dell'SDD:**
  - `sdd_1_2_design_goals_e_trade_offs.md` (Design Goals e Trade-Offs)
  - `sdd_3_2_1_diagramma_sottosistemi.md` (Dipendenze tra i 6 sottosistemi)
  - `sdd_3_2_2_diagramma_architetturale.md` (Diagramma 3-Tier MVC)
  - `sdd_4_2_class_diagram_e_schema_db.md` (Class Diagram ristrutturato e 12 tabelle SQL)

---

## 3.1 Panoramica del Sistema (3-Tier + MVC)
La WebApp **InDispensabile** adotta un'architettura **3-Tier** combinata con il pattern **Model-View-Controller (MVC)** per separare presentazione, logica di business e persistenza:
- **Presentation Layer (View):** Realizzato in HTML5/CSS3/JavaScript responsive lato client (`AuthProfileGUI`, `PantryGUI`, `AIPlanningGUI`, `ShoppingListGUI`, `EconomicGUI`). Incapsula i Boundary Object e cattura gli eventi dello `User`.
- **Application Logic Layer (Controller):** Ospitato su server applicativo; include i controllori di business (`AuthProfileControl`, `PantryControl`, `MealPlanControl`, `ShoppingListControl`, `EconomicControl`, orchestrati nell'ODD con `AIPlanningFacade`, `AIEngine` e pattern `Observer`) per gestire flussi operativi, sincronizzazione tra ricette e scorte, chiamate IA e transazioni.
- **Storage Layer (Model):** Responsabile della memorizzazione, del recupero e dell'integrità transazionale degli oggetti persistenti tramite il sottosistema `InDispensabileDAO` verso il DBMS relazionale **MySQL**.

---

## 3.2 Decomposizione in Sottosistemi (High Cohesion & Loose Coupling)
1. **`GestioneProfilazione` (`AuthProfileSubsystem`):** Ciclo di vita account (Sign-up, Login con protezione anti-brute force `DG_02`, Logout, profilo), preferenze alimentari, restrizioni dietetiche e allergie/intolleranze mediche.
2. **`GestioneDispensaDigitale` (`PantrySubsystem`):** Inventario domestico virtuale (visualizzazione prodotti, inserimento manuale con quantità e data di scadenza, modifica/rettifica dosi residue, monitoraggio scadenze).
3. **`GestionePianoAlimentareAI` (`AIPlanningSubsystem`):** Pianificazione intelligente dei pasti settimanali e sincronizzazione delle scorte; interagisce con il motore IA per suggerire menu anti-spreco basati su scadenze e vincoli dietetici; gestisce `UC_GIA_02` (consumo pasto e decurtazione quantità).
4. **`GestioneListaDellaSpesa` (`ShoppingListSubsystem`):** Generazione e aggiornamento della lista spesa intelligente, aggiunta/rimozione manuale, ricezione automatica degli ingredienti esauriti (`RF_GDP_09`) e coordinamento del Checkout (acquisizione nuove scadenze e importo totale).
5. **`GestioneTracciabilitaEconomica` (`EconomicSubsystem`):** Gestione finanziaria e monitoraggio del risparmio (modulo `"Salva-Euro"`), raccolta spese, calcolo statistiche e generazione grafici dei trend mensili e annuali.
6. **`InDispensabileDAO` (`StorageSubsystem`):** Strato uniforme *Data Access Object* per isolare la logica applicativa dal DBMS, eseguire tutte le operazioni CRUD e garantire proprietà ACID e rollback (`DG_01`).

---

## 3.3 Mapping Hardware/Software
- **Accessibilità Multi-Dispositivo:** Applicazione web fruibile da qualsiasi browser (desktop, tablet, smartphone), indipendente da hardware e sistema operativo del client.
- **Infrastruttura Centralizzata:** L'infrastruttura lato server risiede su un unico server centrale per ridurre la latenza di rete interna, semplificare il deployment e ottimizzare i tempi di risposta.
- **Stack Tecnologico e Protocolli:**
  - **Comunicazione Client-Server:** Esclusivamente tramite protocollo cifrato **HTTPS** su TCP/IP per proteggere i dati sensibili in transito (GDPR).
  - **Application & Web Server:** **Apache Tomcat** (servlet container) intercetta le richieste HTTPS, esegue la logica applicativa e restituisce le viste aggiornate.
  - **Persistenza Dati:** DBMS relazionale **MySQL** (`ENGINE=InnoDB`) scelto per l'affidabilità e il rigoroso supporto transazionale ACID (`DG_01`).
  - **Integrazione Logica-Dati:** Driver **JDBC** (`MySQL Connector/J`) con `PreparedStatement` obbligatorio (`DG_02`).

---

## 3.3.1 Deployment Diagram

L'architettura fisica di deployment si articola su tre nodi principali:
1. **`Client Device` (`<<device>>`):** Terminale utente (PC, Tablet, Smartphone) con `<<execution environment>> Web Browser` che esegue `InDispensabile Front-End (HTML5, CSS3, JS)` e comunica via **TCP/IP (HTTPS)**.
2. **`Web Server` (`<<device>>`):** Nodo applicativo con `<<execution environment>> Apache Tomcat` che ospita i componenti `WebApp Back-End (Business Logic)` e `JDBC Driver`.
3. **`Database Server` (`<<device>>`):** Nodo di persistenza che ospita `MySQL`, interrogato dal `JDBC Driver` su **TCP/IP (JDBC)** per query transazionali e operazioni CRUD.

### Diagramma PlantUML (`3.3.1 Deployment Diagram`)

```plantuml
@startuml
title SDD 3.3.1: Deployment Diagram - InDispensabile
skinparam shadowing false
skinparam defaultFontName Arial

node "Client Device" <<device>> as ClientDevice {
    node "Web Browser" <<execution environment>> as Browser {
        component "InDispensabile Front-End\n(HTML5, CSS3, JS)" as Frontend
    }
}

node "Web Server" <<device>> as WebServer {
    node "Apache Tomcat" <<execution environment>> as Tomcat {
        component "WebApp Back-End\n(Business Logic)" as Backend
        component "JDBC Driver" as JDBC
    }
}

node "Database Server" <<device>> as DBServer {
    component "MySQL" as MySQL
}

ClientDevice -- WebServer
Browser ..> Tomcat : TCP/IP (HTTPS)
JDBC ..> MySQL : TCP/IP (JDBC)
@enduml
```

---

## 4.1 Strategia di Gestione dei Dati Persistenti
- **Incapsulamento:** Tutto l'accesso a MySQL è confinato nel sottosistema `InDispensabileDAO` per prevenire accoppiamenti rigidi tra business logic e database.
- **Obiettivi Chiave:**
  1. **Integrità Transazionale (ACID):** Ogni operazione di scrittura composita (checkout spesa, scalamento ingredienti al consumo del pasto, salvataggio piano settimanale) esegue commit atomico o rollback automatico in caso di anomalia o interruzione di rete.
  2. **Sicurezza e Privacy:** Protezione dei dati personali/credenziali (GDPR) e prevenzione strutturale di SQL Injection.
  3. **Tracciabilità Completa:** Copertura coerente dell'intero ciclo di vita degli alimenti (Dispensa → Piano IA → Lista Spesa → Dashboard Economica `"Salva-Euro"`).
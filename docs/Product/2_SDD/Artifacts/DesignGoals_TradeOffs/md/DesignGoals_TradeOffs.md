# SDD 1-2 - Introduzione, Design Goals e Trade-Offs (`InDispensabile`)

## Contesto per gli Agenti di Sviluppo e Testing
- **Documento sorgente:** System Design Document (SDD v1.0) — Capitoli `1` e `2`.
- **Scopo del file:** Definire lo scopo del sistema, la gerarchia prioritaria dei **6 Design Goals (`DG_01`–`DG_06`)** e i **Trade-Off progettuali vincolanti** che devono guidare ogni decisione implementativa (sicurezza, transazioni ACID, asincronia, manutenibilità).
- **File correlati dell'SDD:**
  - `sdd_3_3_architettura_e_deployment.md` (Architettura 3-Tier/MVC, Mapping HW/SW e Deployment Diagram)
  - `sdd_3_2_1_diagramma_sottosistemi.md`
  - `sdd_3_2_2_diagramma_architetturale.md`
  - `sdd_4_2_class_diagram_e_schema_db.md`

---

## 1. Introduzione

### 1.1 Scopo del Sistema
**InDispensabile** è una WebApp progettata per automatizzare la pianificazione alimentare e la gestione della spesa domestica per singoli utenti e nuclei familiari, riducendo lo spreco alimentare e generando un risparmio economico concreto. Si articola su 4 macro-aree funzionali:
1. **Generazione del piano alimentare:** scelta dello stile alimentare, allergie ed esclusioni temporanee per generare un menu settimanale bilanciato tramite motore IA.
2. **Gestione della Dispensa:** tracciamento degli alimenti presenti in casa e monitoraggio continuo delle date di scadenza con notifiche e suggerimenti di pasti anti-spreco.
3. **Lista della spesa:** inserimento automatico degli alimenti esauriti o mancanti per garantire la copertura del piano settimanale.
4. **Dashboard Economica ("Salva-Euro"):** memorizzazione e monitoraggio delle spese alimentari per analizzare sostenibilità e risparmio derivante dalla riduzione degli sprechi.

---

### 1.2 Design Goals (Ordinati per Priorità)

| Rank | ID | Nome & Descrizione | Categoria | RNF di Origine |
| :---: | :---: | :--- | :--- | :--- |
| **1** | `DG_01` | **Integrità dei Dati e Tolleranza ai Guasti:** Durante le operazioni di scrittura nel DB, il sistema deve garantire le proprietà ACID per evitare dati disallineati o duplicati, garantendo il rollback automatico della transazione in caso di fallimento della singola query; in caso di errore temporaneo di connessione, deve conservare lo stato della sessione notificando l'utente con un messaggio comprensibile senza perdita di dati. | Affidabilità (*Dependability*) | `RNF_R_01`, `RNF_R_02` |
| **2** | `DG_02` | **Sicurezza Informatica e Privacy:** Al verificarsi di più di 3 tentativi di accesso errati, il sistema deve bloccare temporaneamente l'utente per 15 minuti (protezione anti Brute Force); alla memorizzazione deve cifrare tutti i dati personali e sensibili nel DB secondo normativa GDPR; durante l'interazione con il DB deve prevenire vulnerabilità di tipo SQL Injection. | Protezione (*Security*) | `RNF_F_01`, `RNF_C_01`, `RNF_C_02` |
| **3** | `DG_03` | **Velocità di Risposta e Reattività:** L'architettura deve gestire le operazioni ad elevato carico computazionale in modo asincrono, preservando la reattività della UI ed evitando freeze; alla richiesta di generazione di un nuovo piano alimentare, il sistema deve fornirlo e mostrarlo a schermo in meno di 30 secondi. | Prestazioni (*Performance*) | `RNF_P_01` |
| **4** | `DG_04` | **Accessibilità Universale e UX:** Garantire una bassa curva di apprendimento (*Ease of Learning*) tramite un'interfaccia responsive coerente su tutti i dispositivi e tooltip interattivi guidati al primo accesso, riducendo al minimo il carico cognitivo dell'utente. | Usabilità (*End User Criteria*) | `RNF_U_01`, `RNF_U_02` |
| **5** | `DG_05` | **Architettura Modulare ed Estendibile:** Supportare il caricamento dinamico dei dati configurabili (es. stili alimentari) da risorse esterne, consentendone estensione e aggiornamento senza modificare o ricompilare il codice applicativo. | Manutenibilità (*Supportability*) | `RNF_S_01` |
| **6** | `DG_06` | **Robustezza delle Credenziali:** Alla registrazione di una nuova password, validare la stringa richiedendo: lunghezza minima di 8 caratteri, almeno una lettera maiuscola, almeno un numero e almeno un carattere speciale. Se anche un solo requisito non è soddisfatto, rifiutare la registrazione indicando le regole non rispettate. | Sicurezza (*Functionality*) | `RNF_F_02` |

---

### 1.2.1 Trade-Offs (Regole Decisionali Vincolanti per gli Agenti)

| Trade-Off | Priorità Scelta | Direttiva Implementativa |
| :--- | :--- | :--- |
| **Usabilità vs Sicurezza** | **Priorità alla Sicurezza** | Applicare regole rigorose di validazione password, protezione brute-force e cifratura GDPR anche a costo di maggiore attrito in registrazione/login; compensare restituendo messaggi di errore chiari e puntuali sulle regole violate. |
| **Performance vs Affidabilità** | **Priorità all'Affidabilità** | Privilegiare correttezza, consistenza ACID e meccanismi di rollback rispetto alla minima latenza per evitare disallineamenti tra pasto consumato e giacenze in dispensa, accettando un lieve overhead entro i limiti di usabilità. |
| **Manutenibilità vs Tempo di Rilascio** | **Priorità alla Manutenibilità** | Preferire un'architettura modulare, estendibile e disaccoppiata (Design Pattern GoF, DAO, configurazioni esterne) rispetto a soluzioni rapide e monolitiche con dati hardcoded. |

---

### 1.3 Definizioni, Acronimi e Abbreviazioni
- **`SOW`**: Statement of Work
- **`RAD`**: Requirement Analysis Document
- **`SDD`**: System Design Document
- **`ODD`**: Object Design Document
- **`RNF`**: Requisito Non Funzionale
- **`DG`**: Design Goals
- **`GPR`**: Gestione Profilazione
- **`GIA`**: Gestione Intelligenza Artificiale e Pianificazione
- **`GDP`**: Gestione Dispensa
- **`GLS`**: Gestione Lista della Spesa
- **`GEC`**: Gestione Economica

---

## 2. Architettura Software del Sistema Corrente
Il sistema corrente di gestione della dispensa e pianificazione alimentare settimanale si basa su processi manuali e disaggregati (note cartacee, memoria personale, app di scontrini scollegate dall'inventario di casa). L'assenza di un'architettura centralizzata impedisce il monitoraggio in tempo reale delle scadenze e provoca spreco alimentare ed economico.
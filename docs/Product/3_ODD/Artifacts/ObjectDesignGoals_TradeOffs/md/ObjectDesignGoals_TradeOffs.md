# ODD 1.2 - Object Design Goals e Trade-Offs (`InDispensabile`)

## Contesto per gli Agenti di Sviluppo e Testing
- **Documento sorgente:** Object Design Document (`C06_ODD v1.0`, data `26/11/2026`) — Sezioni `1.2 Object Design Goals` e `1.2.1 Trade-Offs`.
- **Progetto:** InDispensabile (Team C06 — WebApp Java 17 / Jakarta Servlet su Apache Tomcat + H2 / MySQL InnoDB via JDBC).
- **Scopo del file:** Fornire agli agenti i **6 Object Design Goals (`ODG_01`–`ODG_06`)** e i **3 Trade-Off progettuali (`TO_01`–`TO_03`)** tradotti in vincoli concreti a livello di classi, metodi, eccezioni, transazioni e strutture dati.
- **File correlati dell'ODD:**
  - `odd_1_7_1_facade_pattern.md` (Pattern Facade)
  - `odd_1_7_2_observer_pattern.md` (Pattern Observer — Push Model)
  - `odd_2_1_logic_layer.md` (`indispensabile.logic`)
  - `odd_2_2_model_layer.md` (`indispensabile.model` e `indispensabile.model.enums`)
  - `odd_2_3_persistence_layer.md` (`indispensabile.persistence`)

---

## Note di Allineamento per gli Agenti (ODD Testo ↔ ODD Class Diagram)
1. **Nome Controller di Autenticazione (`ODG_02`):** La classe concreta definitiva per autenticazione, profilo, tracking brute-force e cifratura è **`AuthProfileControl`** (`odd_2_1_logic_layer.md`). Non creare mai una classe duplicata `AuthControl`.
2. **Stato Onboarding (`ODG_04`):** Il tracciamento di fruizione dei tooltip guidati al primo accesso deve risiedere nel Model/Controller (attributo persistente `onboardingCompleted` su `User`, gestito tramite `AuthProfileControl` e `InDispensabileDAO`), mai esclusivamente in logica client-side.
3. **Configurazioni Esterne (`ODG_05`):** Gli stili alimentari devono essere caricati dinamicamente all'avvio da `src/main/resources/diets.json` tramite componente dedicato (es. `DietConfigLoader`) e salvati su `User.diet_preference` e `WeeklyMenu.diet_preference` come `VARCHAR(100)` (`String` nel Model, con `DietType` come insieme dei valori predefiniti) per consentire estensioni senza ricompilazione.

---

## 1.2 Object Design Goals (`Totale: 6`)

| Rank | ID ODG | Categoria | DG di Origine | Descrizione (Specifica Object-Level) |
| :---: | :---: | :--- | :---: | :--- |
| **1** | **`ODG_01`** | Affidabilità | `DG_01` | Le classi del livello di persistenza incapsulano ogni operazione di scrittura multipla in transazioni JDBC esplicite, garantendo le proprietà ACID tramite `commit()` atomico o `rollback()` esplicito nei blocchi `catch`. Le eccezioni SQL a basso livello vengono catturate, ripulite nel blocco `finally` e incapsulate in eccezioni personalizzate di dominio (`DataAccessException`) propagate ai Controller. I Controller intercettano tali eccezioni impedendo l'aggiornamento dello stato in memoria degli oggetti Entity, preservando i dati nella sessione HTTP dell'utente e restituendo alla View un messaggio d'errore comprensibile. |
| **2** | **`ODG_02`** | Sicurezza | `DG_02` | Le classi Entity (come `User`) applicano rigorosamente l'*Information Hiding* dichiarando tutti gli attributi `private` e controllando l'accesso tramite metodi getter e setter con logica di cifratura GDPR (`javax.crypto`/`jBCrypt`) per i dati sensibili. `AuthProfileControl` traccia i tentativi di accesso errati bloccando l'account per 15 minuti al raggiungimento di 3 fallimenti consecutivi (`>= 3`) contro attacchi Brute Force, mentre i metodi DAO (`InDispensabileDAO`) impiegano esclusivamente `PreparedStatement` per prevenire SQL Injection. |
| **3** | **`ODG_03`** | Performance | `DG_03` | Le classi dei sottosistemi `GIA` e `GDP` adottano strutture dati efficienti per l'ottenimento e l'incrocio dei dati in tempo costante (`HashMap`, complessità O(1)) riducendo la complessità computazionale e la latenza del sistema. Ogni operazione ad alto carico deve essere eseguita in modo asincrono su un thread secondario per evitare di bloccare quello principale in cui avviene il rendering della GUI; ogni operazione di questo tipo deve terminare entro 30 secondi. |
| **4** | **`ODG_04`** | Usabilità / Accessibilità | `DG_04` | I componenti di presentazione (Boundary/View) sono totalmente disaccoppiati dalle classi di logica applicativa (Control) mediante l'adozione del pattern MVC, garantendo usabilità e accessibilità universale su viewport eterogenei. Le classi grafiche sono progettate in modo modulare per incapsulare esclusivamente l'adattamento del layout responsive e la renderizzazione visiva dei tooltip interattivi guidati (onboarding al primo accesso). La logica di business e il controllo dello stato di fruizione dei tutorial non risiedono nella View, ma sono delegati ai Controller e tracciati come attributi persistenti nelle entità di dominio del Model, impedendo qualsiasi commistione tra logica applicativa e codice di interfaccia. |
| **5** | **`ODG_05`** | Manutenibilità (Supportability) | `DG_05` | Le classi sono progettate secondo il principio di *Single Responsibility* (*High Cohesion*) e collaborano tramite interfacce e Design Pattern (*Loose Coupling*). Il caricamento dinamico delle configurazioni esterne (es. stili alimentari da `diets.json`) è delegato a componenti dedicati, consentendo l'estensione del sistema senza modificare il codice applicativo. |
| **6** | **`ODG_06`** | Profilazione *(SDD `DG_06`: Sicurezza/Functionality)* | `DG_06` | Il sistema garantisce controlli rigorosi sui parametri in ingresso mediante pre-condizioni e validatori dedicati, verificando che la password abbia lunghezza >= 8 caratteri, almeno una maiuscola, almeno un numero e almeno un carattere speciale. Gli input non conformi devono essere rifiutati tramite eccezioni o messaggi specifici, indicando puntualmente le regole non rispettate. |

---

## 1.2.1 Trade-Offs (`Totale: 3`)

| ID | Trade-Off | Priorità Scelta | ODG Coinvolti | Descrizione e Motivazione |
| :---: | :--- | :--- | :---: | :--- |
| **`TO_01`** | **Usabilità vs Sicurezza** | **Priorità alla Sicurezza** | `ODG_02`, `ODG_06` vs `ODG_04` | A livello di Object Design, l'adozione di un rigoroso *Information Hiding*, della validazione rigida delle password, del blocco temporaneo gestito nei Controller al raggiungimento di 3 tentativi errati consecutivi (`>= 3`) e dell'impiego sistematico di `PreparedStatement` contro le SQL Injection introduce maggiore complessità nei flussi di controllo e potenziale attrito durante registrazione e accesso. Il sistema privilegia la Sicurezza per tutelare account e dati sensibili nel rispetto del GDPR, ma contiene l'impatto sull'usabilità intercettando le violazioni tramite eccezioni dedicate e restituendo alle classi di presentazione messaggi di errore chiari, puntuali e contestuali sulle regole non rispettate o sui tempi di attesa. |
| **`TO_02`** | **Performance vs Affidabilità** | **Priorità all'Affidabilità** | `ODG_01` vs `ODG_03` | Il sistema si basa sul meccanismo delle transazioni per evitare stati di inconsistenza dei dati: ogni metodo DAO viene gestito internamente tramite una transazione e, qualora una delle sue operazioni venga invalidata o fallisca, l'intera transazione viene annullata tramite `rollback`, riportando il database allo stato iniziale e garantendo consistenza globale. L'approccio MVC introduce un leggero overhead prestazionale per il disaccoppiamento e le chiamate tra classi, compensato da un netto guadagno in affidabilità e chiarezza del codice. Pur dando priorità all'affidabilità, le prestazioni restano elevate gestendo in modo asincrono le operazioni ad alto carico (come la chiamata al Motore AI per il piano settimanale, in < 30 s) e usando strutture dati `HashMap` per accessi in tempo costante O(1). |
| **`TO_03`** | **Manutenibilità vs Tempo di Sviluppo** | **Priorità alla Manutenibilità** | `ODG_05` vs Tempo di Sviluppo | L'adozione di un'architettura orientata agli oggetti basata su Design Pattern (`Facade`, `Observer`), interfacce astratte, configurazioni esterne e classi dedicate alla validazione comporta un aumento del numero di classi, delle LOC e dello sforzo implementativo iniziale rispetto a una soluzione monolitica con dati hardcoded. Tale complessità iniziale viene accettata in favore della manutenibilità, poiché favorisce un'architettura più modulare, estendibile e testabile, semplificando modifiche, aggiornamenti e introduzione di nuove funzionalità nel lungo periodo. |

---

## Checklist Rapida di Conformità per gli Agenti
- [ ] **`ODG_01` / `TO_02`:** Ogni scrittura multipla in `InDispensabileDAO` usa `setAutoCommit(false)`, `commit()`, `rollback()` nel `catch`, pulizia risorse nel `finally` e propaga `DataAccessException` senza sporcare lo stato in `HttpSession`.
- [ ] **`ODG_02` / `TO_01`:** Attributi `private` su tutte le Entity; `jBCrypt` + `javax.crypto` per GDPR; lockout 15 min al 3° errore consecutivo (`>= 3`) in `AuthProfileControl`; `PreparedStatement` ovunque (zero `Statement`).
- [ ] **`ODG_03` / `TO_02`:** `HashMap` per lookup ingredienti/allergeni in `GIA`/`GDP`; esecuzione asincrona con timeout < 30 s su `AIEngine`.
- [ ] **`ODG_04`:** Nessuna logica di business o stato tutorial nella View; layout responsive Bootstrap 5.
- [ ] **`ODG_05` / `TO_03`:** Rispetto rigoroso di `Facade`, `Observer` (Push) e caricamento esterno degli stili alimentari da `src/main/resources/diets.json` (`dietPreference` come `String`).
- [ ] **`ODG_06` / `TO_01`:** Validatori dedicati con pre-condizioni esplicite e messaggi puntuali su ogni regola password non soddisfatta.

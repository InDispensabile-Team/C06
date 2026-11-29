# RAD 3.2 - Requisiti Funzionali (`InDispensabile`)

## Contesto per gli Agenti di Sviluppo e Testing
- **Documento sorgente:** Requirement Analysis Document (RAD) — Sezione `3.2 Requisiti Funzionali` (`InDispensabile_Requisiti_Funzionali`).
- **Scopo del file:** Fornire l'elenco completo e normativo dei **29 requisiti funzionali** del sistema suddivisi per modulo (`GPR`, `GIA`, `GDP`, `GLS`, `GEC`), con priorità di sviluppo, attori abilitati e mappatura verso i componenti dell'ODD (`indispensabile.logic`, `indispensabile.persistence`, `indispensabile.model`).
- **Ordine di implementazione consigliato per gli Agenti:** Implementare prioritariamente tutti i requisiti con priorità **Elevata** (MVP funzionante end-to-end), seguiti da **Media** e infine **Bassa** (`RF_GEC_04`).

---

## 1. Attori del Sistema

| Attore | Descrizione |
| :--- | :--- |
| **`UserNonAutenticato`** | Utente che non ha ancora effettuato il login e può registrarsi, recuperare la password o effettuare il login. |
| **`UserAutenticato`** | Utente che ha effettuato l'accesso e può utilizzare appieno le funzionalità della WebApp. |

---

## 2. Gestioni (Moduli Funzionali)

| Modulo (Gestione) | Acronimo | Sottosistema SDD | Controller / Servizi ODD | N° Requisiti |
| :--- | :---: | :--- | :--- | :---: |
| Gestione Profilazione | `GPR` | `AuthProfileSubsystem` | `AuthProfileControl` | 7 |
| Gestione Intelligenza Artificiale e Pianificazione | `GIA` | `AIPlanningSubsystem` | `MealPlanControl`, `AIPlanningFacade`, `AIEngine` | 4 |
| Gestione Dispensa | `GDP` | `PantrySubsystem` | `PantryControl` | 9 |
| Gestione Lista Spesa | `GLS` | `ShoppingListSubsystem` | `ShoppingListControl` | 5 |
| Gestione Economica | `GEC` | `EconomicSubsystem` | `EconomicControl` | 4 |

---

## 3. Dettaglio Requisiti Funzionali

### 3.2.1 Gestione Profilazione (`GPR`)

| ID | Nome | Descrizione | Attori | Priorità | Mapping ODD / Note Implementative |
| :--- | :--- | :--- | :--- | :---: | :--- |
| **`RF_GPR_01`** | Registrazione User | Alla ricezione di un'email e di una password valide, il sistema deve creare un nuovo account utente nel database. | `UserNonAutenticato` | **Elevata** | `AuthProfileControl.registerUser()` + `InDispensabileDAO.saveUser()` + creazione `Balance` iniziale (`0.00`). Validazione `RNF_F_02`. |
| **`RF_GPR_02`** | Autenticazione (Login) | Alla ricezione di credenziali di accesso valide, il sistema deve autenticare lo User nella piattaforma. | `UserNonAutenticato` | **Elevata** | `AuthProfileControl.login()` + `User.verifyPassword()`. Protezione Brute Force `RNF_F_01`. |
| **`RF_GPR_03`** | Disconnessione (Logout) | Su richiesta dello User autenticato, il sistema deve effettuare la disconnessione dello User dalla piattaforma. | `UserAutenticato` | **Media** | `AuthProfileControl.logout()` + invalidazione `HttpSession` su Tomcat. |
| **`RF_GPR_04`** | Visualizzazione Profilo | Su richiesta dello User autenticato, il sistema deve mostrare i dati anagrafici dello User a schermo. | `UserAutenticato` | **Media** | Endpoint profilo su `AuthProfileControl` + `InDispensabileDAO.findUserByEmail()` (decifratura campi sensibili se cifrati, esclusa password). |
| **`RF_GPR_05`** | Modifica Profilo | Alla ricezione di nuovi dati anagrafici validi, il sistema deve aggiornare le informazioni dell'utente nel database. | `UserAutenticato` | **Media** | Aggiornamento `User` su `AuthProfileControl` + `InDispensabileDAO` con validazione email univoca e `PreparedStatement`. |
| **`RF_GPR_06`** | Recupero Password | Alla ricezione di un indirizzo email registrato, il sistema deve inviare una mail contenente un link per consentire il reset della password. | `UserNonAutenticato` | **Media** | Generazione token reset temporaneo (con scadenza) + invio mail SMTP (o servizio mock/log in ambiente locale/test). |
| **`RF_GPR_07`** | Creazione Lista Allergeni | All'inserimento di uno o più allergeni da parte dell'utente, il sistema deve salvare queste informazioni in modo persistente associandole all'account dell'utente. | `UserAutenticato` | **Elevata** | `AuthProfileControl.setExclusions()` + `InDispensabileDAO.saveAllergens()` (tabella `Allergen`). |

---

### 3.2.2 Gestione Intelligenza Artificiale e Pianificazione (`GIA`)

| ID | Nome | Descrizione | Attori | Priorità | Mapping ODD / Note Implementative |
| :--- | :--- | :--- | :--- | :---: | :--- |
| **`RF_GIA_01`** | Selezione Stile Alimentare | Alla selezione dello stile alimentare, il sistema deve salvare la scelta eseguita dall'utente (es. vegetariano, vegano, chetogenico, ecc.) per personalizzare i suggerimenti di pianificazione dell'IA. | `UserAutenticato` | **Elevata** | Stili caricati da file di configurazione esterno (`RNF_S_01`). Letto tramite `AuthProfileControl.getDietaryProfile()`. |
| **`RF_GIA_02`** | Impostazione Esclusioni Temporanee | Il sistema deve consentire all'utente di definire esclusioni temporanee di specifici alimenti o ingredienti per adattare i piani generati dall'IA. | `UserAutenticato` | **Media** | `AuthProfileControl.setExclusions()` (es. esclusione settimanale `"zucca"` / `"carne rossa"` passata ad `AIPlanningFacade`). |
| **`RF_GIA_03`** | Generazione Piano Alimentare | Alla richiesta dell'utente autenticato, il sistema deve generare un piano alimentare settimanale basato sulle preferenze salvate e sugli alimenti disponibili in dispensa. | `UserAutenticato` | **Elevata** | Pattern **Facade**: `MealPlanControl.generateWeeklyPlan()` → `AIPlanningFacade` → `AIEngine` + filtro/retry anti-allergeni + `saveWeeklyMenu()`. Asincrono $< 30$ s (`RNF_P_01`). |
| **`RF_GIA_04`** | Registrazione Consumo Pasto | Alla pressione del pulsante `'Consumato'` per un pasto pianificato, il sistema deve registrare il pasto come `'consumato'` nel database. | `UserAutenticato` | **Elevata** | Pattern **Observer (Push)**: `MealPlanControl.recordMealConsumption(meal)` → `notifyObservers(meal)` (trigger di `RF_GDP_02` e `RF_GDP_09`). |

---

### 3.2.3 Gestione Dispensa (`GDP`)

| ID | Nome | Descrizione | Attori | Priorità | Mapping ODD / Note Implementative |
| :--- | :--- | :--- | :--- | :---: | :--- |
| **`RF_GDP_01`** | Monitoraggio Dispensa | Su richiesta dell'utente autenticato, il sistema deve mostrare a schermo lo stato aggiornato delle scorte presenti nella dispensa. | `UserAutenticato` | **Elevata** | `PantryControl.getAvailableStock()` → `InDispensabileDAO.findPantryByUser()`. Supporta eliminazione manuale alimenti avariati (`UC_GDP_03`). |
| **`RF_GDP_02`** | Aggiornamento Automatico Dispensa | Alla conferma del consumo di un pasto, il sistema deve sottrarre le quantità esatte degli ingredienti utilizzati dalla dispensa digitale. | `UserAutenticato` | **Elevata** | `PantryControl.update(meal)` → `deductQuantities(meal)` (ConcreteObserver 1 registrato per primo). Transazionale ACID (`RNF_R_01`). |
| **`RF_GDP_03`** | Modifica Manuale Dispensa | Alla ricezione di una nuova quantità (o scadenza) inserita manualmente, il sistema deve aggiornare la giacenza dell'alimento nella dispensa digitale. | `UserAutenticato` | **Media** | `PantryControl.updateItemQuantity()` + supporto modifica `expirationDate` (`SC_GDP_02`) → `InDispensabileDAO.updatePantryItem()`. |
| **`RF_GDP_04`** | Aggiunta Manuale Dispensa | Alla ricezione di un nuovo alimento inserito manualmente, il sistema deve aggiornare la giacenza dell'alimento nella dispensa digitale. | `UserAutenticato` | **Media** | `PantryControl.addPantryItem()` → `InDispensabileDAO.savePantryItem()`. Validazione `quantity > 0` e data scadenza $\ge$ data odierna. |
| **`RF_GDP_05`** | Notifica Scadenza | Quando la data di scadenza di un alimento in dispensa è inferiore o uguale a $24$ ore, il sistema deve notificare l'utente. | `UserAutenticato` | **Elevata** | `PantryItem.isExpiringWithin24Hours()` + `PantryControl.getExpiringItems()` + badge/notifica UI + suggerimenti ricette IA (`getExpirationSuggestions`). |
| **`RF_GDP_06`** | Avviso Riepilogo | Alla selezione del pulsante `'Cucinato'`, il sistema deve mostrare a schermo un avviso di riepilogo contenente gli ingredienti e le dosi della ricetta. | `UserAutenticato` | **Media** | Boundary `ConsumedForm` (`UC_GIA_02` passi 1–3): modale con lista `RecipeIngredient` prima della conferma definitiva. |
| **`RF_GDP_07`** | Rettifica Ingredienti | Alla ricezione di nuove quantità inserite nell'avviso di riepilogo, il sistema deve aggiornare le dosi degli ingredienti calcolate per il consumo. | `UserAutenticato` | **Elevata** | Permette all'utente di modificare le dosi effettive nel `ConsumedForm` prima di invocare `MealPlanControl.recordMealConsumption(meal)`. |
| **`RF_GDP_08`** | Rimozione per Esaurimento | Quando la quantità di un ingrediente in dispensa raggiunge il valore zero, il sistema deve rimuovere l'alimento dalla dispensa digitale. | `UserAutenticato` | **Elevata** | `PantryControl.removeDepletedItem()` → `InDispensabileDAO.deletePantryItem()` quando `quantity <= 0`. |
| **`RF_GDP_09`** | Auto-Aggiunta a Lista Spesa | Qualora a seguito della registrazione di un consumo la quantità di un ingrediente in dispensa risulti pari a zero (g/ml), il sistema deve rimuovere il prodotto dalla dispensa e inserirlo automaticamente nella Lista della Spesa. | `UserAutenticato` | **Elevata** | `ShoppingListControl.update(meal)` → `addDepletedItems(meal)` (ConcreteObserver 2 registrato dopo `PantryControl`). |

---

### 3.2.4 Gestione Lista della Spesa (`GLS`)

| ID | Nome | Descrizione | Attori | Priorità | Mapping ODD / Note Implementative |
| :--- | :--- | :--- | :--- | :---: | :--- |
| **`RF_GLS_01`** | Consultazione della Lista Spesa | All'accesso alla sezione dedicata, il sistema deve visualizzare l'elenco dei prodotti presenti nella lista della spesa per farli visualizzare allo User. | `UserAutenticato` | **Elevata** | `ShoppingListControl.getActiveShoppingList()` → `InDispensabileDAO.findActiveShoppingList()`. Avviso `"La tua lista è vuota."` se vuota. |
| **`RF_GLS_02`** | Aggiornamento Lista Spesa | All'avvio della sessione, il sistema deve aggiornare in tempo reale l'elenco dei prodotti presenti nella lista della spesa attingendo direttamente dal database centrale. | `UserAutenticato` | **Elevata** | Lettura fresca da MySQL all'avvio sessione e ad ogni accesso alla sezione Lista Spesa (no cache stantia). |
| **`RF_GLS_03`** | Aggiunta Prodotto alla Lista Spesa | Alla ricezione di un nuovo prodotto, il sistema deve aggiungere il prodotto alla lista della spesa salvando la modifica in modo persistente. | `UserAutenticato` | **Media** | `ShoppingListControl.addItem()` → `InDispensabileDAO.saveShoppingList()`. Validazione nome non vuoto (`UC_GLS_05`). |
| **`RF_GLS_04`** | Rimozione Prodotto Lista Spesa | Alla selezione di una voce, il sistema deve eliminare il prodotto non necessario dalla lista della spesa aggiornando immediatamente l'interfaccia grafica. | `UserAutenticato` | **Media** | `ShoppingListControl.removeItem()` con modale di conferma rimozione (`SC_GLS_10`). |
| **`RF_GLS_05`** | Checkout Lista Spesa | Alla conferma di acquisto della lista della spesa, il sistema deve svuotare la lista e aggiungere i prodotti acquistati con le relative quantità e data di scadenza nella dispensa dell'utente registrando il relativo prezzo. | `UserAutenticato` | **Elevata** | `ShoppingListControl.checkoutShoppingList()`: transazione atomica ACID (`RNF_R_01`) che coordina `PantryControl` (`RF_GDP_04`) ed `EconomicControl` (`RF_GEC_01`). |

---

### 3.2.5 Gestione Economica (`GEC`)

| ID | Nome | Descrizione | Attori | Priorità | Mapping ODD / Note Implementative |
| :--- | :--- | :--- | :--- | :---: | :--- |
| **`RF_GEC_01`** | Tracciamento Economico Spesa | All'inserimento del costo dei prodotti acquistati, il sistema deve registrare l'importo totale della spesa nel Database. | `UserAutenticato` | **Elevata** | `EconomicControl.recordExpense(userId, amount, listId)` + `Balance.addExpense()` + `InDispensabileDAO.saveExpenseRecord()`. |
| **`RF_GEC_02`** | Aggiunta Spesa Manuale | Alla ricezione di un importo inserito manualmente dall'utente, il sistema deve registrare la spesa extra nel database. | `UserAutenticato` | **Media** | `EconomicControl.recordExpense(userId, amount, null)`. Richiede `ExpenseRecord.shopping_list_id INT NULL` su DB. |
| **`RF_GEC_03`** | Calcolo Media Mensile | All'accesso alla sezione economica, il sistema deve calcolare e mostrare a schermo la spesa totale e la media mensile sostenuta dall'utente. | `UserAutenticato` | **Media** | `EconomicControl.calculateTotalSpent()`, `calculateMonthlyAverage()`, `getSpendingTrends()` + grafico a colonne **Chart.js** (`SC_GEC_12`). |
| **`RF_GEC_04`** | Calcolo Media Annuale | All'accesso alla sezione economica, il sistema deve calcolare e mostrare a schermo la spesa totale e la media annuale sostenuta dall'utente. | `UserAutenticato` | **Bassa** | `EconomicControl.calculateAnnualAverage()` + visualizzazione aggregata su Dashboard Economica (`EconomicGUI`). |

---

## Riepilogo Priorità di Sviluppo

| Priorità | Conteggio | Requisiti |
| :--- | :---: | :--- |
| **Elevata** | 16 | `RF_GPR_01`, `RF_GPR_02`, `RF_GPR_07`, `RF_GIA_01`, `RF_GIA_03`, `RF_GIA_04`, `RF_GDP_01`, `RF_GDP_02`, `RF_GDP_05`, `RF_GDP_07`, `RF_GDP_08`, `RF_GDP_09`, `RF_GLS_01`, `RF_GLS_02`, `RF_GLS_05`, `RF_GEC_01` |
| **Media** | 12 | `RF_GPR_03`, `RF_GPR_04`, `RF_GPR_05`, `RF_GPR_06`, `RF_GIA_02`, `RF_GDP_03`, `RF_GDP_04`, `RF_GDP_06`, `RF_GLS_03`, `RF_GLS_04`, `RF_GEC_02`, `RF_GEC_03` |
| **Bassa** | 1 | `RF_GEC_04` |

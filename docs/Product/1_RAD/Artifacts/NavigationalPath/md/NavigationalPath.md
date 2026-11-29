# RAD 3.4.5.1 - Navigational Path (`NP_01_Homepage`) e Mappa delle Rotte

## Contesto per gli Agenti di Sviluppo e Testing
- **Documento sorgente:** Requirement Analysis Document (RAD) — `NP_01_Homepage`.
- **Scopo del file:** Definire l'albero di navigazione della WebApp **InDispensabile** a partire dalla Home Page / Dashboard autenticata, collegando ogni nodo alle viste UI (`SDD 3.1`), ai Boundary Object (`rad_3_4_3_object_model_and_dictionary.md`), ai Controller ODD (`indispensabile.logic`) e alle rotte HTTP/Servlet suggerite su **Apache Tomcat**.

---

## Note di Allineamento per gli Agenti
1. **Normalizzazione Acronimo:** Nel diagramma RAD `NP_01_Homepage` la sezione Dispensa è etichettata `(GDS)`; nel resto della documentazione (RAD/SDD/ODD) l'acronimo ufficiale è **`GDP`** (*Gestione Dispensa*). Utilizzare il path coerente `/pantry` nel codice.
2. **Rotte Pubbliche (Pre-Dashboard):** L'accesso a `HOME PAGE / DASHBOARD` richiede autenticazione (`UserAutenticato`). Le rotte pubbliche di ingresso per `UserNonAutenticato` sono `/login`, `/register` (`UI_01_RegistrazioneUser`), `/recover-password` e `/reset-password` (`RF_GPR_06`).
3. **Coerenza con `UI_02_HomePage`:** Tutte le 5 macro-sezioni del Navigational Path sono raggiungibili direttamente sia dalla **Navbar superiore persistente** sia dalle card centrali della Dashboard.

---

## 1. Diagramma PlantUML (`NP_01_Homepage`)

```plantuml
@startmindmap
title NP_01_Homepage - Navigational Path (InDispensabile)
skinparam shadowing false
skinparam defaultFontName Arial

* HOME PAGE /\nDASHBOARD

** Sezione Dispensa\nDigitale (GDP / GDS)
*** Visualizza Dispensa
*** Aggiungi Alimento Manualmente\n(AddFoodForm)
*** Modifica/Rettifica Quantità\n(Tooltip rapido)

** Sezione Piano\nAlimentare IA (GIA)
*** Visualizza Menu Settimanale
*** Conferma Consumo Pasto\n(ConsumedButton e Avviso Riepilogo)
*** Genera Piano Alimentare
*** Modifica Stile Alimentare\n(DietButton e Form di selezione)
*** Imposta Esclusioni Temporanee\n(Filtri IA)

** Sezione Lista\ndella Spesa (GLS)
*** Visualizza Lista Spesa
*** Aggiungi Prodotto
*** Checkout Acquisti\n(CheckoutButton)
**** Form Inserimento Date di Scadenza
**** Inserimento Importo Spesa in €

** Dashboard Economica
*** Visualizza Grafici e Trend Economici\n(Mensili/Annuali)
*** Aggiungi Spesa

** Sezione Profilo
*** Impostazioni Profilo\n(Modifica Dati, Password, Lista Allergeni)
*** Disconnessione (Logout)
@endmindmap
```

---

## 2. Mappatura Navigational Path → Rotte WebApp & Controller ODD

| Nodo Navigational Path | Rotta Suggerita (Tomcat) | Accesso | Vista SDD / Mockup | Controller / Azione ODD |
| :--- | :--- | :--- | :--- | :--- |
| **Autenticazione / Registrazione** *(Pre-Home)* | `/register`, `/login`, `/recover-password`, `/reset-password` | `UserNonAutenticato` | `AuthProfileGUI` (`UI_01`) | `AuthProfileControl.registerUser()`, `login()` |
| **HOME PAGE / DASHBOARD** | `/home` (o `/`) | `UserAutenticato` | `UI_02_HomePage` | Aggrega conteggi da `PantryControl`, `ShoppingListControl`, `EconomicControl` |
| **Dispensa → Visualizza Dispensa** | `GET /pantry` | `UserAutenticato` | `PantryGUI` | `PantryControl.getAvailableStock()` + alert scadenze $\le 24$h |
| **Dispensa → Aggiungi Alimento Manualmente** | `POST /pantry/add` | `UserAutenticato` | `AddFoodButton`, `FoodForm` | `PantryControl.addPantryItem()` |
| **Dispensa → Modifica/Rettifica Quantità** | `POST /pantry/update` | `UserAutenticato` | Tooltip rapido / Form modifica | `PantryControl.updateItemQuantity()` (+ scadenza) |
| **Dispensa → Elimina Alimento** *(da `AD_GDP_03`)* | `POST /pantry/delete` | `UserAutenticato` | Pulsante Elimina | `PantryControl.removeDepletedItem()` |
| **Piano IA → Visualizza Menu Settimanale** | `GET /meal-plan` | `UserAutenticato` | `AIPlanningGUI` | Carica `WeeklyMenu` attivo (14 `Meal`) |
| **Piano IA → Genera Piano Alimentare** | `POST /meal-plan/generate` *(async)* | `UserAutenticato` | `AIPlanningGUI` | `MealPlanControl.generateWeeklyPlan()` → `AIPlanningFacade` |
| **Piano IA → Conferma Consumo Pasto** | `POST /meal-plan/consume` | `UserAutenticato` | `ConsumedButton`, `ConsumedForm` | `MealPlanControl.recordMealConsumption()` → **Observer** |
| **Piano IA → Modifica Stile Alimentare** | `POST /meal-plan/diet` | `UserAutenticato` | `DietButton` + Form selezione | Aggiorna `dietPreference` (`String`, lista da `diets.json`, `RNF_S_01`) |
| **Piano IA → Imposta Esclusioni Temporanee** | `POST /meal-plan/exclusions` | `UserAutenticato` | Filtri IA | `AuthProfileControl.setExclusions()` |
| **Lista Spesa → Visualizza Lista Spesa** | `GET /shopping-list` | `UserAutenticato` | `ShoppingListGUI` (`UI_03`) | `ShoppingListControl.getActiveShoppingList()` |
| **Lista Spesa → Aggiungi / Rimuovi Prodotto** | `POST /shopping-list/add`, `/remove`, `/clear` | `UserAutenticato` | `AddProductForm`, icona `×`, `SVUOTA TUTTO` | `ShoppingListControl.addItem()`, `removeItem()` |
| **Lista Spesa → Checkout Acquisti** | `POST /shopping-list/checkout` | `UserAutenticato` | `CheckoutButton`, `CheckoutForm`, `PriceForm` | `ShoppingListControl.checkoutShoppingList()` → `PantryControl` + `EconomicControl` |
| **Dashboard Economica → Grafici e Trend** | `GET /economic` | `UserAutenticato` | `EconomicGUI` (Chart.js) | `EconomicControl.getSpendingTrends()`, `calculateMonthlyAverage()`, `calculateAnnualAverage()` |
| **Dashboard Economica → Aggiungi Spesa** | `POST /economic/add` | `UserAutenticato` | `PriceForm` (spesa manuale) | `EconomicControl.recordExpense(userId, amount, null)` |
| **Profilo → Impostazioni Profilo & Allergeni** | `GET/POST /profile` | `UserAutenticato` | `AuthProfileGUI` | Visualizzazione/Modifica profilo, cambio password, `setExclusions()` |
| **Profilo → Disconnessione (Logout)** | `POST /logout` | `UserAutenticato` | Menu dropdown utente | `AuthProfileControl.logout()` + invalidazione sessione |

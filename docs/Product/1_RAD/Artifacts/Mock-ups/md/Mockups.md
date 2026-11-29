# RAD 3.4.5.2 - UI Design System e Specifiche dei Mockup (`UI_01`, `UI_02`, `UI_03`)

## Contesto per gli Agenti Front-End e QA
- **Documento sorgente:** Requirement Analysis Document (RAD) — Mockup UI (`UI_01_RegistrazioneUser`, `UI_02_HomePage`, `UI_03_ListaSpesa`).
- **Stack UI (`ODD 1.6` & `RNF_U_01`):** **HTML5 + CSS3 + JavaScript + Bootstrap 5** (layout responsive desktop/tablet/mobile) + **Chart.js** per la Dashboard Economica.
- **Scopo del file:** Tradurre i 3 mockup grafici in token CSS concreti, struttura dei componenti, copy di riferimento e collegamenti esatti ai Boundary Object del RAD e agli endpoint del backend.

---

## 1. Design System Condiviso (Theme Tokens — InDispensabile)

Estratto fedelmente dai tre mockup ufficiali: stile organico, eco-friendly, caldo e ad alta leggibilità.

```css
:root {
    /* Brand & Primary Colors */
    --color-forest-dark: #2E5635;       /* Testo logo "Dispensabile", titoli principali, CTA primarie */
    --color-olive-mid: #6E8B5A;         /* Testo "In", bottone CHECKOUT, accenti foglia */
    --color-olive-light: #A5C27D;       /* Onde/decorazioni secondarie */

    /* Surfaces & Backgrounds */
    --bg-cream-page: #F5F2E9;           /* Sfondo principale delle pagine */
    --bg-warm-card: #FDFBF7;            /* Superficie delle card principali e del form */
    --bg-nav-pill: #EFEAD8;             /* Contenitore pill della navbar centrale e badge neutri */
    --border-soft: #DCD6C4;             /* Bordi sottili di card, input e righe lista */

    /* Semantic & Alert Colors */
    --color-accent-red: #B83227;        /* Swoosh logo, badge contatore spesa, icona X elimina, alert scadenza */
    --bg-alert-red-soft: #FBE9E7;       /* Pill "2 in scadenza" */
    --bg-success-mint: #E6F4EA;         /* Pill "+68,50 € salvati", "SUGGERIMENTO PRIORITARIO", "Profilo Base" */
    --text-primary: #243828;            /* Testo principale scuro */
    --text-muted: #6C756E;              /* Sottotitoli e testi descrittivi */

    /* Geometry & Shadows */
    --radius-card: 20px;
    --radius-pill: 999px;
    --radius-input: 12px;
    --shadow-card: 0 8px 24px rgba(46, 86, 53, 0.08);
}
```

### Componenti Globali Condivisi (Tutte le pagine autenticate)
1. **Top Navbar (`<header>` sticky, sfondo `#FDFBF7`):**
    - **Sinistra:** Icona quadrata arrotondata verde scuro con carrello + wordmark **`InDispensabile`** con sottolineatura rossa curva | Pill **`Home`** (con icona casa).
    - **Centro:** Pill bar beige (`--bg-nav-pill`) con i 4 link diretti:
        - `Dispensa` (`/pantry`)
        - `Dashboard` (`/economic`)
        - `Lista Spesa` (`/shopping-list`) con badge rosso circolare indicante il numero di prodotti da acquistare (es. `3`)
        - `Menu Settimanale` (`/meal-plan`)
    - **Destra:**
        - Icona campanella notifiche (con pallino rosso attivo se esistono alimenti con scadenza $\le 24$ ore, `RF_GDP_05`).
        - Dropdown profilo utente (`Mario v` con avatar circolare verde) contenente `Impostazioni Profilo` e `Disconnessione (Logout)`.
2. **Footer (`<footer>`):**
    - Sinistra: `• InDispensabile © 2026`
    - Destra: `Agenda ONU 2030 (Target 12.3) • Cucina Circolare`

---

## 2. `UI_01_RegistrazioneUser` — Schermata Registrazione (`AuthProfileGUI`)

- **Rotta:** `/register` (`UserNonAutenticato`)
- **Boundary Objects RAD:** `SignUpForm`, `SignUpButton`, `AcknowledgmentSignUp`
- **Scenari / Requisiti collegati:** `SC_GPR_01`, `RF_GPR_01`, `RF_GPR_07`, `RNF_F_02` (validazione password), `RNF_C_01` (GDPR).

### Layout e Struttura Componenti
- **Contenitore Split 2 Colonne (Bootstrap `row align-items-center min-vh-100`):** sfondo crema con onde decorative verdi/rosse negli angoli.
    - **Colonna Sinistra (Branding — nascosta o impilata su mobile):**
        - Logo grande con carrello + due foglie verdi, scritta **`InDispensabile`** e arco rosso sottostante.
        - Illustrazione sacchetto della spesa in tela con verdure fresche e pane.
    - **Colonna Destra (Card Form `SignUpForm` — centrata, `--bg-warm-card`, `--radius-card`):**
        - Icona superiore utente con `+` (`--color-forest-dark`).
        - Titolo: **`Registrati`**
        - Sottotitolo: *"Unisciti a InDispensabile per una spesa più semplice!"*
        - **Campi input** (bordi arrotondati con icona a sinistra):
            - `Username` *(nota di allineamento con `SC_GPR_01` e `database.sql`, dove `User.username` è `NOT NULL`)*
            - `Email` (icona busta, tipo `email`, `required`)
            - `Password` (icona lucchetto + toggle visibilità occhio a destra; validazione live/server secondo `RNF_F_02`: $\ge 8$ caratteri, 1 maiuscola, 1 numero, 1 carattere speciale)
            - `Conferma password` (icona lucchetto + toggle visibilità occhio; deve coincidere con `Password`)
        - **Checkbox GDPR:** `Accetto i Termini e Condizioni e la Privacy Policy` (`required`).
        - **Pulsante Primario (`SignUpButton`):** full-width pill verde scuro **`Registrati`** (o `Continua` per aprire lo Step 2 di selezione allergie/intolleranze come da `SC_GPR_01`).
        - **Link secondario consigliato:** *"Hai già un account? Accedi"* → `/login`.

---

## 3. `UI_02_HomePage` — Dashboard Principale (`Home / Dashboard`)

- **Rotta:** `/home` (`UserAutenticato`)
- **Requisiti collegati:** `NP_01_Homepage`, `RF_GDP_05` (alert scadenze), `RF_GIA_03`, `RF_GLS_01`, `RF_GEC_03`, `RNF_U_02` (tooltip interattivo al primo accesso).

### Layout e Struttura Componenti
1. **Top Navbar condivisa.**
2. **Fascia di Benvenuto (Header Dashboard):**
    - **Sinistra:** Icona profilo con ingranaggio e spunta verde + titolo **`Bentornato, {username}!`** + badge pill verde chiaro `Profilo Base`.
    - Testo guida: promemoria per configurare allergeni, intolleranze alimentari e ingredienti sgraditi affinché il motore IA generi un Menu Settimanale su misura dando priorità alle scadenze.
    - **Destra:** Pulsante secondario beige **`Modifica Allergeni & Preferenze`** (con icona filtri → `/profile`).
3. **Banner Prioritario IA (Card full-width con bordo superiore bicolore verde/rosso):**
    - Icona calendario verde scuro a sinistra.
    - Badge pill `SUGGERIMENTO PRIORITARIO`.
    - Titolo: **`Menu Settimanale & Ricette IA`**
    - Testo dinamico: segnala eventuali prodotti vicini alla scadenza (es. *"Hai alimenti vicini alla scadenza (yogurt e uova). Clicca qui per scoprire il piano pasti creato apposta per consumarli oggi ed evitare sprechi!"*).
    - CTA primaria a destra: pulsante pill verde scuro **`Apri il Menu →`** (`/meal-plan`).
4. **Sezione `"SCEGLI COSA GESTIRE"`** *(sottotitolo a destra: `"Un click per entrare direttamente"`)* — Griglia 3 colonne responsive (`row row-cols-1 row-cols-md-3 g-4`):
    - **Card 1 — La Mia Dispensa (`/pantry`):**
        - Icona scatola + pill dinamica rosso tenue **`• {n} in scadenza`** (se $n > 0$).
        - Descrizione: *"Tieni d'occhio i prodotti che hai a casa, aggiorna le giacenze e segna ciò che hai cucinato."*
        - Link footer: **`Gestisci la Dispensa →`**
    - **Card 2 — Dashboard Salva-Euro (`/economic`):**
        - Icona grafico + pill dinamica verde menta **`+{totale} € salvati`** (o riepilogo spesa mensile).
        - Descrizione: *"Analizza quanto hai risparmiato sul cibo, l'indice anti-spreco e il bilancio della spesa."*
        - Link footer: **`Vedi statistiche →`**
    - **Card 3 — Lista della Spesa (`/shopping-list`):**
        - Icona carrello + pill dinamica beige **`{n} da comprare`**.
        - Descrizione: *"I prodotti terminati vengono aggiunti da soli. Spunta ciò che compri e caricalo in un click."*
        - Link footer: **`Apri la lista spesa →`**
5. **Onboarding Tooltip (`RNF_U_02` / `ODG_04`):** Se il flag server-side `firstLoginTourCompleted == false`, avviare il tour guidato Bootstrap sulle 3 card e sul banner IA.
6. **Footer condiviso.**

---

## 4. `UI_03_ListaSpesa` — Schermata Lista della Spesa (`ShoppingListGUI`)

- **Rotta:** `/shopping-list` (`UserAutenticato`)
- **Boundary Objects RAD:** `ShoppingListButton`, `AddProductForm`, `AcknowledgmentAdd`, `CheckoutButton`, `CheckoutForm`, `PriceForm`, `AcknowledgmentCheckout`.
- **Scenari / Requisiti collegati:** `UC_GLS_04`, `UC_GLS_05`, `UC_GLS_06`, `RF_GLS_01`–`05`, `SC_GLS_08`, `SC_GLS_09`, `SC_GLS_10`, `AD_GLS_01`.

### Layout e Struttura Componenti
1. **Top Navbar condivisa** (voce `Lista Spesa` evidenziata con badge contatore aggiornato in tempo reale).
2. **Griglia Principale 2 Colonne (Bootstrap `col-lg-8` + `col-lg-4`, impilate su mobile):**
    - **Colonna Sinistra — Card Principale `"LISTA DELLA SPESA"`:**
        - Titolo centrato uppercase verde scuro: **`LISTA DELLA SPESA`**
        - Sottotitolo: *"Segna come acquistati i prodotti che hai preso"*
        - Divisore orizzontale.
        - **Stato Lista Vuota (`ListSize == 0`, da `UC_GLS_04` / `AD_GLS_01`):** Mostra l'avviso **`"La tua lista è vuota."`** mantenendo attivo il pulsante `+ Aggiungi prodotto`.
        - **Elenco Righe Prodotto (`ShoppingListItem`):** ciascuna riga arrotondata contiene:
            - Checkbox a sinistra (`isBought` toggle per selezionare i prodotti presi per il checkout).
            - Nome prodotto (es. `Petto di pollo`, `Pistacchi sgusciati`) e quantità/unità se presenti.
            - Icona **`×`** rossa a destra per la rimozione singola con modale di conferma (`RF_GLS_04`, `UC_GLS_04`, `SC_GLS_10`).
        - **Pulsante Aggiunta:** full-width outlined **`+ Aggiungi prodotto`** (apre il form/modale `AddProductForm`, `UC_GLS_05`).
        - **Pulsante Uscita:** full-width outlined **`Esci dalla lista`** con icona uscita (ritorna a `/home`, coerente con `AD_GLS_01`).
    - **Colonna Destra — Card Azioni Rapide (flex column `justify-content-between`):**
        - In alto: pulsante full-width outlined **`SVUOTA TUTTO`** (richiede modale di conferma prima di svuotare la lista attiva).
        - In basso: pulsante full-width solido verde oliva (`--color-olive-mid`) **`CHECKOUT`** (`CheckoutButton`):
            - Disabilitato (o mostra `"La tua lista della spesa è vuota"`) se nessun prodotto è selezionato / lista vuota.
            - Al clic apre in sequenza:
                1. Modale **`CheckoutForm`** (`loop [per ogni prodotto]` per inserire quantità acquistata e nuova data di scadenza valida $\ge$ oggi).
                2. Modale **`PriceForm`** (per inserire l'importo totale speso in `€`).
                3. Toast/Modale **`AcknowledgmentCheckout`** con messaggio `"Prodotti trasferiti con successo nella tua dispensa!"` (`SC_GLS_08`).
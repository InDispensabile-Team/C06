# 6.3 — System Testing

Ambiente: Apache Tomcat 10.1 via `./mvnw package cargo:run` (`http://localhost:8080/indispensabile/`), H2 in modalità MySQL con seed.

> **Stato:** le colonne *Esito manuale* e le checklist di accettazione sono **da compilare** durante la sessione di test di sistema:
> non sono stati inventati esiti. La colonna *Evidenza automatica* riporta i test reali che coprono lo scenario (tutti PASSED nell'ultima `verify`).

## 1. Scenari funzionali (RAD, [`scenari.md`](../../Product/1_RAD/Artifacts/Scenari/md/scenari.md))

| ID | Scenario | Sottosistema | Evidenza automatica | Esito manuale |
| :--- | :--- | :--- | :--- | :---: |
| SC_GPR_01 | Registrazione User | Auth/Profilo | `AuthToPantryIT` | ☐ |
| SC_GDP_02 | Modifica manuale dispensa | Dispensa | `PantryControlTest`, `AuthToPantryIT` | ☐ |
| SC_GDP_03 | Aggiunta manuale dispensa | Dispensa | `MonitoraggioDispensaCPTest`, `AuthToPantryIT` | ☐ |
| SC_GIA_04 | Selezione stile alimentare | Piano IA | `AuthProfileControlTest`, `AuthToPantryIT` | ☐ |
| SC_GIA_05 | Esclusioni temporanee | Piano IA | `AuthProfileControlTest`, `AuthToPantryIT` | ☐ |
| SC_GIA_06 | Generazione piano alimentare | Piano IA | `GenerazionePianoAlimentareCPTest`, `MealPlanAndConsumptionIT` | ☐ |
| SC_GIA_07 | Registrazione consumo pasto | Piano IA | `RegistrazioneConsumoPastoCPTest`, `MealPlanAndConsumptionIT` | ☐ |
| SC_GLS_08 | Checkout lista spesa | Lista Spesa | `CheckoutListaSpesaCPTest`, `CheckoutAndEconomicIT` | ☐ |
| SC_GLS_09 | Aggiunta prodotto lista spesa | Lista Spesa | `AggiuntaProdottoListaSpesaCPTest`, `CheckoutAndEconomicIT` | ☐ |
| SC_GLS_10 | Rimozione prodotto lista spesa | Lista Spesa | `ConsultazioneListaSpesaCPTest`, `CheckoutAndEconomicIT` | ☐ |
| SC_GEC_11 | Tracciamento economico spesa | Economico | `EconomicControlTest`, `CheckoutAndEconomicIT` | ☐ |
| SC_GEC_12 | Calcolo media mensile | Economico | `EconomicControlTest`, `CheckoutAndEconomicIT` | ☐ |

## 2. Performance Testing (RNF_P_01)
Requisito: piano settimanale mostrato entro **< 30 s**.
- Evidenza automatica: `TC_GIA_GPA_04` (AI lenta ≥ 30s → interruzione senza salvataggio) e `MealPlanAndConsumptionIT` (generazione < 30s, 14 pasti) — PASSED.
- Misura manuale su Tomcat con motore Gemini e con fallback locale: tempo rilevato ______ s ☐

## 3. Installation Testing
Verifica da clone pulito, senza installare Maven né Tomcat (Maven Wrapper + Cargo):

| Piattaforma | Comando | Esito |
| :--- | :--- | :---: |
| macOS / Linux (JDK 17) | `./mvnw package cargo:run` | ☐ |
| Windows (JDK 17) | `.\mvnw.cmd package cargo:run` | ☐ |

Su macOS esiste anche una build verificata (`./mvnw -B verify`, JDK 17, BUILD SUCCESS).

## 4. Acceptance Testing
Checklist di accettazione a cura dei PM **Michele Cillo** e **Salvatore De Feo**:
- ☐ Tutti i 12 scenari della sezione 1 eseguibili da browser
- ☐ Guest limitato a `/login`, `/register`, `/recover-password`, `/reset-password`, `/error`
- ☐ Lockout dopo 3 login errati (15 minuti)
- ☐ Piano settimanale < 30 s, nessun allergene dell'utente nei piatti
- ☐ Consumo pasto aggiorna dispensa e lista spesa (ordine Observer)
- ☐ Checkout atomico e Dashboard Salva-Euro coerente
- ☐ Firma PM: Michele Cillo ______ · Salvatore De Feo ______

## 5. Pilot Testing — escluso
Il **Pilot Testing non è previsto** dal Test Plan del progetto e non viene eseguito (nessun test con utenti reali in ambiente di produzione).

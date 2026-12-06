# Vincoli di Sicurezza, Privacy e Integrità ACID (ODG_01, ODG_02, ODG_06)

## 1. Integrità Transazionale ACID (`ODG_01` / `RNF_R_01` / `RNF_R_02`)
Ogni operazione multi-tabella deve essere eseguita in una singola transazione JDBC atomica:
- `conn.setAutoCommit(false);`
- `try { ... conn.commit(); } catch (SQLException e) { conn.rollback(); throw new DataAccessException(...); } finally { conn.setAutoCommit(true); }`
- **Operazioni obbligatoriamente transazionali:**
  1. Registrazione utente (`SC_GPR_01`: `user` + `balance` iniziale a 0.00 + `allergen`).
  2. Consumo pasto (`UC_GIA_02` / `RF_GIA_04`: update `meal.is_consumed`, update/delete `pantry_item`, eventuale insert in `shopping_list_item` via `RF_GDP_09`).
  3. Checkout lista spesa (`UC_GLS_06` / `RF_GLS_05`: update `shopping_list.status = 'COMPLETED'`, insert/update `pantry_item`, insert `expense_record`, update `balance.total_spent`).
  4. Salvataggio piano settimanale (`UC_GIA_01` / `RF_GIA_03`: `weekly_menu` + 14 `meal` + `recipe_ingredient` + `weekly_menu_pantry`).
- In caso di errore di connessione DB, preservare la sessione HTTP e restituire un messaggio comprensibile (es. `"Errore di aggiornamento dispensa: riprovare"`).

## 2. Sicurezza Database & Prevenzione SQL Injection (`ODG_02` / `RNF_C_02`)
- **DIVIETO ASSOLUTO** di concatenare stringhe nelle query SQL (`Statement` è vietato).
- Usare **sempre** `PreparedStatement` con parametri `?` e `try-with-resources` su `Connection`, `PreparedStatement` e `ResultSet`.
- Ogni query sui dati utente deve filtrare esplicitamente per `user_id` proveniente dalla sessione HTTP (mai fidarsi di uno `user_id` passato dal client nei parametri del form).

## 3. Autenticazione, Password & GDPR (`ODG_02` / `ODG_06` / `RNF_F_01` / `RNF_F_02` / `RNF_C_01`)
- **Complessità Password (`PasswordValidator`):** minimo 8 caratteri, almeno 1 maiuscola (`[A-Z]`), almeno 1 numero (`[0-9]`), almeno 1 carattere speciale (`[^a-zA-Z0-9]`). Se fallisce, indicare chiaramente le regole violate.
- **Hashing Password:** usare **jBCrypt** (`BCrypt.hashpw(plain, BCrypt.gensalt(12))` e `BCrypt.checkpw(...)`). Mai salvare o loggare password in chiaro.
- **Protezione Brute Force:** dopo **3 tentativi di login errati** (`failed_login_attempts >= 3`), impostare `lockout_until = NOW + 15 minuti` e bloccare l'accesso finché il timestamp non è scaduto. Al login riuscito, azzerare `failed_login_attempts` e `lockout_until`.
- **RBAC (`AuthFilter`):** `UserNonAutenticato` può raggiungere solo `/login`, `/register`, `/recover-password`, `/reset-password`, `/error` e asset statici (`/assets/*`). Ogni altra rotta richiede sessione autenticata valida.

## 4. Sicurezza Repository Pubblico (GitGuardian & Snyk)
- **MAI** hardcodare API key, password DB o chiavi AES nel codice Java o nei file test.
- Leggere configurazioni sensibili da `config.properties` (escluso da Git) o variabili d'ambiente; nei test usare valori fittizi palesemente innocui (es. `"test-dummy-value"`).
- Non aggiungere nuove dipendenze in `pom.xml` senza approvazione dei PM (controllo Snyk).

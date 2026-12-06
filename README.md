<div align="center">

# 🥘 InDispensabile

**La dispensa digitale che cucina contro lo spreco.**
Pianificazione alimentare con IA, lista della spesa automatica e dashboard economica "Salva-Euro" — Gruppo **C06**.

![Java 17](https://img.shields.io/badge/Java-17-ED8B00?logo=openjdk&logoColor=white)
![Apache Tomcat 10.1](https://img.shields.io/badge/Apache%20Tomcat-10.1-F8DC75?logo=apachetomcat&logoColor=black)
![Maven](https://img.shields.io/badge/Maven-Wrapper-C71A36?logo=apachemaven&logoColor=white)
![JUnit 5](https://img.shields.io/badge/JUnit-5-25A162?logo=junit5&logoColor=white)
![Mockito](https://img.shields.io/badge/Mockito-5-78A641)
![H2 Database](https://img.shields.io/badge/H2-MySQL%20mode-1021FF)
![JaCoCo](https://img.shields.io/badge/JaCoCo-coverage-C21325)
![SonarQube Cloud](https://img.shields.io/badge/SonarQube-Cloud-4E9BCD?logo=sonarqubecloud&logoColor=white)
![GitHub Actions](https://img.shields.io/badge/GitHub%20Actions-CI-2088FF?logo=githubactions&logoColor=white)
![GitGuardian](https://img.shields.io/badge/GitGuardian-protected-003742?logo=gitguardian&logoColor=white)

</div>

---

## 💡 Perché InDispensabile
Ogni anno in casa si butta cibo ancora buono. InDispensabile tiene traccia di ciò che hai, **dà priorità agli alimenti in scadenza**, genera un menu settimanale che **rispetta le tue allergie** e riempie da solo la lista della spesa: il tutto con un bilancio chiaro di quanto risparmi (Agenda ONU 2030, Target 12.3).

## ✨ Funzionalità principali
| Area | Cosa fa |
| :--- | :--- |
| 🧑 **Profilo & Allergeni** | Registrazione, allergeni, intolleranze, ingredienti sgraditi, stile alimentare da `diets.json`, recupero password |
| 📦 **Dispensa & Scadenze** | Inserimento con catalogo alimenti, giacenze, notifiche di scadenza |
| 🤖 **Piano Alimentare IA** | Menu settimanale (14 pasti) con **Gemini** e **fallback locale offline** (`DefaultAIEngine`); validazione anti-allergeni con retry, timeout < 30 s |
| 🛒 **Lista della Spesa & Checkout** | Voci aggiunte automaticamente a fine scorta, aggiunta manuale, **checkout ACID** che aggiorna dispensa, spese e bilancio |
| 📊 **Dashboard Economica** | Spese, risparmi e media mensile con **Chart.js** |

## 🏗️ Architettura & Design Pattern
Architettura **3-Tier MVC** su Jakarta Servlet (Tomcat 10.1):

```
presentation  (Servlet Jakarta + AuthFilter RBAC + JSP/Bootstrap 5)
     │
logic         (5 Controller · AIPlanningFacade · AIEngine · Subject/Observer · Validatori)
     │
persistence   (DBConnection + InDispensabileDAO)  →  H2 (MySQL mode) / MySQL 8 InnoDB
model         (11 Entity + 6 Enum pure)
```

- **MVC** con separazione netta dei livelli (zero SQL nelle Servlet, zero `jakarta.servlet` nei Controller).
- **Facade** — `AIPlanningFacade` orchestra profilo, dispensa, motore IA e DAO (asincrono, retry se compaiono allergeni).
- **Observer** — `MealPlanControl` è un `Subject`: il consumo di un pasto notifica prima `PantryControl` (scala le dosi) poi `ShoppingListControl` (aggiunge gli esauriti).
- **DAO** — `InDispensabileDAO` è l'unico punto di accesso al database.
- **Transazioni ACID** — registrazione, consumo pasto, checkout e salvataggio piano sono atomici (commit/rollback JDBC).
- **Sicurezza** — password con **BCrypt** (cost 12) e complessità imposta, **lockout** di 15 minuti dopo 3 login errati, solo **`PreparedStatement`**, **escape XSS** in output, RBAC con `AuthFilter`.

## 🚀 Avvio Rapido
Servono solo un **JDK 17** (Maven e Tomcat sono forniti da Maven Wrapper e Cargo).

```bash
git clone https://github.com/InDispensabile-Team/C06.git
cd C06
cp src/main/resources/config.properties.example src/main/resources/config.properties   # Windows: Copy-Item ...
```

| Sistema | Avvio (porta 8080) |
| :--- | :--- |
| 🍎 macOS / Linux | `./mvnw package cargo:run` |
| 🪟 Windows | `.\mvnw.cmd package cargo:run` |

Poi apri 👉 **<http://localhost:8080/indispensabile/>**

> **Opzionale — alias locale:** aggiungi `127.0.0.1 indispensabile.local` a `/etc/hosts` (Windows: `C:\Windows\System32\drivers\etc\hosts`) e usa
> <http://indispensabile.local:8080/indispensabile/>.

> **Nota macOS:** usa JDK 17 (`export JAVA_HOME=$(/usr/libexec/java_home -v 17)`): JaCoCo 0.8.12 non supporta JDK più recenti.

### 🤖 Gemini (facoltativo)
Senza chiave l'app usa il motore locale offline. Per Gemini esporta la chiave **solo nel tuo terminale** (mai nei file del repo):
`export GEMINI_API_KEY="la-tua-chiave"` (PowerShell: `$env:GEMINI_API_KEY = "la-tua-chiave"`). `GEMINI_MODEL` cambia il modello (default `gemini-3.5-flash-lite`). In caso di errore o timeout l'app ricade automaticamente sul motore locale.

## 🧪 Piramide del Testing & Quality Assurance
Ultima esecuzione di `./mvnw -B verify` (JDK 17): **BUILD SUCCESS — 0 failure, 0 error**.

| Livello | Cosa | Esecuzioni | Report |
| :--- | :--- | :---: | :--- |
| **6.3 System** | 12 scenari RAD su Tomcat 10.1, performance, installazione, accettazione | manuale | [📄 6.3 System Testing](docs/testing/6.3-system-testing/REPORT.md) |
| **6.2 Integration & Regression** | 3 suite `*IT` (Failsafe) + DAO/schema su H2 (MySQL mode), rollback ACID, catena Observer, anti-SQLi; CI a ogni push/PR | **37** Failsafe · 86 Surefire (H2) | [📄 6.2 Integration & Regression](docs/testing/6.2-integration-regression/REPORT.md) |
| **6.1 Unit & Category Partition** | Unit con Mockito + 6 suite Category Partition (36 TC della `C06_TCS`, 48 esecuzioni) | **791** Surefire in totale (di cui 48 CP) | [📄 6.1 Unit & Category Partition](docs/testing/6.1-unit-category-partition/REPORT.md) |

- **Surefire:** 791 test · **Failsafe:** 37 test · **828 totali**, tutti verdi.
- **Coverage JaCoCo:** 94,0% istruzioni · 86,6% branch · 93,8% linee (`target/site/jacoco/index.html`).
- **CI:** GitHub Actions esegue `./mvnw -B verify` ad ogni push su `main`/`develop` e ad ogni PR, seguita da SonarQube Cloud.
- Mappa cartelle test ↔ Test Plan: [`src/test/README.md`](src/test/README.md).
- Report finali: [📄 Report Onda 2](docs/reports/ONDA_2_REPORT.md) · [📄 Report Qualità, Coverage e Sicurezza](docs/reports/QA_AND_SECURITY_REPORT.md).

## 👥 Team C06
| Ruolo | Nome |
| :--- | :--- |
| Project Manager | Michele Cillo |
| Project Manager | Salvatore De Feo |
| Developer | Mattia Della Sala |
| Developer | Walter Della Sala |
| Developer | Mario Ionel |
| Developer | Massimo Korovskyy |
| Developer | Francesco Maione |
| Developer | Massimo Merola |

## 🔐 Workflow & Sicurezza
- `main` è protetto: merge solo via Pull Request con check verdi (GitHub Actions, SonarQube Cloud, GitGuardian, Snyk).
- Repository pubblico: **mai** committare `config.properties`, `.env`, password o API key.
- Specifiche (RAD, SDD, ODD): `docs/Product/` · Governance agenti Claude Code: `CLAUDE.md`, `.claude/`.

# InDispensabile (Gruppo C06)

WebApp 3-Tier MVC per la gestione della dispensa digitale, pianificazione settimanale tramite IA anti-spreco, lista della spesa automatica e dashboard economica ("Salva-Euro").

## Stack Tecnico
- **Java 17 (LTS)** + **Maven Wrapper** (`./mvnw` su Mac/Linux, `.\mvnw.cmd` su Windows — *non serve installare Maven*)
- **Apache Tomcat 10.1** (`jakarta.servlet.*`) avviabile via Cargo plugin (*non serve installare Tomcat*)
- **Database Dual-Mode:** **H2 in modalità MySQL** in locale (*zero installazione, file salvato in `data/`*) + **MySQL 8 InnoDB** (`database/database.sql`) per demo/produzione
- **Front-End:** HTML5, CSS3, JavaScript, Bootstrap 5, Chart.js
- **Testing & Quality:** JUnit 5 (Category Partition), Mockito 5, JaCoCo, SonarQube Cloud, GitGuardian, Snyk

---

## Avvio Rapido per Sviluppatori (VS Code / IntelliJ)

### Prerequisiti minimi (unici 2 da installare)
1. **JDK 17 (LTS)** (es. Eclipse Temurin 17)
2. **Estensioni VS Code:**
   - *Extension Pack for Java*
   - *SonarQube for IDE* (controllo in tempo reale di `camelCase`, bug e code smell)
   - *Claude Code* (usa la piramide in `CLAUDE.md` e `.claude/`)

### Setup Locale (3 comandi)
1. Clona il repo e posizionati su `develop`:
   ```bash
   git clone [https://github.com/InDispensabile-Team/C06.git](https://github.com/InDispensabile-Team/C06.git)
   cd C06
   git checkout develop

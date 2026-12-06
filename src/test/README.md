# Mappa dei test: `src/test/java/` ↔ Test Plan (6.1, 6.2, 6.3)

> Le classi Java **non sono state spostate né rinominate**: la struttura per package preserva la visibilità
> `package-private` verso le classi sotto test, la discovery di Surefire/Failsafe e la configurazione JaCoCo.
> I livelli del Test Plan sono quindi una *vista logica* sopra la struttura fisica qui sotto.

| Cartella in `src/test/java/indispensabile/` | Contenuto | Runner | Livello Test Plan | Report |
| :--- | :--- | :---: | :---: | :--- |
| `testCategoryPartition/` | 6 suite Category Partition (36 TC della `C06_TCS`, 48 esecuzioni) | Surefire | **6.1** | [6.1 REPORT](../../docs/testing/6.1-unit-category-partition/REPORT.md) |
| `logic/` (`*ControlTest`, `*AIEngineTest`, `AIPlanningFacade*Test`, `ObserverContextTest`, `ControlSkeletonsTest`) | Unit test con Mockito su Controller, Facade, Observer, AIEngine | Surefire | **6.1** | [6.1 REPORT](../../docs/testing/6.1-unit-category-partition/REPORT.md) |
| `logic/validator/`, `logic/exception/`, `model/` | Validatori, eccezioni di dominio, Entity/Enum | Surefire | **6.1** | [6.1 REPORT](../../docs/testing/6.1-unit-category-partition/REPORT.md) |
| `presentation/` | Servlet e `AuthFilter` con mock Jakarta | Surefire | **6.1** | [6.1 REPORT](../../docs/testing/6.1-unit-category-partition/REPORT.md) |
| `persistence/` (+ `H2TestSupport`) | DAO e schema su H2 in modalità MySQL (`schema.sql` + `seed.sql`) | Surefire | **6.2** | [6.2 REPORT](../../docs/testing/6.2-integration-regression/REPORT.md) |
| `logic/MealPlanControlTransactionIntegrationTest` | Rollback ACID del consumo pasto su H2 | Surefire | **6.2** | [6.2 REPORT](../../docs/testing/6.2-integration-regression/REPORT.md) |
| `integration/` (`*IT.java`) | 3 flussi trasversali con componenti reali | **Failsafe** | **6.2** | [6.2 REPORT](../../docs/testing/6.2-integration-regression/REPORT.md) |
| *(nessuna classe JUnit: esecuzione su Tomcat 10.1)* | 12 scenari RAD, performance, installazione, accettazione | manuale + evidenze automatiche | **6.3** | [6.3 REPORT](../../docs/testing/6.3-system-testing/REPORT.md) |

## Comandi
```bash
./mvnw test      # Surefire (6.1 + test H2 di 6.2) + JaCoCo
./mvnw -B verify # Surefire + Failsafe (*IT) + JaCoCo: comando eseguito dalla CI
```
Su macOS usare un **JDK 17** (`JAVA_HOME=$(/usr/libexec/java_home -v 17)`): JaCoCo 0.8.12 non strumenta JDK più recenti.

I report Category Partition in `testCategoryPartition/reports/CP_Report_*.md` sono generati automaticamente a ogni esecuzione.

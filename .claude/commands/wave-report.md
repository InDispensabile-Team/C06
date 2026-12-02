Genera il **Wave Delivery Report (massimo 1 pagina, stile Sprint Review)** per l'Onda indicata in `$ARGUMENTS` (es. `0`, `1`, `2`) e salvalo in:
`docs/Management/4_Monitoring/wave_$ARGUMENTS_report.md` (NON sovrascrivere i report delle onde precedenti; se il file esiste già, chiedi conferma o crea una revisione `_v2`).

## Fonti oggettive da raccogliere prima di scrivere
1. **Chi ha fatto cosa (Git):** esegui `git log --stat -n 30 --pretty=format:"%h | %ad | %an | %s" --date=short` e `git shortlog -sn --no-merges` (filtrando sull'intervallo dell'Onda corrente rispetto all'onda precedente o agli ultimi merge su `develop`).
2. **Qualità & Coverage (JaCoCo):** leggi il file più recente in `testCategoryPartition/jacoco_history/` (oppure `target/site/jacoco/jacoco.csv`) e calcola Instruction Coverage % e Branch Coverage % totali.
3. **Test Category Partition:** controlla se esiste un report recente in `testCategoryPartition/reports/CP_Report_*.md` e riporta il conteggio `PASSED / FAILED` per `UC_*`.

## Formato VINCOLANTE (massimo 1 pagina stampabile, asciutto e leggibile dai docenti)
Il file Markdown deve contenere esattamente queste 4 sezioni sintetiche:

1. **Intestazione sintetica:** Onda `#`, Data, Branch di integrazione (`develop`), Stato generale (`COMPLETATA` / `IN CORSO` / `BLOCCATA`), PM revisori (`MC`, `SDF`).
2. **Tabella "Cosa è stato fatto e da chi":**
   `| Autore | Modulo / Branch | Attività completate & Requisiti (UC/RF) | Commit / PR |`
   *(Una riga per persona/modulo, elenco concreto dei deliverable principali, niente chiacchiere).*
3. **Cruscotto Metriche (tabella compatta 1 riga):**
   Test JUnit totali (verdi/falliti) | Test Category Partition (`TC_*`) | JaCoCo Instruction % | JaCoCo Branch % | Sicurezza (GitGuardian/Snyk/SonarQube).
4. **Criticità e Focus Onda Successiva:** massimo 3 punti elenco brevi con eventuali blocchi emersi e obiettivo operativo dell'onda seguente.

Alla fine mostra a schermo il percorso del file creato e un riepilogo di 3 righe.

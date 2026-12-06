# Contesto Locale — Persistence Layer (`indispensabile.persistence`)
- Fonte di verità: `docs/Product/3_ODD/Artifacts/ClassDiagram/PersistenceLayer/**/*.md` e `src/main/resources/schema.sql`.
- Classi principali: `DBConnection` (gestisce H2 locale di default e MySQL 8 opzionale tramite `config.properties`) e `InDispensabileDAO`.
- Usare esclusivamente `PreparedStatement` con `?` e `try-with-resources`.
- Mappare qui `snake_case` SQL ↔ `camelCase` Java (tabella `user` sempre racchiusa tra backtick `` `user` `` per compatibilità H2/MySQL).
- Le transazioni multi-tabella devono accettare o aprire una singola `Connection` con `autoCommit = false` e fare `rollback()` in caso di `SQLException`.

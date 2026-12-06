# Contesto Locale — Presentation Views (`src/main/webapp`)
- Fonte di verità: `docs/Product/3_ODD/Artifacts/ClassDiagram/LogicLayer/**/*.md`, `docs/Product/3_ODD/Artifacts/DesignPattern/Facade/md/Facade.md`, `docs/Product/3_ODD/Artifacts/DesignPattern/Observer/md/Observer.md` e `docs/Product/3_ODD/Artifacts/ObjectDesignGoals_TradeOffs/md/ObjectDesignGoals_TradeOffs.md`.
- Stack UI: HTML5, CSS3, JavaScript vanilla, Bootstrap 5 (responsive, `RNF_U_01`), Chart.js per la dashboard economica (`SC_GEC_12`).
- Rispettare la palette dei mockup (`UI_01`–`UI_03`): verde foresta primario, verde oliva secondario, sfondo crema chiaro, rosso terracotta per eliminazioni/scadenze urgenti.
- Implementare il tooltip guidato al primo accesso (`RNF_U_02`, completabile < 3 minuti) usando il flag `onboarding_completed` dell'utente.
- Nessuna query SQL o logica di business nei file JSP. Effettuare sempre escape dell'output per prevenire XSS.

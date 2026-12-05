package indispensabile.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import indispensabile.logic.AuthProfileControl;
import indispensabile.logic.CheckoutItem;
import indispensabile.logic.EconomicControl;
import indispensabile.logic.PantryControl;
import indispensabile.logic.ShoppingListControl;
import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.ExpenseRecord;
import indispensabile.model.ShoppingList;
import indispensabile.model.ShoppingListItem;
import indispensabile.model.User;
import indispensabile.persistence.DBConnection;
import indispensabile.persistence.InDispensabileDAO;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Integration test (Test Plan 6.2, flusso trasversale GLS -> GDP -> GEC) su H2 in-memory reale
 * (schema.sql + seed.sql) con DBConnection, InDispensabileDAO, AuthProfileControl, PantryControl,
 * ShoppingListControl ed EconomicControl REALI (nessun mock). Clock fisso: 2026-10-01T10:00:00Z per il
 * checkout (SC_GLS_08), 2026-12-15T10:00:00Z per l'analisi economica (SC_GEC_12, mese target Dicembre).
 * Ogni test usa un database in-memory dedicato (nome univoco, stessi parametri dell'URL di test standard).
 *
 * <p>Categorie e scelte:
 * <ul>
 *   <li>Nome prodotto manuale (SC_GLS_09, RNF_C_02): {alimento gia' in anagrafica (es. Pistacchi sgusciati),
 *       payload SQL injection DROP TABLE, payload tautologia con quantita' > 0, quantita' = 0}; il "nuovo
 *       alimento" e' coperto dai payload di injection, che creano una nuova riga in anagrafica.</li>
 *   <li>Rimozione (SC_GLS_10): {voce presente in lista attiva, voce gia' rimossa/inesistente}.</li>
 *   <li>Checkout (SC_GLS_08): dispensa {elemento assente, stesso food e stessa scadenza (incremento)};
 *       errore SQL {assente, INSERT expense_record (dopo lista e dispensa), UPDATE balance (dopo expense_record)}.</li>
 *   <li>Analisi economica (SC_GEC_11/12): mese spesa {prima della finestra, primo mese della finestra,
 *       intermedio, mese corrente}; filtro {6 mesi, ultimo mese}.</li>
 * </ul>
 * Boundary: finestra di 6 mesi = [Lug 2026, Dic 2026] con Clock a Dic 2026 (30/06 escluso, 01/07 incluso,
 * 31/12 incluso); importo totale checkout 20.00; quantita' acquistata 400.
 */
class CheckoutAndEconomicIT {

    private static final String PWD = "Test-Dummy-1!";
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-10-01T10:00:00Z"), ZoneOffset.UTC);
    private static final Clock DEC_CLOCK = Clock.fixed(Instant.parse("2026-12-15T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate EXPIRY = LocalDate.of(2026, 10, 28);
    private static final double DELTA = 0.0001;
    private static final String FAULT = "chk_it_force_fail";
    private static final String FAULT_BALANCE = "chk_it_balance_fail";

    private DBConnection db;
    private InDispensabileDAO dao;
    private AuthProfileControl auth;
    private PantryControl pantry;
    private ShoppingListControl shopping;
    private EconomicControl economic;
    private int counter;
    private final List<String> injectedFaults = new ArrayList<>();

    @BeforeEach
    void setUp() {
        String url = "jdbc:h2:mem:it" + UUID.randomUUID().toString().replace("-", "")
                + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1";
        db = new DBConnection(url, "sa", "");
        dao = new InDispensabileDAO(db);
        auth = new AuthProfileControl(dao, CLOCK);
        pantry = new PantryControl(dao, CLOCK);
        shopping = new ShoppingListControl(dao, CLOCK);
        economic = new EconomicControl(dao, CLOCK);
        injectedFaults.clear();
    }

    /**
     * Rimuove sempre i guasti ancora iniettati e chiude il database in-memory del test (SHUTDOWN):
     * l'URL e' univoco per test, quindi la cache di inizializzazione di DBConnection non viene mai riusata.
     */
    @AfterEach
    void tearDown() throws SQLException {
        try {
            removeFaults();
        } finally {
            exec("SHUTDOWN");
        }
    }

    private void injectFault(String table, String name, String checkExpr) throws SQLException {
        exec("ALTER TABLE " + table + " ADD CONSTRAINT " + name + " CHECK (" + checkExpr + ")");
        injectedFaults.add("ALTER TABLE " + table + " DROP CONSTRAINT " + name);
    }

    private void removeFaults() throws SQLException {
        for (String drop : injectedFaults) {
            exec(drop);
        }
        injectedFaults.clear();
    }

    // ---------- helper ----------

    private int newUser() {
        User u = auth.registerUser("tester", "u" + (++counter) + "@example.test", PWD, List.of());
        return u.getId();
    }

    private int foodId(String name) {
        return dao.findFoodByName(name).orElseThrow(() -> new AssertionError("alimento mancante: " + name)).getId();
    }

    private Set<String> listNames(int uid) {
        return shopping.getActiveShoppingListItems(uid).stream()
                .map(i -> dao.findFoodById(i.getFoodId()).orElseThrow().getName())
                .collect(Collectors.toSet());
    }

    private long count(String sql, Object... params) throws SQLException {
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private double scalarDouble(String sql, Object... params) throws SQLException {
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                return rs.getDouble(1);
            }
        }
    }

    private void exec(String sql) throws SQLException {
        try (Connection c = db.getConnection(); Statement st = c.createStatement()) {
            st.execute(sql);
        }
    }

    private double balance(int uid) {
        return dao.findBalanceByUser(uid).orElseThrow().getTotalSpent();
    }

    private double pantryQty(int uid, int foodId) throws SQLException {
        return scalarDouble("SELECT COALESCE(SUM(quantity), 0) FROM pantry_item WHERE user_id = ? AND food_id = ?",
                uid, foodId);
    }

    /** Lista attiva con la sola voce "Petto di pollo" (precondizione SC_GLS_08). */
    private ShoppingList listWithChicken(int uid) {
        ShoppingList list = shopping.getActiveShoppingList(uid);
        shopping.addItem(uid, "Petto di pollo", 400.0);
        return list;
    }

    // ---------- 1. Aggiunta / rimozione manuale (SC_GLS_09, SC_GLS_10, RNF_C_02) ----------

    @Test
    @DisplayName("SC_GLS_09: aggiunta manuale persistita nella lista attiva")
    void manualAddPersistsItemsInActiveList() throws Exception {
        int uid = newUser();
        ShoppingList list = shopping.getActiveShoppingList(uid);
        for (String name : List.of("Latte", "Pane Integrale", "Pasta", "Petto di pollo", "Pomodori")) {
            shopping.addItem(uid, name, 1.0);
        }
        assertEquals(5, shopping.getActiveShoppingListItems(uid).size());
        assertNull(shopping.getListMessage(uid));

        ShoppingListItem added = shopping.addItem(uid, "Pistacchi sgusciati", 200.0);

        assertTrue(added.getId() > 0);
        assertEquals(6, count("SELECT COUNT(*) FROM shopping_list_item WHERE shopping_list_id = ?", list.getId()));
        Set<String> names = listNames(uid);
        assertEquals(6, names.size());
        assertTrue(names.contains("Pistacchi sgusciati"));
        assertEquals(1, count("SELECT COUNT(*) FROM shopping_list_item i JOIN food f ON f.id = i.food_id "
                + "WHERE i.shopping_list_id = ? AND f.name = 'Pistacchi sgusciati' AND i.quantity_to_buy = 200 "
                + "AND i.is_bought = FALSE", list.getId()));
        // lista unica ACTIVE
        assertEquals(1, count("SELECT COUNT(*) FROM shopping_list WHERE user_id = ? AND status = 'ACTIVE'", uid));
    }

    @Test
    @DisplayName("RNF_C_02: payload SQL injection salvati come dati, schema e dati di altri utenti intatti")
    void manualAddSqlInjectionPayloadIsStoredAsDataAndSchemaStaysIntact() throws Exception {
        int uid = newUser();
        ShoppingList list = shopping.getActiveShoppingList(uid);
        shopping.addItem(uid, "Pasta", 1.0);
        int other = newUser();
        ShoppingList otherList = shopping.getActiveShoppingList(other);
        shopping.addItem(other, "Latte", 1.0);
        long otherItemsBefore = count("SELECT COUNT(*) FROM shopping_list_item WHERE shopping_list_id = ?",
                otherList.getId());
        long otherListsBefore = count("SELECT COUNT(*) FROM shopping_list WHERE user_id = ?", other);
        long foodsBefore = count("SELECT COUNT(*) FROM food");
        String dropPayload = "x'); DROP TABLE shopping_list_item; --";
        String tautology = "' OR '1'='1";

        shopping.addItem(uid, dropPayload, 2.0);
        shopping.addItem(uid, tautology, 3.0);

        // tabelle intatte e interrogabili, voce precedente ancora presente, payload salvati come dati
        assertEquals(3, count("SELECT COUNT(*) FROM shopping_list_item WHERE shopping_list_id = ?", list.getId()));
        assertEquals(foodsBefore + 2, count("SELECT COUNT(*) FROM food"));
        assertEquals(1, count("SELECT COUNT(*) FROM food WHERE name = ?", dropPayload));
        assertEquals(1, count("SELECT COUNT(*) FROM food WHERE name = ?", tautology));
        assertEquals(Set.of("Pasta", dropPayload, tautology), listNames(uid));
        assertEquals(1, count("SELECT COUNT(*) FROM shopping_list_item i JOIN food f ON f.id = i.food_id "
                + "WHERE i.shopping_list_id = ? AND f.name = ? AND i.quantity_to_buy = 3", list.getId(), tautology));
        // schema shopping_list_item intatto (colonne attese presenti)
        assertEquals(5, count("SELECT COUNT(*) FROM information_schema.columns WHERE table_name = 'shopping_list_item' "
                + "AND column_name IN ('id', 'shopping_list_id', 'food_id', 'quantity_to_buy', 'is_bought')"));

        // altro utente: stessa lista, stesse righe, nessuna riga iniettata visibile
        assertEquals(otherListsBefore, count("SELECT COUNT(*) FROM shopping_list WHERE user_id = ?", other));
        assertEquals(otherItemsBefore, count("SELECT COUNT(*) FROM shopping_list_item WHERE shopping_list_id = ?",
                otherList.getId()));
        assertEquals(Set.of("Latte"), listNames(other));
        assertFalse(listNames(other).contains(tautology));

        // quantita' = 0: rifiutata senza effetti
        assertThrows(ValidationException.class, () -> shopping.addItem(uid, "' OR '2'='2", 0.0));
        assertEquals(3, count("SELECT COUNT(*) FROM shopping_list_item WHERE shopping_list_id = ?", list.getId()));
    }

    @Test
    @DisplayName("SC_GLS_10: rimozione della sola voce selezionata")
    void removeDeletesOnlySelectedItemFromActiveList() throws Exception {
        int uid = newUser();
        ShoppingList list = shopping.getActiveShoppingList(uid);
        shopping.addItem(uid, "Latte", 1.0);
        shopping.addItem(uid, "Uova", 6.0);
        shopping.addItem(uid, "Riso Basmati", 500.0);
        ShoppingListItem yogurt = shopping.addItem(uid, "Yogurt Greco alla Vaniglia", 2.0);
        shopping.addItem(uid, "Tonno in scatola", 3.0);
        assertEquals(5, shopping.getActiveShoppingListItems(uid).size());

        shopping.removeItem(uid, yogurt.getId());

        Set<String> names = listNames(uid);
        assertEquals(Set.of("Latte", "Uova", "Riso Basmati", "Tonno in scatola"), names);
        assertEquals(4, count("SELECT COUNT(*) FROM shopping_list_item WHERE shopping_list_id = ?", list.getId()));
        assertEquals(0, count("SELECT COUNT(*) FROM shopping_list_item WHERE id = ?", yogurt.getId()));
        // seconda rimozione della stessa voce: rifiutata, nessuna ulteriore modifica
        assertThrows(ValidationException.class, () -> shopping.removeItem(uid, yogurt.getId()));
        assertEquals(4, count("SELECT COUNT(*) FROM shopping_list_item WHERE shopping_list_id = ?", list.getId()));
    }

    @Test
    void removeItemOfAnotherUserIsRejectedAndNotDeleted() throws Exception {
        int owner = newUser();
        shopping.getActiveShoppingList(owner);
        ShoppingListItem item = shopping.addItem(owner, "Latte", 1.0);
        int intruder = newUser();
        shopping.getActiveShoppingList(intruder);

        assertThrows(ValidationException.class, () -> shopping.removeItem(intruder, item.getId()));
        assertEquals(1, count("SELECT COUNT(*) FROM shopping_list_item WHERE id = ?", item.getId()));
    }

    // ---------- 2. Checkout atomico (SC_GLS_08 / UC_GLS_06 / SC_GEC_11) ----------

    @Test
    @DisplayName("SC_GLS_08: checkout atomico su lista, dispensa, spesa e balance")
    void checkoutIsAtomicAcrossListPantryExpenseAndBalance() throws Exception {
        int uid = newUser();
        ShoppingList list = listWithChicken(uid);
        int chicken = foodId("Petto di pollo");
        assertEquals(0.0, balance(uid), DELTA);
        assertEquals(0, count("SELECT COUNT(*) FROM pantry_item WHERE user_id = ?", uid));

        shopping.checkoutShoppingList(uid, list.getId(), List.of(new CheckoutItem(chicken, 400.0, EXPIRY)), 20.00);

        // shopping_list
        assertEquals(1, count("SELECT COUNT(*) FROM shopping_list WHERE id = ? AND status = 'COMPLETED'",
                list.getId()));
        assertEquals(20.00, scalarDouble("SELECT total_spent FROM shopping_list WHERE id = ?", list.getId()), DELTA);
        // pantry_item creato
        assertEquals(1, count("SELECT COUNT(*) FROM pantry_item WHERE user_id = ? AND food_id = ? "
                + "AND expiration_date = ?", uid, chicken, java.sql.Date.valueOf(EXPIRY)));
        assertEquals(400.0, pantryQty(uid, chicken), DELTA);
        // expense_record collegato a balance e lista
        assertEquals(1, count("SELECT COUNT(*) FROM expense_record e JOIN balance b ON b.id = e.balance_id "
                + "WHERE b.user_id = ? AND e.shopping_list_id = ? AND e.amount = 20.00 AND e.`date` = ?",
                uid, list.getId(), java.sql.Date.valueOf(LocalDate.now(CLOCK))));
        // balance
        assertEquals(20.00, balance(uid), DELTA);
        assertEquals(20.00, economic.getBalance(uid).getTotalSpent(), DELTA);
        // la lista COMPLETED non e' piu' quella attiva: ne viene creata una nuova vuota
        assertEquals(0, shopping.getActiveShoppingListItems(uid).size());
        assertEquals(1, economic.getSpendingTrends(uid).size());
        // un secondo checkout sulla stessa lista e' rifiutato senza effetti
        assertThrows(ValidationException.class, () -> shopping.checkoutShoppingList(uid, list.getId(),
                List.of(new CheckoutItem(chicken, 400.0, EXPIRY)), 20.00));
        assertEquals(400.0, pantryQty(uid, chicken), DELTA);
        assertEquals(20.00, balance(uid), DELTA);
    }

    @Test
    void checkoutWithExistingSameFoodAndExpiryIncrementsPantryQuantity() throws Exception {
        int uid = newUser();
        int chicken = foodId("Petto di pollo");
        pantry.addPantryItem(uid, "Petto di pollo", 100.0, EXPIRY);
        ShoppingList list = listWithChicken(uid);

        shopping.checkoutShoppingList(uid, list.getId(), List.of(new CheckoutItem(chicken, 400.0, EXPIRY)), 20.00);

        assertEquals(1, count("SELECT COUNT(*) FROM pantry_item WHERE user_id = ? AND food_id = ?", uid, chicken),
                "stesso food e stessa scadenza: nessuna nuova riga");
        assertEquals(500.0, pantryQty(uid, chicken), DELTA);
        assertEquals(20.00, balance(uid), DELTA);
    }

    @Test
    void checkoutInvalidInputIsRejectedWithoutAnyPersistedChange() throws Exception {
        int uid = newUser();
        ShoppingList list = listWithChicken(uid);
        int chicken = foodId("Petto di pollo");
        LocalDate yesterday = LocalDate.now(CLOCK).minusDays(1);

        assertThrows(ValidationException.class, () -> shopping.checkoutShoppingList(uid, list.getId(),
                List.of(new CheckoutItem(chicken, 400.0, yesterday)), 20.00));
        assertThrows(ValidationException.class, () -> shopping.checkoutShoppingList(uid, list.getId(),
                List.of(new CheckoutItem(chicken, 0.0, EXPIRY)), 20.00));
        assertThrows(ValidationException.class, () -> shopping.checkoutShoppingList(uid, list.getId(),
                List.of(new CheckoutItem(chicken, 400.0, EXPIRY)), -0.01));

        assertEquals(1, count("SELECT COUNT(*) FROM shopping_list WHERE id = ? AND status = 'ACTIVE'", list.getId()));
        assertEquals(0, count("SELECT COUNT(*) FROM pantry_item WHERE user_id = ?", uid));
        assertEquals(0, count("SELECT COUNT(*) FROM expense_record"));
        assertEquals(0.0, balance(uid), DELTA);
    }

    // ---------- 3. Rollback ACID reale (RNF_R_01) ----------

    @Test
    @DisplayName("RNF_R_01: guasto sull'INSERT expense_record, rollback di lista, dispensa, spesa e balance")
    void checkoutExpenseInsertFailureRollsBackEverything() throws Exception {
        // INSERT in expense_record: dopo update lista e carico dispensa, prima di addToBalance
        assertCheckoutRollbackThenSuccess("expense_record", FAULT, "shopping_list_id IS NULL");
    }

    @Test
    @DisplayName("RNF_R_01: guasto sull'UPDATE balance (dopo expense_record), rollback di tutte le tabelle")
    void checkoutBalanceUpdateFailureRollsBackEverything() throws Exception {
        // balance parte da 5.00: l'UPDATE a 25.00 viene eseguito (ultimo passo del DAO) e poi viola il CHECK
        assertCheckoutRollbackThenSuccess("balance", FAULT_BALANCE, "total_spent <= 5.00");
    }

    private void assertCheckoutRollbackThenSuccess(String faultTable, String faultName, String faultCheck)
            throws Exception {
        int uid = newUser();
        int chicken = foodId("Petto di pollo");
        pantry.addPantryItem(uid, "Petto di pollo", 100.0, EXPIRY);
        ShoppingList list = listWithChicken(uid);
        // precondizione: una spesa manuale gia' presente, per verificare anche che non venga toccata
        economic.recordExpense(uid, 5.00, null);
        assertEquals(5.00, balance(uid), DELTA);
        long expensesBefore = count("SELECT COUNT(*) FROM expense_record");
        long pantryRowsBefore = count("SELECT COUNT(*) FROM pantry_item WHERE user_id = ?", uid);
        double pantryQtyBefore = pantryQty(uid, chicken);

        // Il DAO esegue in ordine: UPDATE lista, carico dispensa, INSERT expense_record, UPDATE balance.
        // Il guasto e' un vincolo CHECK reale (nessun mock del DAO) aggiunto dopo la spesa manuale di
        // precondizione, che quindi lo soddisfa; viene violato solo dal passo del checkout che si vuole far
        // fallire, dopo che i passi precedenti sono gia' stati eseguiti nella transazione.
        injectFault(faultTable, faultName, faultCheck);

        assertThrows(DataAccessException.class, () -> shopping.checkoutShoppingList(uid, list.getId(),
                List.of(new CheckoutItem(chicken, 400.0, EXPIRY)), 20.00));

        assertEquals(1, count("SELECT COUNT(*) FROM shopping_list WHERE id = ? AND status = 'ACTIVE'", list.getId()),
                "la lista deve restare ACTIVE");
        assertEquals(0.0, scalarDouble("SELECT total_spent FROM shopping_list WHERE id = ?", list.getId()), DELTA);
        assertEquals(pantryRowsBefore, count("SELECT COUNT(*) FROM pantry_item WHERE user_id = ?", uid));
        assertEquals(pantryQtyBefore, pantryQty(uid, chicken), DELTA, "dispensa invariata dopo il rollback");
        assertEquals(expensesBefore, count("SELECT COUNT(*) FROM expense_record"));
        assertEquals(0, count("SELECT COUNT(*) FROM expense_record WHERE shopping_list_id IS NOT NULL"));
        assertEquals(5.00, balance(uid), DELTA, "balance invariato dopo il rollback");
        assertEquals(1, shopping.getActiveShoppingListItems(uid).size());

        // rimosso il guasto, lo stesso checkout riesce (nessuna transazione appesa, nessun lock residuo)
        removeFaults();
        shopping.checkoutShoppingList(uid, list.getId(), List.of(new CheckoutItem(chicken, 400.0, EXPIRY)), 20.00);
        assertEquals(1, count("SELECT COUNT(*) FROM shopping_list WHERE id = ? AND status = 'COMPLETED'",
                list.getId()));
        assertEquals(500.0, pantryQty(uid, chicken), DELTA);
        assertEquals(25.00, balance(uid), DELTA);
    }

    // ---------- 4. Analisi economica (SC_GEC_11, SC_GEC_12) ----------

    @Test
    @DisplayName("SC_GEC_11: spesa manuale aggiorna il balance ed e' elencata")
    void manualExpenseUpdatesBalanceAndIsListed() throws Exception {
        int uid = newUser();

        ExpenseRecord rec = economic.recordExpense(uid, 20.00, null);

        assertTrue(rec.getId() > 0);
        assertEquals(1, count("SELECT COUNT(*) FROM expense_record e JOIN balance b ON b.id = e.balance_id "
                + "WHERE b.user_id = ? AND e.amount = 20.00 AND e.shopping_list_id IS NULL", uid));
        assertEquals(20.00, balance(uid), DELTA);
        assertThrows(ValidationException.class, () -> economic.recordExpense(uid, -1.0, null));
        assertEquals(1, count("SELECT COUNT(*) FROM expense_record"));
        assertEquals(20.00, balance(uid), DELTA);
    }

    @Test
    @DisplayName("SC_GEC_12: finestra 6 mesi vs ultimo mese e media mensile")
    void spendingTrendsSixMonthWindowVsLastMonthAndMonthlyAverage() throws Exception {
        EconomicControl dec = new EconomicControl(dao, DEC_CLOCK);
        int uid = newUser();
        int other = newUser();
        // fuori finestra (30/06), primo mese della finestra (01/07), intermedi, mese corrente
        save(uid, LocalDate.of(2026, 6, 30), 999.00);
        save(uid, LocalDate.of(2026, 7, 1), 10.00);
        save(uid, LocalDate.of(2026, 9, 10), 20.00);
        save(uid, LocalDate.of(2026, 11, 5), 30.00);
        save(uid, LocalDate.of(2026, 12, 1), 40.00);
        save(uid, LocalDate.of(2026, 12, 15), 60.00);
        save(other, LocalDate.of(2026, 12, 2), 500.00); // altro utente: mai incluso
        assertEquals(1159.00, balance(uid), DELTA);

        List<ExpenseRecord> sixMonths = dec.getSpendingTrends(uid);
        assertEquals(5, sixMonths.size(), "il 30/06 e' fuori dalla finestra di 6 mesi");
        assertTrue(sixMonths.stream().anyMatch(e -> LocalDate.of(2026, 12, 15).equals(e.getDate())
                && Math.abs(e.getAmount() - 60.00) < DELTA), "spesa del 15/12 da 60.00 presente");
        assertTrue(sixMonths.stream().noneMatch(e -> LocalDate.of(2026, 6, 30).equals(e.getDate())));
        assertEquals(160.00, sixMonths.stream().mapToDouble(ExpenseRecord::getAmount).sum(), DELTA);

        List<ExpenseRecord> lastMonth = dec.getSpendingTrends(uid, true);
        assertEquals(2, lastMonth.size());
        assertTrue(lastMonth.stream().allMatch(e -> YearMonth.from(e.getDate()).equals(YearMonth.of(2026, 12))));
        assertEquals(100.00, lastMonth.stream().mapToDouble(ExpenseRecord::getAmount).sum(), DELTA);

        Map<YearMonth, Double> totals = dec.getMonthlyTotals(uid, false);
        assertEquals(6, totals.size());
        assertEquals(10.00, totals.get(YearMonth.of(2026, 7)), DELTA);
        assertEquals(0.0, totals.get(YearMonth.of(2026, 8)), DELTA);
        assertEquals(20.00, totals.get(YearMonth.of(2026, 9)), DELTA);
        assertEquals(0.0, totals.get(YearMonth.of(2026, 10)), DELTA);
        assertEquals(30.00, totals.get(YearMonth.of(2026, 11)), DELTA);
        assertEquals(100.00, totals.get(YearMonth.of(2026, 12)), DELTA);
        assertEquals(Set.of(YearMonth.of(2026, 12)), dec.getMonthlyTotals(uid, true).keySet());

        // media: 160 / 6 mesi (da luglio a dicembre inclusi); il record di giugno e' escluso
        assertEquals(160.00 / 6, dec.calculateMonthlyAverage(uid), DELTA);
        // utente senza spese
        int none = newUser();
        assertEquals(0.0, dec.calculateMonthlyAverage(none), DELTA);
        assertTrue(dec.getSpendingTrends(none).isEmpty());
        assertFalse(dec.getSpendingTrends(uid).isEmpty());
    }

    @Test
    void monthlyAverageDividesByMonthsSinceFirstExpense() throws Exception {
        EconomicControl dec = new EconomicControl(dao, DEC_CLOCK);
        int uid = newUser();
        save(uid, LocalDate.of(2026, 11, 20), 30.00);
        save(uid, LocalDate.of(2026, 12, 3), 90.00);

        // primo mese con spese = novembre -> 2 mesi
        assertEquals(60.00, dec.calculateMonthlyAverage(uid), DELTA);
    }

    @Test
    void checkoutExpenseFeedsEconomicAnalysisCrossFlow() throws Exception {
        int uid = newUser();
        ShoppingList list = listWithChicken(uid);
        int chicken = foodId("Petto di pollo");
        shopping.checkoutShoppingList(uid, list.getId(), List.of(new CheckoutItem(chicken, 400.0, EXPIRY)), 20.00);
        economic.recordExpense(uid, 10.00, null);

        List<ExpenseRecord> trends = economic.getSpendingTrends(uid, true);
        assertEquals(2, trends.size());
        Set<Integer> listIds = new HashSet<>();
        trends.forEach(e -> listIds.add(e.getShoppingListId()));
        assertTrue(listIds.contains(list.getId()));
        assertTrue(listIds.contains(null));
        assertEquals(30.00, balance(uid), DELTA);
        assertEquals(30.00, economic.calculateMonthlyAverage(uid), DELTA);
        assertNotNull(economic.getBalance(uid));
    }

    private void save(int uid, LocalDate date, double amount) {
        int balanceId = dao.findBalanceByUser(uid).orElseThrow().getId();
        dao.saveExpenseRecord(uid, new ExpenseRecord(date, amount, balanceId, null));
    }
}

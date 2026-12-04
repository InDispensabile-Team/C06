package indispensabile.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import indispensabile.logic.AIPlanningFacade;
import indispensabile.logic.AuthProfileControl;
import indispensabile.logic.DefaultAIEngine;
import indispensabile.logic.MealPlanControl;
import indispensabile.logic.PantryControl;
import indispensabile.logic.ShoppingListControl;
import indispensabile.logic.exception.DataAccessException;
import indispensabile.model.Meal;
import indispensabile.model.User;
import indispensabile.model.WeeklyMenu;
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
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Integration test (Test Plan 6.2, flusso trasversale GIA -> GDP -> GLS) su H2 in-memory reale
 * (schema.sql + seed.sql) con DBConnection, InDispensabileDAO, DefaultAIEngine, AIPlanningFacade,
 * AuthProfileControl, MealPlanControl, PantryControl e ShoppingListControl REALI (nessun mock).
 * Gli Observer sono registrati nell'ordine obbligatorio: 1o PantryControl, 2o ShoppingListControl.
 * Ogni test usa un database in-memory dedicato (nome univoco, stessi parametri dell'URL di test standard);
 * il Clock e' fisso.
 *
 * <p>Classi di equivalenza:
 * <ul>
 *   <li>Generazione piano (SC_GIA_06): allergeni {assenti, presenti}; esclusioni temporanee {assenti, presenti};
 *       tempo {&lt; 30s (RNF_P_01), &gt;= 30s}.</li>
 *   <li>Consumo pasto (SC_GIA_07 / RF_GDP_09): giacenza residua per ingrediente {&gt; 0 per tutti, = 0 per almeno uno};
 *       pasto {non consumato, gia' consumato}.</li>
 *   <li>Atomicita' (RNF_R_01): errore SQL reale a meta' transazione {assente, presente dopo update/delete dispensa}.</li>
 * </ul>
 * Boundary: giacenza residua esattamente 0 (= dose richiesta) vs residua &gt; 0; menu = esattamente 14 pasti.
 */
class MealPlanAndConsumptionIT {

    private static final String PWD = "Test-Dummy-1!";
    /** Istante fisso: 2026-06-15T10:00:00Z. */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-06-15T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate TODAY = LocalDate.now(CLOCK);
    private static final double STOCK = 1000.0;
    private static final double DELTA = 0.0001;

    /** Alimenti del catalogo (seed.sql) caricati in dispensa, in ordine di scadenza crescente. */
    private static final List<String> FOODS =
            List.of("Pasta", "Pomodori", "Tonno in scatola", "Zucca", "Riso Basmati", "Uova", "Petto di pollo");

    private DBConnection db;
    private InDispensabileDAO dao;
    private AuthProfileControl auth;
    private PantryControl pantry;
    private ShoppingListControl shopping;
    private MealPlanControl mealPlan;
    private int counter;

    @BeforeEach
    void setUp() {
        String url = "jdbc:h2:mem:it" + UUID.randomUUID().toString().replace("-", "")
                + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1";
        db = new DBConnection(url, "sa", "");
        dao = new InDispensabileDAO(db);
        auth = new AuthProfileControl(dao, CLOCK);
        pantry = new PantryControl(dao, CLOCK);
        shopping = new ShoppingListControl(dao, CLOCK);
        AIPlanningFacade facade = new AIPlanningFacade(auth, pantry, new DefaultAIEngine(CLOCK), dao, CLOCK);
        mealPlan = new MealPlanControl(dao, facade, CLOCK);
        // ordine di registrazione OBBLIGATORIO (RF_GIA_04 / RF_GDP_09)
        mealPlan.attach(pantry);
        mealPlan.attach(shopping);
    }

    // ---------- helper ----------

    private int newUser(List<String> allergens) {
        User u = auth.registerUser("tester", "u" + (++counter) + "@example.test", PWD, allergens);
        return u.getId();
    }

    private void fillPantry(int uid) {
        int day = 5;
        for (String food : FOODS) {
            pantry.addPantryItem(uid, food, STOCK, TODAY.plusDays(day++));
        }
    }

    private WeeklyMenu generate(int uid, String exclusions) throws Exception {
        return mealPlan.generateWeeklyPlan(uid, "OMNIVORE", exclusions).get(30, TimeUnit.SECONDS);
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

    private void exec(String sql) throws SQLException {
        try (Connection c = db.getConnection(); Statement st = c.createStatement()) {
            st.execute(sql);
        }
    }

    /** Quantita' in dispensa per pantry_item.id (ordinata per id). */
    private Map<Integer, Double> pantrySnapshot(int uid) throws SQLException {
        Map<Integer, Double> out = new LinkedHashMap<>();
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT id, quantity FROM pantry_item WHERE user_id = ? ORDER BY id")) {
            ps.setInt(1, uid);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.put(rs.getInt(1), rs.getDouble(2));
                }
            }
        }
        return out;
    }

    /** food_id -> quantita' in dispensa. */
    private Map<Integer, Double> pantryByFood(int uid) throws SQLException {
        Map<Integer, Double> out = new LinkedHashMap<>();
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "SELECT food_id, quantity FROM pantry_item WHERE user_id = ? ORDER BY id")) {
            ps.setInt(1, uid);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.put(rs.getInt(1), rs.getDouble(2));
                }
            }
        }
        return out;
    }

    private boolean isConsumed(int mealId) throws SQLException {
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT is_consumed FROM meal WHERE id = ?")) {
            ps.setInt(1, mealId);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                return rs.getBoolean(1);
            }
        }
    }

    /** Primo pasto (lunedi' pranzo) riletto dal DB con gli ingredienti. */
    private Meal firstMealFromDb(int uid, WeeklyMenu menu) {
        int mealId = menu.getMeals().get(0).getId();
        assertTrue(mealId > 0);
        Meal m = dao.findMealById(mealId, uid).orElseThrow();
        assertEquals(3, m.getIngredients().size(), "il pasto deve avere 3 ingredienti distinti");
        return m;
    }

    // ---------- 1. Generazione piano (SC_GIA_06, RNF_P_01) ----------

    @Test
    @Timeout(30)
    void weeklyPlan_isPersistedWith14Meals_freeOfAllergensAndExclusions_within30s() throws Exception {
        int uid = newUser(List.of("Uova"));
        fillPantry(uid);

        long start = System.nanoTime();
        WeeklyMenu menu = generate(uid, "tonno");
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        assertTrue(elapsedMs < 30_000, "RNF_P_01: generazione < 30s, impiegati ms=" + elapsedMs);

        assertNotNull(menu);
        assertTrue(menu.getId() > 0);
        assertEquals(1, count("SELECT COUNT(*) FROM weekly_menu WHERE user_id = ?", uid));
        assertEquals(1, count("SELECT COUNT(*) FROM weekly_menu WHERE id = ? AND diet_preference = ? "
                + "AND start_date = ?", menu.getId(), "OMNIVORE", java.sql.Date.valueOf(TODAY)));
        assertEquals(14, count("SELECT COUNT(*) FROM meal WHERE weekly_menu_id = ?", menu.getId()));
        assertEquals(0, count("SELECT COUNT(*) FROM meal WHERE weekly_menu_id = ? AND is_consumed = TRUE",
                menu.getId()));
        assertEquals(7, count("SELECT COUNT(DISTINCT `day`) FROM meal WHERE weekly_menu_id = ?", menu.getId()));
        assertEquals(7, count("SELECT COUNT(*) FROM meal WHERE weekly_menu_id = ? AND `time` = 'LUNCH'",
                menu.getId()));
        assertEquals(7, count("SELECT COUNT(*) FROM meal WHERE weekly_menu_id = ? AND `time` = 'DINNER'",
                menu.getId()));

        // nessun piatto/ingrediente con allergeni (Uova) o esclusioni temporanee (tonno)
        assertEquals(0, count("SELECT COUNT(*) FROM meal m JOIN recipe_ingredient r ON r.meal_id = m.id "
                + "JOIN food f ON f.id = r.food_id WHERE m.weekly_menu_id = ? "
                + "AND (LOWER(f.name) LIKE '%uova%' OR LOWER(f.name) LIKE '%tonno%')", menu.getId()));
        List<String> names = new ArrayList<>();
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT name FROM meal WHERE weekly_menu_id = ?")) {
            ps.setInt(1, menu.getId());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    names.add(rs.getString(1).toLowerCase(Locale.ROOT));
                }
            }
        }
        assertEquals(14, names.size());
        for (String n : names) {
            assertFalse(n.contains("uova") || n.contains("tonno"), "nome pasto con termine vietato: " + n);
        }
        // ogni pasto ha ingredienti dalla dispensa dell'utente
        assertEquals(0, count("SELECT COUNT(*) FROM meal m WHERE m.weekly_menu_id = ? AND NOT EXISTS "
                + "(SELECT 1 FROM recipe_ingredient r WHERE r.meal_id = m.id)", menu.getId()));
        assertEquals(0, count("SELECT COUNT(*) FROM recipe_ingredient r JOIN meal m ON m.id = r.meal_id "
                + "WHERE m.weekly_menu_id = ? AND r.food_id NOT IN "
                + "(SELECT food_id FROM pantry_item WHERE user_id = ?)", menu.getId(), uid));
        // la generazione non altera la dispensa
        assertEquals(FOODS.size(), count("SELECT COUNT(*) FROM pantry_item WHERE user_id = ? AND quantity = ?",
                uid, STOCK));
    }

    // ---------- 2. Consumo con giacenza residua > 0 (SC_GIA_07) ----------

    @Test
    @Timeout(30)
    void consumption_withResidualStock_scalesPantryAndLeavesShoppingListUntouched() throws Exception {
        int uid = newUser(List.of());
        fillPantry(uid);
        WeeklyMenu menu = generate(uid, null);
        Meal meal = firstMealFromDb(uid, menu);
        assertFalse(isConsumed(meal.getId()));
        Map<Integer, Double> before = pantryByFood(uid);

        mealPlan.recordMealConsumption(uid, meal);

        assertTrue(isConsumed(meal.getId()), "meal.is_consumed deve essere true");
        assertTrue(meal.isConsumed());
        Map<Integer, Double> after = pantryByFood(uid);
        assertEquals(before.size(), after.size(), "nessun elemento rimosso: giacenza residua > 0");
        meal.getIngredients().forEach(ing -> {
            double expected = before.get(ing.getFoodId()) - ing.getRequiredQuantity();
            assertTrue(expected > 0);
            assertEquals(expected, after.get(ing.getFoodId()), DELTA,
                    "dose scalata errata per food_id=" + ing.getFoodId());
        });
        // gli alimenti non usati nel pasto restano invariati
        before.forEach((foodId, qty) -> {
            if (meal.getIngredients().stream().noneMatch(i -> i.getFoodId() == foodId)) {
                assertEquals(qty, after.get(foodId), DELTA);
            }
        });
        // altri pasti non consumati; nessuna aggiunta in lista della spesa
        assertEquals(1, count("SELECT COUNT(*) FROM meal WHERE weekly_menu_id = ? AND is_consumed = TRUE",
                menu.getId()));
        assertEquals(0, count("SELECT COUNT(*) FROM shopping_list_item i JOIN shopping_list l "
                + "ON l.id = i.shopping_list_id WHERE l.user_id = ?", uid));

        // pasto gia' consumato: rifiutato senza ulteriori modifiche
        assertThrows(indispensabile.logic.exception.ValidationException.class,
                () -> mealPlan.recordMealConsumption(uid, meal));
        assertEquals(after, pantryByFood(uid));
    }

    // ---------- 3. Ingrediente esaurito -> lista della spesa (RF_GDP_09) ----------

    @Test
    @Timeout(30)
    void consumption_withDepletedIngredient_removesFromPantryAndAddsToActiveShoppingList() throws Exception {
        int uid = newUser(List.of());
        fillPantry(uid);
        WeeklyMenu menu = generate(uid, null);
        Meal meal = firstMealFromDb(uid, menu);
        var depleted = meal.getIngredients().get(0);
        int depletedFood = depleted.getFoodId();
        double required = depleted.getRequiredQuantity();
        // boundary: giacenza esattamente = dose richiesta -> residuo 0
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE pantry_item SET quantity = ? WHERE user_id = ? AND food_id = ?")) {
            ps.setDouble(1, required);
            ps.setInt(2, uid);
            ps.setInt(3, depletedFood);
            assertEquals(1, ps.executeUpdate());
        }
        Map<Integer, Double> before = pantryByFood(uid);
        int listId = shopping.getActiveShoppingList(uid).getId();
        assertEquals(0, count("SELECT COUNT(*) FROM shopping_list_item WHERE shopping_list_id = ?", listId));

        mealPlan.recordMealConsumption(uid, meal);

        assertTrue(isConsumed(meal.getId()));
        assertEquals(0, count("SELECT COUNT(*) FROM pantry_item WHERE user_id = ? AND food_id = ?",
                uid, depletedFood), "l'ingrediente esaurito deve essere rimosso dalla dispensa");
        Map<Integer, Double> after = pantryByFood(uid);
        assertEquals(before.size() - 1, after.size());
        meal.getIngredients().stream().filter(i -> i.getFoodId() != depletedFood).forEach(ing ->
                assertEquals(before.get(ing.getFoodId()) - ing.getRequiredQuantity(),
                        after.get(ing.getFoodId()), DELTA));

        // inserito automaticamente nella lista attiva con la dose della ricetta, non acquistato
        assertEquals(1, count("SELECT COUNT(*) FROM shopping_list WHERE user_id = ? AND status = 'ACTIVE'", uid));
        assertEquals(1, count("SELECT COUNT(*) FROM shopping_list_item WHERE shopping_list_id = ?", listId));
        assertEquals(1, count("SELECT COUNT(*) FROM shopping_list_item WHERE shopping_list_id = ? "
                + "AND food_id = ? AND is_bought = FALSE AND quantity_to_buy = ?", listId, depletedFood, required));
        assertEquals(1, shopping.getActiveShoppingListItems(uid).size());
    }

    @Test
    @Timeout(30)
    void consumption_withDepletedIngredient_andNoActiveList_createsListAndAddsItem() throws Exception {
        int uid = newUser(List.of());
        fillPantry(uid);
        WeeklyMenu menu = generate(uid, null);
        Meal meal = firstMealFromDb(uid, menu);
        var depleted = meal.getIngredients().get(0);
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE pantry_item SET quantity = ? WHERE user_id = ? AND food_id = ?")) {
            ps.setDouble(1, depleted.getRequiredQuantity());
            ps.setInt(2, uid);
            ps.setInt(3, depleted.getFoodId());
            assertEquals(1, ps.executeUpdate());
        }
        assertEquals(0, count("SELECT COUNT(*) FROM shopping_list WHERE user_id = ?", uid));

        mealPlan.recordMealConsumption(uid, meal);

        assertTrue(isConsumed(meal.getId()));
        assertEquals(1, count("SELECT COUNT(*) FROM shopping_list WHERE user_id = ? AND status = 'ACTIVE'", uid));
        assertEquals(1, count("SELECT COUNT(*) FROM shopping_list_item i JOIN shopping_list l "
                + "ON l.id = i.shopping_list_id WHERE l.user_id = ? AND i.food_id = ?",
                uid, depleted.getFoodId()));
    }

    // ---------- 4. Rollback ACID reale (RNF_R_01) ----------

    @Test
    @Timeout(30)
    void consumption_sqlFailureMidTransaction_rollsBackMealAndPantry() throws Exception {
        int uid = newUser(List.of());
        fillPantry(uid);
        WeeklyMenu menu = generate(uid, null);
        Meal meal = firstMealFromDb(uid, menu);
        var depleted = meal.getIngredients().get(0);
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement(
                     "UPDATE pantry_item SET quantity = ? WHERE user_id = ? AND food_id = ?")) {
            ps.setDouble(1, depleted.getRequiredQuantity());
            ps.setInt(2, uid);
            ps.setInt(3, depleted.getFoodId());
            assertEquals(1, ps.executeUpdate());
        }
        int listId = shopping.getActiveShoppingList(uid).getId();
        Map<Integer, Double> before = pantrySnapshot(uid);
        assertEquals(FOODS.size(), before.size());

        // fault reale: dopo mark meal + update/delete dispensa, l'INSERT in shopping_list_item viola il vincolo
        exec("ALTER TABLE shopping_list_item ADD CONSTRAINT chk_it_force_fail CHECK (quantity_to_buy < 0)");

        DataAccessException ex = assertThrows(DataAccessException.class,
                () -> mealPlan.recordMealConsumption(uid, meal));
        assertEquals(MealPlanControl.DB_ERROR_MESSAGE, ex.getMessage());

        assertFalse(isConsumed(meal.getId()), "meal.is_consumed deve restare false dopo il rollback");
        assertFalse(meal.isConsumed());
        assertEquals(0, count("SELECT COUNT(*) FROM meal WHERE weekly_menu_id = ? AND is_consumed = TRUE",
                menu.getId()));
        assertEquals(before, pantrySnapshot(uid), "dispensa invariata dopo il rollback");
        assertEquals(1, count("SELECT COUNT(*) FROM pantry_item WHERE user_id = ? AND food_id = ?",
                uid, depleted.getFoodId()), "l'elemento esaurito non deve essere stato eliminato");
        assertEquals(0, count("SELECT COUNT(*) FROM shopping_list_item WHERE shopping_list_id = ?", listId));

        // dopo aver rimosso il fault l'operazione riesce (stato coerente, nessuna transazione appesa)
        exec("ALTER TABLE shopping_list_item DROP CONSTRAINT chk_it_force_fail");
        mealPlan.recordMealConsumption(uid, meal);
        assertTrue(isConsumed(meal.getId()));
        assertEquals(1, count("SELECT COUNT(*) FROM shopping_list_item WHERE shopping_list_id = ?", listId));
    }
}

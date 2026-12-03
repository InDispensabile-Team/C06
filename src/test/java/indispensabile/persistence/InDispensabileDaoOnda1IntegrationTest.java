package indispensabile.persistence;

import static indispensabile.persistence.H2TestSupport.count;
import static indispensabile.persistence.H2TestSupport.freshDb;
import static indispensabile.persistence.H2TestSupport.newUser;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import indispensabile.logic.exception.DataAccessException;
import indispensabile.model.Balance;
import indispensabile.model.ExpenseRecord;
import indispensabile.model.Food;
import indispensabile.model.Meal;
import indispensabile.model.PantryItem;
import indispensabile.model.RecipeIngredient;
import indispensabile.model.ShoppingList;
import indispensabile.model.ShoppingListItem;
import indispensabile.model.User;
import indispensabile.model.WeeklyMenu;
import indispensabile.model.enums.DayOfWeek;
import indispensabile.model.enums.FoodCategory;
import indispensabile.model.enums.MealType;
import indispensabile.model.enums.ShoppingListStatus;
import indispensabile.model.enums.UnitType;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Test di integrazione DAO su H2 in-memory: alimenti, piano settimanale, lista della spesa, economia.
 *
 * <p>Category Partition:
 * <ul>
 *   <li>saveFood: id 0 (insert) | id &gt; 0 (update) | nome duplicato | id inesistente | null</li>
 *   <li>saveWeeklyMenu: 14 meal | 13/15 meal (IllegalArgumentException) | FK ingrediente invalida (rollback)
 *       | pantry id non dell'utente (rollback)</li>
 *   <li>findActiveWeeklyMenuByUser: ref dentro | ref = start | ref = end (boundary) | fuori | altro utente</li>
 *   <li>markMealConsumed: pasto proprio | pasto di altro utente | inesistente</li>
 *   <li>addShoppingListItem: nuovo food | stesso food non acquistato (somma) | lista altrui</li>
 *   <li>checkout: ok (stock nuovo / somma) | lista altrui | gia' COMPLETED | errore a meta' (rollback)</li>
 *   <li>saveExpenseRecord: manuale (lista null) | collegata | importo 0 | lista altrui</li>
 * </ul>
 */
class InDispensabileDaoOnda1IntegrationTest {

    private static final LocalDate REF = LocalDate.of(2030, 6, 10);

    private DBConnection db;
    private InDispensabileDAO dao;

    @BeforeEach
    void setUp() {
        db = freshDb();
        dao = new InDispensabileDAO(db);
    }

    private Food food(String name) {
        Food f = new Food(name, FoodCategory.OTHER, UnitType.GRAMS, 100.0);
        dao.saveFood(f);
        return f;
    }

    private WeeklyMenu menu(User u, Food f, int mealCount, LocalDate start) {
        WeeklyMenu w = new WeeklyMenu(start, start.plusDays(6), "OMNIVORE", u.getId());
        DayOfWeek[] days = DayOfWeek.values();
        for (int i = 0; i < mealCount; i++) {
            Meal m = new Meal("Piatto" + i, "procedura", 500.0, days[(i / 2) % 7],
                    i % 2 == 0 ? MealType.LUNCH : MealType.DINNER);
            m.addIngredient(new RecipeIngredient(50.0, 0, f.getId()));
            w.getMeals().add(m);
        }
        return w;
    }

    private ShoppingList list(User u, ShoppingListStatus status) {
        ShoppingList l = new ShoppingList(REF, u.getId());
        l.setStatus(status);
        dao.saveShoppingList(l);
        return l;
    }

    private double spent(User u) {
        return dao.findBalanceByUser(u.getId()).orElseThrow().getTotalSpent();
    }

    // ---------------------------------------------------------------- food

    @Test
    void saveFoodInsertsUpdatesAndFinds() {
        Food f = food("TestRiso");
        assertTrue(f.getId() > 0);
        assertEquals("TestRiso", dao.findFoodById(f.getId()).orElseThrow().getName());
        assertEquals(f.getId(), dao.findFoodByName(" TestRiso ").orElseThrow().getId());

        f.setKcalPerUnit(350.5);
        f.setCategory(FoodCategory.CEREAL);
        dao.saveFood(f);
        Food reloaded = dao.findFoodById(f.getId()).orElseThrow();
        assertEquals(350.5, reloaded.getKcalPerUnit());
        assertEquals(FoodCategory.CEREAL, reloaded.getCategory());
    }

    @Test
    void saveFoodRejectsDuplicateNameNullAndMissingId() {
        food("TestDup");
        assertThrows(DataAccessException.class,
                () -> dao.saveFood(new Food("TestDup", FoodCategory.OTHER, UnitType.GRAMS, 1.0)));
        assertThrows(IllegalArgumentException.class, () -> dao.saveFood(null));
        Food ghost = new Food("TestGhost", FoodCategory.OTHER, UnitType.GRAMS, 1.0);
        ghost.setId(99999);
        assertThrows(DataAccessException.class, () -> dao.saveFood(ghost));
    }

    @Test
    void findFoodReturnsEmptyWhenMissing() {
        assertTrue(dao.findFoodById(99999).isEmpty());
        assertTrue(dao.findFoodByName("nessuno").isEmpty());
        assertTrue(dao.findFoodByName(null).isEmpty());
    }

    // ---------------------------------------------------------------- weekly menu

    @Test
    void saveWeeklyMenuPersistsEverythingAndFindsActive() {
        User u = newUser(dao, "m1@x.it");
        Food f = food("TestPollo");
        PantryItem p = new PantryItem(200.0, REF.plusDays(3), u.getId(), f.getId());
        dao.savePantryItem(p);
        WeeklyMenu w = menu(u, f, 14, REF);

        dao.saveWeeklyMenu(w, List.of(p.getId()));

        assertTrue(w.getId() > 0);
        assertTrue(w.getMeals().stream().allMatch(m -> m.getId() > 0 && m.getWeeklyMenuId() == w.getId()));
        assertEquals(1L, count(db, "SELECT COUNT(*) FROM weekly_menu"));
        assertEquals(14L, count(db, "SELECT COUNT(*) FROM meal"));
        assertEquals(14L, count(db, "SELECT COUNT(*) FROM recipe_ingredient"));
        assertEquals(1L, count(db, "SELECT COUNT(*) FROM weekly_menu_pantry"));

        // boundary: start, interno, end inclusi; fuori no
        assertTrue(dao.findActiveWeeklyMenuByUser(u.getId(), REF).isPresent());
        assertTrue(dao.findActiveWeeklyMenuByUser(u.getId(), REF.plusDays(3)).isPresent());
        WeeklyMenu loaded = dao.findActiveWeeklyMenuByUser(u.getId(), REF.plusDays(6)).orElseThrow();
        assertTrue(dao.findActiveWeeklyMenuByUser(u.getId(), REF.minusDays(1)).isEmpty());
        assertTrue(dao.findActiveWeeklyMenuByUser(u.getId(), REF.plusDays(7)).isEmpty());
        assertEquals(w.getId(), loaded.getId());
        assertEquals("OMNIVORE", loaded.getDietPreference());
        assertEquals(14, loaded.getMeals().size());
        Meal first = loaded.getMeals().get(0);
        assertEquals(1, first.getIngredients().size());
        assertEquals("TestPollo", first.getIngredients().get(0).getFood().getName());
        assertEquals(50.0, first.getIngredients().get(0).getRequiredQuantity());
        assertFalse(first.isConsumed());
    }

    @Test
    void findActiveWeeklyMenuReturnsMostRecentAndIsolatesUsers() {
        User u = newUser(dao, "m2@x.it");
        User other = newUser(dao, "m3@x.it");
        Food f = food("TestPesce");
        dao.saveWeeklyMenu(menu(u, f, 14, REF), null);
        WeeklyMenu newer = menu(u, f, 14, REF.plusDays(2));
        dao.saveWeeklyMenu(newer, null);
        assertEquals(newer.getId(), dao.findActiveWeeklyMenuByUser(u.getId(), REF.plusDays(3)).orElseThrow().getId());
        assertTrue(dao.findActiveWeeklyMenuByUser(other.getId(), REF.plusDays(3)).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> dao.findActiveWeeklyMenuByUser(u.getId(), null));
    }

    @Test
    void saveWeeklyMenuRejectsWrongMealCount() {
        User u = newUser(dao, "m4@x.it");
        Food f = food("TestUova");
        assertThrows(IllegalArgumentException.class, () -> dao.saveWeeklyMenu(menu(u, f, 13, REF), null));
        assertThrows(IllegalArgumentException.class, () -> dao.saveWeeklyMenu(menu(u, f, 15, REF), null));
        assertThrows(IllegalArgumentException.class, () -> dao.saveWeeklyMenu(null, null));
        assertEquals(0L, count(db, "SELECT COUNT(*) FROM weekly_menu"));
    }

    @Test
    void saveWeeklyMenuRollsBackOnInvalidIngredientFood() {
        User u = newUser(dao, "m5@x.it");
        Food f = food("TestLatte");
        WeeklyMenu w = menu(u, f, 14, REF);
        w.getMeals().get(13).getIngredients().get(0).setFoodId(99999); // FK violata all'ultimo pasto
        assertThrows(DataAccessException.class, () -> dao.saveWeeklyMenu(w, null));
        assertEquals(0L, count(db, "SELECT COUNT(*) FROM weekly_menu"));
        assertEquals(0L, count(db, "SELECT COUNT(*) FROM meal"));
        assertEquals(0L, count(db, "SELECT COUNT(*) FROM recipe_ingredient"));
    }

    @Test
    void saveWeeklyMenuRollsBackOnForeignPantryItem() {
        User u = newUser(dao, "m6@x.it");
        User other = newUser(dao, "m7@x.it");
        Food f = food("TestPane");
        PantryItem foreign = new PantryItem(10.0, REF.plusDays(2), other.getId(), f.getId());
        dao.savePantryItem(foreign);
        assertThrows(DataAccessException.class,
                () -> dao.saveWeeklyMenu(menu(u, f, 14, REF), List.of(foreign.getId())));
        assertEquals(0L, count(db, "SELECT COUNT(*) FROM weekly_menu"));
        assertEquals(0L, count(db, "SELECT COUNT(*) FROM meal"));
        assertEquals(0L, count(db, "SELECT COUNT(*) FROM weekly_menu_pantry"));
    }

    @Test
    void markMealConsumedAndFindMealFilterByUser() {
        User u = newUser(dao, "m8@x.it");
        User other = newUser(dao, "m9@x.it");
        Food f = food("TestMela");
        WeeklyMenu w = menu(u, f, 14, REF);
        dao.saveWeeklyMenu(w, null);
        int mealId = w.getMeals().get(0).getId();

        Meal found = dao.findMealById(mealId, u.getId()).orElseThrow();
        assertEquals(1, found.getIngredients().size());
        assertEquals("TestMela", found.getIngredients().get(0).getFood().getName());
        assertTrue(dao.findMealById(mealId, other.getId()).isEmpty());

        assertFalse(dao.markMealConsumed(mealId, other.getId()));
        assertFalse(dao.findMealById(mealId, u.getId()).orElseThrow().isConsumed());
        assertFalse(dao.markMealConsumed(99999, u.getId()));
        assertTrue(dao.markMealConsumed(mealId, u.getId()));
        assertTrue(dao.findMealById(mealId, u.getId()).orElseThrow().isConsumed());
    }

    // ---------------------------------------------------------------- shopping list

    @Test
    void saveShoppingListInsertUpdateAndFindActive() {
        User u = newUser(dao, "s1@x.it");
        assertTrue(dao.findActiveShoppingListByUser(u.getId()).isEmpty());
        ShoppingList l = list(u, ShoppingListStatus.DRAFT);
        assertTrue(l.getId() > 0);
        assertEquals(l.getId(), dao.findActiveShoppingListByUser(u.getId()).orElseThrow().getId());

        l.setStatus(ShoppingListStatus.ACTIVE);
        dao.saveShoppingList(l);
        assertEquals(ShoppingListStatus.ACTIVE,
                dao.findActiveShoppingListByUser(u.getId()).orElseThrow().getStatus());

        ShoppingList newer = list(u, ShoppingListStatus.ACTIVE);
        assertEquals(newer.getId(), dao.findActiveShoppingListByUser(u.getId()).orElseThrow().getId());

        l.setStatus(ShoppingListStatus.COMPLETED);
        newer.setStatus(ShoppingListStatus.COMPLETED);
        dao.saveShoppingList(l);
        dao.saveShoppingList(newer);
        assertTrue(dao.findActiveShoppingListByUser(u.getId()).isEmpty());

        ShoppingList ghost = new ShoppingList(REF, u.getId());
        ghost.setId(99999);
        assertThrows(DataAccessException.class, () -> dao.saveShoppingList(ghost));
        assertThrows(IllegalArgumentException.class, () -> dao.saveShoppingList(null));
    }

    @Test
    void addAndRemoveShoppingListItemMergeAndOwnership() {
        User u = newUser(dao, "s2@x.it");
        User other = newUser(dao, "s3@x.it");
        Food f = food("TestSale");
        ShoppingList l = list(u, ShoppingListStatus.ACTIVE);

        ShoppingListItem a = new ShoppingListItem(2.0, 0, f.getId());
        dao.addShoppingListItem(u.getId(), l.getId(), a);
        assertTrue(a.getId() > 0);
        assertEquals(l.getId(), a.getShoppingListId());

        ShoppingListItem b = new ShoppingListItem(3.0, 0, f.getId());
        dao.addShoppingListItem(u.getId(), l.getId(), b);
        assertEquals(a.getId(), b.getId());
        List<ShoppingListItem> items = dao.findShoppingListItems(u.getId(), l.getId());
        assertEquals(1, items.size());
        assertEquals(5.0, items.get(0).getQuantityToBuy());

        assertThrows(DataAccessException.class, () -> dao.addShoppingListItem(other.getId(), l.getId(),
                new ShoppingListItem(1.0, 0, f.getId())));
        assertTrue(dao.findShoppingListItems(other.getId(), l.getId()).isEmpty());
        assertThrows(IllegalArgumentException.class, () -> dao.addShoppingListItem(u.getId(), l.getId(), null));

        assertFalse(dao.removeShoppingListItem(other.getId(), a.getId()));
        assertEquals(1L, count(db, "SELECT COUNT(*) FROM shopping_list_item"));
        assertTrue(dao.removeShoppingListItem(u.getId(), a.getId()));
        assertFalse(dao.removeShoppingListItem(u.getId(), a.getId()));
        assertEquals(0L, count(db, "SELECT COUNT(*) FROM shopping_list_item"));
    }

    @Test
    void checkoutIsAtomicAndStocksPantryMergingSameExpiry() {
        User u = newUser(dao, "c1@x.it");
        Food f1 = food("TestFarina");
        Food f2 = food("TestZucchero");
        PantryItem existing = new PantryItem(100.0, REF.plusDays(10), u.getId(), f1.getId());
        dao.savePantryItem(existing);
        ShoppingList l = list(u, ShoppingListStatus.ACTIVE);

        List<PantryItem> stock = List.of(
                new PantryItem(50.0, REF.plusDays(10), u.getId(), f1.getId()),  // stessa scadenza: somma
                new PantryItem(30.0, REF.plusDays(20), u.getId(), f1.getId()),  // scadenza diversa: nuova riga
                new PantryItem(70.0, REF.plusDays(5), u.getId(), f2.getId()));  // nuovo food

        dao.completeShoppingListCheckout(u.getId(), l.getId(), 12.34, stock, REF);

        assertEquals(ShoppingListStatus.COMPLETED, statusOf(l.getId()));
        List<PantryItem> pantry = dao.findPantryByUser(u.getId());
        assertEquals(3, pantry.size());
        assertEquals(150.0, pantry.stream().filter(p -> p.getId() == existing.getId()).findFirst().orElseThrow()
                .getQuantity());
        List<ExpenseRecord> expenses = dao.findExpensesByUser(u.getId());
        assertEquals(1, expenses.size());
        assertEquals(12.34, expenses.get(0).getAmount());
        assertEquals(Integer.valueOf(l.getId()), expenses.get(0).getShoppingListId());
        assertEquals(12.34, spent(u));
    }

    @Test
    void checkoutRejectsForeignAlreadyCompletedAndInvalidArguments() {
        User u = newUser(dao, "c2@x.it");
        User other = newUser(dao, "c3@x.it");
        ShoppingList l = list(u, ShoppingListStatus.ACTIVE);

        assertThrows(DataAccessException.class,
                () -> dao.completeShoppingListCheckout(other.getId(), l.getId(), 5.0, List.of(), REF));
        assertEquals(ShoppingListStatus.ACTIVE, statusOf(l.getId()));
        assertThrows(IllegalArgumentException.class,
                () -> dao.completeShoppingListCheckout(u.getId(), l.getId(), -1.0, List.of(), REF));
        assertThrows(IllegalArgumentException.class,
                () -> dao.completeShoppingListCheckout(u.getId(), l.getId(), 1.0, List.of(), null));

        dao.completeShoppingListCheckout(u.getId(), l.getId(), 5.0, null, REF);
        assertThrows(DataAccessException.class,
                () -> dao.completeShoppingListCheckout(u.getId(), l.getId(), 5.0, List.of(), REF));
        assertEquals(1, dao.findExpensesByUser(u.getId()).size());
        assertEquals(5.0, spent(u));
    }

    @Test
    void checkoutRollsBackEverythingOnMidwayFailure() {
        User u = newUser(dao, "c4@x.it");
        Food f = food("TestOlio");
        ShoppingList l = list(u, ShoppingListStatus.ACTIVE);
        PantryItem ok = new PantryItem(10.0, REF.plusDays(5), u.getId(), f.getId());
        PantryItem bad = new PantryItem(10.0, REF.plusDays(6), u.getId(), 99999); // FK violata

        assertThrows(DataAccessException.class,
                () -> dao.completeShoppingListCheckout(u.getId(), l.getId(), 9.99, List.of(ok, bad), REF));

        assertEquals(ShoppingListStatus.ACTIVE, statusOf(l.getId()));
        assertEquals(0L, count(db, "SELECT COUNT(*) FROM pantry_item"));
        assertEquals(0L, count(db, "SELECT COUNT(*) FROM expense_record"));
        assertEquals(0.0, spent(u));
    }

    private ShoppingListStatus statusOf(int listId) {
        // lettura tramite DAO: la lista non e' piu' "attiva" se COMPLETED, quindi si usa SQL di verifica
        long completed = count(db, "SELECT COUNT(*) FROM shopping_list WHERE id = " + listId
                + " AND status = 'COMPLETED'");
        return completed == 1 ? ShoppingListStatus.COMPLETED : ShoppingListStatus.ACTIVE;
    }

    // ---------------------------------------------------------------- economia

    @Test
    void saveExpenseRecordManualUpdatesBalanceAndOrdersDescending() {
        User u = newUser(dao, "e1@x.it");
        assertEquals(0.0, spent(u));

        ExpenseRecord first = new ExpenseRecord(REF, 10.5, 0, null);
        ExpenseRecord second = new ExpenseRecord(REF.plusDays(1), 4.25, 0, null);
        ExpenseRecord third = new ExpenseRecord(REF, 0.0, 0, null);
        dao.saveExpenseRecord(u.getId(), first);
        dao.saveExpenseRecord(u.getId(), second);
        dao.saveExpenseRecord(u.getId(), third);

        assertTrue(first.getId() > 0);
        assertTrue(first.getBalanceId() > 0);
        assertNull(first.getShoppingListId());
        assertEquals(14.75, spent(u));

        List<ExpenseRecord> all = dao.findExpensesByUser(u.getId());
        assertEquals(3, all.size());
        assertEquals(second.getId(), all.get(0).getId());   // data piu' recente
        assertEquals(third.getId(), all.get(1).getId());    // stessa data: id desc
        assertEquals(first.getId(), all.get(2).getId());
        assertTrue(all.get(0).isManual());
        assertThrows(IllegalArgumentException.class, () -> dao.saveExpenseRecord(u.getId(), null));
    }

    @Test
    void saveExpenseRecordLinkedChecksOwnershipAndRollsBackOnDuplicate() {
        User u = newUser(dao, "e2@x.it");
        User other = newUser(dao, "e3@x.it");
        ShoppingList l = list(u, ShoppingListStatus.ACTIVE);

        assertThrows(DataAccessException.class,
                () -> dao.saveExpenseRecord(other.getId(), new ExpenseRecord(REF, 5.0, 0, l.getId())));
        assertEquals(0.0, spent(other));

        dao.saveExpenseRecord(u.getId(), new ExpenseRecord(REF, 5.0, 0, l.getId()));
        assertEquals(5.0, spent(u));
        // shopping_list_id UNIQUE: secondo inserimento fallisce e il balance non cambia
        assertThrows(DataAccessException.class,
                () -> dao.saveExpenseRecord(u.getId(), new ExpenseRecord(REF, 7.0, 0, l.getId())));
        assertEquals(5.0, spent(u));
        assertEquals(1, dao.findExpensesByUser(u.getId()).size());
    }

    @Test
    void saveExpenseRecordFailsWhenUserHasNoBalanceAndExpensesAreIsolated() {
        User u = newUser(dao, "e4@x.it");
        User other = newUser(dao, "e5@x.it");
        dao.saveExpenseRecord(u.getId(), new ExpenseRecord(REF, 3.0, 0, null));
        assertTrue(dao.findExpensesByUser(other.getId()).isEmpty());
        assertThrows(DataAccessException.class,
                () -> dao.saveExpenseRecord(99999, new ExpenseRecord(REF, 3.0, 0, null)));
        assertEquals(1L, count(db, "SELECT COUNT(*) FROM expense_record"));
    }

    @Test
    void findBalanceByUserReturnsInitialZeroOrEmpty() {
        User u = newUser(dao, "b1@x.it");
        Optional<Balance> b = dao.findBalanceByUser(u.getId());
        assertTrue(b.isPresent());
        assertEquals(0.0, b.get().getTotalSpent());
        assertEquals(u.getId(), b.get().getUserId());
        assertTrue(b.get().getId() > 0);
        assertTrue(dao.findBalanceByUser(99999).isEmpty());
    }
}

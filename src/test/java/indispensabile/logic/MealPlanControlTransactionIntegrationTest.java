package indispensabile.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.inOrder;

import indispensabile.logic.exception.DataAccessException;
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
import indispensabile.model.enums.UnitType;
import indispensabile.persistence.DBConnection;
import indispensabile.persistence.InDispensabileDAO;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

/**
 * Integrazione H2 pulita (schema.sql) di {@link MealPlanControl#recordMealConsumption}: atomicita' ACID
 * (ODG_01 / RNF_R_01) del consumo pasto con Observer Pantry poi ShoppingList.
 *
 * <p>Category Partition:
 * <ul>
 *   <li>esito: commit completo | errore dopo markMealConsumed e dopo i due observer (rollback totale)
 *       | errore nell'observer Pantry dopo il mark (rollback)</li>
 *   <li>dispensa: ingrediente esaurito (delete + auto-aggiunta in lista) | ingrediente scalato (update)</li>
 *   <li>ordine observer: Pantry (1) prima di ShoppingList (2), verificato con Mockito inOrder su spy</li>
 * </ul>
 */
class MealPlanControlTransactionIntegrationTest {

    private static final LocalDate REF = LocalDate.of(2030, 6, 10);
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2030-06-10T10:00:00Z"), ZoneOffset.UTC);
    private static final double DEPLETED_QTY = 2.0;
    private static final double SCALED_QTY = 3.0;

    private InDispensabileDAO dao;
    private User user;
    private Food depleted;
    private Food scaled;
    private Meal meal;
    private ShoppingList list;
    private PantryControl pantryControl;
    private ShoppingListControl shoppingControl;
    private MealPlanControl control;

    @BeforeEach
    void setUp() {
        String url = "jdbc:h2:mem:t" + UUID.randomUUID().toString().replace("-", "")
                + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1";
        dao = new InDispensabileDAO(new DBConnection(url, "sa", ""));
        user = new User("mario", "tx@example.com", "P4ssw0rd45!");
        dao.saveUser(user);
        depleted = new Food("TxFarina", FoodCategory.OTHER, UnitType.GRAMS, 100.0);
        scaled = new Food("TxLatte", FoodCategory.OTHER, UnitType.GRAMS, 50.0);
        dao.saveFood(depleted);
        dao.saveFood(scaled);

        WeeklyMenu w = new WeeklyMenu(REF, REF.plusDays(6), "OMNIVORE", user.getId());
        DayOfWeek[] days = DayOfWeek.values();
        for (int i = 0; i < 14; i++) {
            Meal m = new Meal("Piatto" + i, "procedura", 500.0, days[(i / 2) % 7],
                    i % 2 == 0 ? MealType.LUNCH : MealType.DINNER);
            m.addIngredient(new RecipeIngredient(DEPLETED_QTY, 0, depleted.getId()));
            m.addIngredient(new RecipeIngredient(SCALED_QTY, 0, scaled.getId()));
            w.getMeals().add(m);
        }
        dao.saveWeeklyMenu(w, null);
        meal = dao.findActiveWeeklyMenuByUser(user.getId(), REF).orElseThrow().getMeals().get(0);

        dao.savePantryItem(new PantryItem(DEPLETED_QTY, REF.plusDays(5), user.getId(), depleted.getId()));
        dao.savePantryItem(new PantryItem(10.0, REF.plusDays(6), user.getId(), scaled.getId()));
        list = new ShoppingList(REF, user.getId());
        dao.saveShoppingList(list);

        pantryControl = new PantryControl(dao, CLOCK);
        shoppingControl = new ShoppingListControl(dao, CLOCK);
        control = new MealPlanControl(dao, mock(AIPlanningFacade.class), CLOCK);
    }

    private void attachDefaultObservers() {
        control.attach(pantryControl);
        control.attach(shoppingControl);
    }

    private boolean consumed() {
        return dao.findMealById(meal.getId(), user.getId()).orElseThrow().isConsumed();
    }

    private double pantryQty(int foodId) {
        return dao.findPantryByUser(user.getId()).stream()
                .filter(p -> p.getFoodId() == foodId).mapToDouble(PantryItem::getQuantity).sum();
    }

    private long pantryRows() {
        return dao.findPantryByUser(user.getId()).size();
    }

    @Test
    void happyPathCommitsMealPantryAndShoppingListTogether() {
        attachDefaultObservers();
        Meal input = new Meal();
        input.setId(meal.getId());

        control.recordMealConsumption(user.getId(), input);

        assertTrue(input.isConsumed());
        assertTrue(consumed());
        assertEquals(0.0, pantryQty(depleted.getId()));
        assertEquals(1, pantryRows());
        assertEquals(10.0 - SCALED_QTY, pantryQty(scaled.getId()));
        List<ShoppingListItem> items = dao.findShoppingListItems(user.getId(), list.getId());
        assertEquals(1, items.size());
        assertEquals(depleted.getId(), items.get(0).getFoodId());
        assertEquals(DEPLETED_QTY, items.get(0).getQuantityToBuy());
    }

    @Test
    void failureAfterAllObserversRollsBackEverything() {
        attachDefaultObservers();
        control.attach(m -> {
            throw new DataAccessException("errore simulato dopo i due observer");
        });

        DataAccessException e = assertThrows(DataAccessException.class,
                () -> control.recordMealConsumption(user.getId(), refMeal()));

        assertEquals(MealPlanControl.DB_ERROR_MESSAGE, e.getMessage());
        assertUnchanged();
    }

    @Test
    void failureInPantryObserverAfterMarkRollsBackMealFlag() {
        control.attach(new FailingTransactionalObserver());
        control.attach(shoppingControl);

        assertThrows(DataAccessException.class, () -> control.recordMealConsumption(user.getId(), refMeal()));

        assertUnchanged();
    }

    @Test
    void failureAfterPantryUpdatedBeforeShoppingRollsBackPantryChanges() {
        control.attach(pantryControl);
        control.attach(new FailingTransactionalObserver());
        control.attach(shoppingControl);

        assertThrows(DataAccessException.class, () -> control.recordMealConsumption(user.getId(), refMeal()));

        assertUnchanged();
    }

    @Test
    void observersAreNotifiedInRegistrationOrderPantryThenShopping() throws Exception {
        PantryControl pantrySpy = spy(pantryControl);
        ShoppingListControl shoppingSpy = spy(shoppingControl);
        control.attach(pantrySpy);
        control.attach(shoppingSpy);

        control.recordMealConsumption(user.getId(), refMeal());

        InOrder order = inOrder(pantrySpy, shoppingSpy);
        order.verify(pantrySpy).update(any(MealConsumptionContext.class), any(Meal.class));
        order.verify(shoppingSpy).update(any(MealConsumptionContext.class), any(Meal.class));
        assertTrue(consumed());
    }

    @Test
    void secondConsumptionAfterRollbackSucceeds() {
        attachDefaultObservers();
        control.attach(m -> {
            throw new DataAccessException("errore simulato");
        });
        assertThrows(DataAccessException.class, () -> control.recordMealConsumption(user.getId(), refMeal()));
        assertFalse(consumed());

        MealPlanControl clean = new MealPlanControl(dao, mock(AIPlanningFacade.class), CLOCK);
        clean.attach(pantryControl);
        clean.attach(shoppingControl);
        clean.recordMealConsumption(user.getId(), refMeal());
        assertTrue(consumed());
    }

    private Meal refMeal() {
        Meal m = new Meal();
        m.setId(meal.getId());
        return m;
    }

    private void assertUnchanged() {
        assertFalse(consumed());
        assertEquals(DEPLETED_QTY, pantryQty(depleted.getId()));
        assertEquals(10.0, pantryQty(scaled.getId()));
        assertEquals(2, pantryRows());
        assertTrue(dao.findShoppingListItems(user.getId(), list.getId()).isEmpty());
    }

    /** Observer transazionale che fallisce con errore SQL dopo che il mark (e forse Pantry) sono stati scritti. */
    private static final class FailingTransactionalObserver implements TransactionalObserver {
        @Override
        public void update(MealConsumptionContext ctx, Meal meal) throws java.sql.SQLException {
            throw new java.sql.SQLException("errore SQL simulato");
        }

        @Override
        public void update(Meal meal) {
            throw new UnsupportedOperationException();
        }
    }
}

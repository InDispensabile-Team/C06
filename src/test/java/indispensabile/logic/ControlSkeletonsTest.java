package indispensabile.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import indispensabile.model.Meal;
import indispensabile.persistence.InDispensabileDAO;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

/**
 * Smoke test degli scheletri Onda 1: validazione costruttori, marker TODO e ruoli Observer/Subject.
 */
class ControlSkeletonsTest {

    private final InDispensabileDAO dao = mock(InDispensabileDAO.class);
    private final AIEngine engine = mock(AIEngine.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    private final AuthProfileControl auth = new AuthProfileControl(dao, clock);
    private final PantryControl pantry = new PantryControl(dao, clock);
    private final ShoppingListControl shopping = new ShoppingListControl(dao, clock);
    private final EconomicControl economic = new EconomicControl(dao, clock);
    private final AIPlanningFacade facade = new AIPlanningFacade(auth, pantry, engine, dao, clock);
    private final MealPlanControl mealPlan = new MealPlanControl(dao, facade, clock);

    private static void assertTodo(org.junit.jupiter.api.function.Executable e) {
        UnsupportedOperationException ex = assertThrows(UnsupportedOperationException.class, e);
        assertEquals("TODO Onda 1", ex.getMessage());
    }

    @Test
    void constructorsRejectNull() {
        assertThrows(IllegalArgumentException.class, () -> new AuthProfileControl(null, clock));
        assertThrows(IllegalArgumentException.class, () -> new AuthProfileControl(dao, null));
        assertThrows(IllegalArgumentException.class, () -> new PantryControl(null, clock));
        assertThrows(IllegalArgumentException.class, () -> new PantryControl(dao, null));
        assertThrows(IllegalArgumentException.class, () -> new ShoppingListControl(null, clock));
        assertThrows(IllegalArgumentException.class, () -> new ShoppingListControl(dao, null));
        assertThrows(IllegalArgumentException.class, () -> new EconomicControl(null, clock));
        assertThrows(IllegalArgumentException.class, () -> new EconomicControl(dao, null));
        assertThrows(IllegalArgumentException.class, () -> new AIPlanningFacade(null, pantry, engine, dao, clock));
        assertThrows(IllegalArgumentException.class, () -> new AIPlanningFacade(auth, null, engine, dao, clock));
        assertThrows(IllegalArgumentException.class, () -> new AIPlanningFacade(auth, pantry, null, dao, clock));
        assertThrows(IllegalArgumentException.class, () -> new AIPlanningFacade(auth, pantry, engine, null, clock));
        assertThrows(IllegalArgumentException.class, () -> new AIPlanningFacade(auth, pantry, engine, dao, null));
        assertThrows(IllegalArgumentException.class, () -> new MealPlanControl(null, facade, clock));
        assertThrows(IllegalArgumentException.class, () -> new MealPlanControl(dao, null, clock));
        assertThrows(IllegalArgumentException.class, () -> new MealPlanControl(dao, facade, null));
    }

    @Test
    void methodsAreTodo() {
        assertTodo(() -> auth.login("a@b.it", "x"));
        assertTodo(() -> auth.getUserAllergens(1));
        assertTodo(() -> pantry.getAvailableStock(1));
        assertTodo(() -> pantry.update(new Meal()));
        assertTodo(() -> shopping.getActiveShoppingList(1));
        assertTodo(() -> shopping.update(new Meal()));
        assertTodo(() -> economic.recordExpense(1, 1.0, null));
        assertTodo(() -> economic.getBalance(1));
        assertTodo(() -> facade.generateWeeklyPlan(1));
        assertTodo(() -> mealPlan.generateWeeklyPlan(1));
        assertTodo(() -> mealPlan.recordMealConsumption(1, new indispensabile.model.Meal(), null));
    }

    @Test
    void observerAndSubjectRoles() {
        assertInstanceOf(Observer.class, pantry);
        assertInstanceOf(Observer.class, shopping);
        assertInstanceOf(Subject.class, mealPlan);
    }
}

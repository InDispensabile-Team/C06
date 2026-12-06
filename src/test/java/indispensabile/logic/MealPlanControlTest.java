package indispensabile.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.Food;
import indispensabile.model.Meal;
import indispensabile.model.PantryItem;
import indispensabile.model.RecipeIngredient;
import indispensabile.model.WeeklyMenu;
import indispensabile.model.enums.DayOfWeek;
import indispensabile.model.enums.FoodCategory;
import indispensabile.model.enums.MealType;
import indispensabile.model.enums.UnitType;
import indispensabile.persistence.InDispensabileDAO;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

/**
 * Test di {@link MealPlanControl} (DAO e observer mockati; la transazione reale e' coperta dai test H2).
 *
 * <p>Category Partition (recordMealConsumption):
 * <ul>
 *   <li>userId: &lt;= 0 (boundary 0) | &gt; 0.</li>
 *   <li>Pasto: null | gia' consumato | inesistente/non dell'utente | valido.</li>
 *   <li>Dosi rettificate: null | vuota | valide | 0 (boundary) | negativa | NaN | valore null.</li>
 *   <li>Dispensa: ingredienti presenti | un ingrediente assente (o a quantita' 0).</li>
 *   <li>DB: ok | DataAccessException (messaggio esatto "Errore di aggiornamento dispensa: riprovare").</li>
 *   <li>Transazione: una sola executeInTransaction; mark e observer sulla stessa Connection.</li>
 *   <li>Observer: ordine attach rispettato (Pantry prima di ShoppingList); notifica dopo markMealConsumed.</li>
 * </ul>
 */
class MealPlanControlTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-01-01T10:00:00Z"), ZoneOffset.UTC);
    private static final int USER = 7;

    private InDispensabileDAO dao;
    private Connection conn;
    private AIPlanningFacade facade;
    private MealPlanControl control;
    private PantryControl pantry;
    private ShoppingListControl shopping;

    private static Meal storedMeal(int id) {
        Meal m = new Meal("Pasta e latte", "proc", 300, DayOfWeek.MONDAY, MealType.LUNCH);
        m.setId(id);
        RecipeIngredient a = new RecipeIngredient(2.0, id, 11);
        RecipeIngredient b = new RecipeIngredient(3.0, id, 12);
        m.addIngredient(a);
        m.addIngredient(b);
        return m;
    }

    private static PantryItem stock(int id, int foodId, double qty) {
        PantryItem p = new PantryItem(qty, LocalDate.of(2026, 2, 1), USER, foodId);
        p.setId(id);
        Food f = new Food("f" + foodId, FoodCategory.OTHER, UnitType.GRAMS, 1);
        f.setId(foodId);
        p.setFood(f);
        return p;
    }

    @BeforeEach
    void setUp() throws Exception {
        dao = mock(InDispensabileDAO.class);
        conn = mock(Connection.class);
        when(dao.executeInTransaction(any())).thenAnswer(
                inv -> ((InDispensabileDAO.SqlFunction<?>) inv.getArgument(0)).apply(conn));
        facade = mock(AIPlanningFacade.class);
        control = new MealPlanControl(dao, facade, CLOCK);
        pantry = mock(PantryControl.class);
        shopping = mock(ShoppingListControl.class);
        control.attach(pantry);
        control.attach(shopping);
        when(dao.findMealById(5, USER)).thenReturn(Optional.of(storedMeal(5)));
        when(dao.findPantryByUser(USER)).thenReturn(List.of(stock(1, 11, 10), stock(2, 12, 10)));
        when(dao.markMealConsumed(conn, 5, USER)).thenReturn(true);
    }

    private static Meal ref(int id) {
        Meal m = new Meal();
        m.setId(id);
        return m;
    }

    private static void verifyNoTransaction(InDispensabileDAO dao) {
        verify(dao, never()).executeInTransaction(any());
    }

    @Test
    void generateDelegatesToFacade() {
        CompletableFuture<WeeklyMenu> f = new CompletableFuture<>();
        when(facade.generateWeeklyPlan(USER)).thenReturn(f);
        when(facade.generateWeeklyPlan(USER, "VEGAN", "x")).thenReturn(f);
        assertSame(f, control.generateWeeklyPlan(USER));
        assertSame(f, control.generateWeeklyPlan(USER, "VEGAN", "x"));
    }

    @Test
    void dietCodesDelegatedAndActiveMenuUsesClock() {
        when(facade.getDietStyleCodes()).thenReturn(List.of("OMNIVORE"));
        assertEquals(List.of("OMNIVORE"), control.getDietStyleCodes());
        WeeklyMenu menu = new WeeklyMenu();
        when(dao.findActiveWeeklyMenuByUser(USER, LocalDate.of(2026, 1, 1))).thenReturn(Optional.of(menu));
        assertSame(menu, control.getActiveWeeklyMenu(USER).orElseThrow());
        assertThrows(ValidationException.class, () -> control.getActiveWeeklyMenu(0));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -3})
    void invalidUserRejected(int userId) {
        assertThrows(ValidationException.class, () -> control.recordMealConsumption(userId, ref(5)));
        verifyNoTransaction(dao);
    }

    @Test
    void nullAndAlreadyConsumedMealRejected() {
        assertEquals(MealPlanControl.INVALID_MEAL_MESSAGE,
                assertThrows(ValidationException.class, () -> control.recordMealConsumption(USER, null)).getMessage());
        Meal consumed = ref(5);
        consumed.setConsumed(true);
        assertEquals(MealPlanControl.ALREADY_CONSUMED_MESSAGE,
                assertThrows(ValidationException.class, () -> control.recordMealConsumption(USER, consumed)).getMessage());
        Meal stored = storedMeal(5);
        stored.setConsumed(true);
        when(dao.findMealById(5, USER)).thenReturn(Optional.of(stored));
        assertThrows(ValidationException.class, () -> control.recordMealConsumption(USER, ref(5)));
        verifyNoTransaction(dao);
    }

    @Test
    void mealOfAnotherUserOrMissingRejected() {
        when(dao.findMealById(99, USER)).thenReturn(Optional.empty());
        assertEquals(MealPlanControl.INVALID_MEAL_MESSAGE,
                assertThrows(ValidationException.class, () -> control.recordMealConsumption(USER, ref(99))).getMessage());
        // id non valido: il DAO non trova nulla da marcare
        assertThrows(ValidationException.class, () -> control.recordMealConsumption(USER, ref(0)));
    }

    @Test
    void invalidRectifiedDosesRejected() {
        for (Double bad : new Double[] {0.0, -1.0, Double.NaN, Double.POSITIVE_INFINITY, null}) {
            Map<Integer, Double> doses = new HashMap<>();
            doses.put(11, bad);
            assertEquals(MealPlanControl.INVALID_DOSE_MESSAGE,
                    assertThrows(ValidationException.class,
                            () -> control.recordMealConsumption(USER, ref(5), doses)).getMessage());
        }
        verifyNoTransaction(dao);
    }

    @Test
    void missingIngredientRejectedWithExactMessage() {
        when(dao.findPantryByUser(USER)).thenReturn(List.of(stock(1, 11, 10), stock(2, 12, 0)));
        ValidationException e = assertThrows(ValidationException.class,
                () -> control.recordMealConsumption(USER, ref(5)));
        assertEquals("Impossibile recuperare gli ingredienti: verificare la dispensa", e.getMessage());
        verifyNoTransaction(dao);
    }

    @Test
    void successMarksConsumedThenNotifiesInOrderInsideOneTransaction() throws Exception {
        Meal m = ref(5);
        control.recordMealConsumption(USER, m);
        assertTrue(m.isConsumed());
        InOrder order = inOrder(dao, pantry, shopping);
        order.verify(dao).executeInTransaction(any());
        order.verify(dao).markMealConsumed(conn, 5, USER);
        order.verify(pantry).update(any(MealConsumptionContext.class), any(Meal.class));
        order.verify(shopping).update(any(MealConsumptionContext.class), any(Meal.class));
        verify(dao, times(1)).executeInTransaction(any());
    }

    @Test
    void observersReceiveTransactionConnectionAndUser() throws Exception {
        control.recordMealConsumption(USER, ref(5));
        ArgumentCaptor<MealConsumptionContext> ctx = ArgumentCaptor.forClass(MealConsumptionContext.class);
        verify(pantry).update(ctx.capture(), any(Meal.class));
        assertSame(conn, ctx.getValue().getConnection());
        assertEquals(USER, ctx.getValue().getUserId());
    }

    @Test
    void rectifiedDosesArePushedToObserversWithoutChangingStoredMeal() throws Exception {
        Map<Integer, Double> doses = Map.of(11, 0.5);
        control.recordMealConsumption(USER, ref(5), doses);
        ArgumentCaptor<Meal> captor = ArgumentCaptor.forClass(Meal.class);
        verify(pantry).update(any(MealConsumptionContext.class), captor.capture());
        List<RecipeIngredient> ing = captor.getValue().getIngredients();
        assertEquals(0.5, ing.get(0).getRequiredQuantity());
        assertEquals(3.0, ing.get(1).getRequiredQuantity());
        assertEquals(5, captor.getValue().getId());
        assertTrue(captor.getValue().isConsumed());
    }

    @Test
    void observerValidationFailureStopsLaterObservers() throws Exception {
        doThrow(new ValidationException("x")).when(pantry)
                .update(any(MealConsumptionContext.class), any(Meal.class));
        assertThrows(ValidationException.class, () -> control.recordMealConsumption(USER, ref(5)));
        verify(shopping, never()).update(any(MealConsumptionContext.class), any(Meal.class));
    }

    @Test
    void dbErrorsAreMappedToExactMessage() throws Exception {
        doThrow(new DataAccessException("sql")).when(dao).markMealConsumed(conn, 5, USER);
        DataAccessException e = assertThrows(DataAccessException.class,
                () -> control.recordMealConsumption(USER, ref(5)));
        assertEquals("Errore di aggiornamento dispensa: riprovare", e.getMessage());

        doReturn(true).when(dao).markMealConsumed(conn, 5, USER);
        doThrow(new DataAccessException("sql")).when(shopping)
                .update(any(MealConsumptionContext.class), any(Meal.class));
        DataAccessException e2 = assertThrows(DataAccessException.class,
                () -> control.recordMealConsumption(USER, ref(5)));
        assertEquals(MealPlanControl.DB_ERROR_MESSAGE, e2.getMessage());
    }

    @Test
    void failedConsumptionDoesNotMarkInputMealConsumed() throws Exception {
        doThrow(new DataAccessException("sql")).when(shopping)
                .update(any(MealConsumptionContext.class), any(Meal.class));
        Meal m = ref(5);
        assertThrows(DataAccessException.class, () -> control.recordMealConsumption(USER, m));
        assertFalse(m.isConsumed());
    }

    @Test
    void mealWithoutIngredientsSkipsPantryCheck() throws Exception {
        Meal empty = storedMeal(5);
        empty.setIngredients(List.of());
        when(dao.findMealById(5, USER)).thenReturn(Optional.of(empty));
        control.recordMealConsumption(USER, ref(5));
        verify(dao, never()).findPantryByUser(anyInt());
        verify(dao).markMealConsumed(conn, 5, USER);
    }

    @Test
    void detachStopsNotification() throws Exception {
        control.detach(shopping);
        control.recordMealConsumption(USER, ref(5));
        verify(shopping, never()).update(any(MealConsumptionContext.class), any(Meal.class));
    }

    @Test
    void attachIsIdempotent() throws Exception {
        control.attach(pantry);
        control.recordMealConsumption(USER, ref(5));
        verify(pantry, times(1)).update(any(MealConsumptionContext.class), any(Meal.class));
    }

    @Test
    void nonTransactionalObserverIsStillNotifiedWithUserBound() {
        NotifyingUserAware aware = mock(NotifyingUserAware.class, org.mockito.Mockito.withSettings()
                .extraInterfaces(Observer.class));
        control.attach((Observer) aware);
        control.recordMealConsumption(USER, ref(5));
        verify(aware).bindNotifyingUser(USER);
        verify((Observer) aware).update(any(Meal.class));
        verify(aware).clearNotifyingUser();
    }

    @Test
    void sqlExceptionFromObserverPropagatesToTransactionBoundary() throws Exception {
        doThrow(new SQLException("boom")).when(pantry).update(any(MealConsumptionContext.class), any(Meal.class));
        // il mock del DAO non converte SQLException: il vero DAO la trasforma in DataAccessException
        assertThrows(SQLException.class, () -> control.recordMealConsumption(USER, ref(5)));
    }

    @Test
    void profileDietAndPantryCountDelegateToFacade() {
        when(facade.getProfileDiet(USER)).thenReturn("VEGAN");
        when(facade.countAvailablePantryItems(USER)).thenReturn(3);
        assertEquals("VEGAN", control.getProfileDiet(USER));
        assertEquals(3, control.getPantryItemCount(USER));
        assertThrows(ValidationException.class, () -> control.getProfileDiet(0));
        assertThrows(ValidationException.class, () -> control.getPantryItemCount(0));
    }
}

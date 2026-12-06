package indispensabile.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.Allergen;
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
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

/**
 * Test di {@link AIPlanningFacade}.
 *
 * <p>Category Partition:
 * <ul>
 *   <li>userId: &lt;= 0 (boundary 0, -1) | &gt; 0.</li>
 *   <li>dietPreference: valida (in diets.json) | non valida | null.</li>
 *   <li>Allergeni nel piano IA: nessuno | risolti al 1o retry | risolti all'ultimo retry (3o) |
 *       persistenti dopo MAX_RETRIES (nessun salvataggio).</li>
 *   <li>Numero pasti restituiti: 14 | diverso da 14.</li>
 *   <li>Esiti: successo | DataAccessException del DAO | timeout IA.</li>
 * </ul>
 */
class AIPlanningFacadeTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-01-01T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate TODAY = LocalDate.of(2026, 1, 1);

    private InDispensabileDAO dao;
    private AuthProfileControl auth;
    private PantryControl pantryControl;
    private AIEngine engine;
    private AIPlanningFacade facade;
    private List<PantryItem> pantry;

    private static Food food(int id, String name) {
        Food f = new Food(name, FoodCategory.OTHER, UnitType.GRAMS, 1.0);
        f.setId(id);
        return f;
    }

    private static Meal meal(int idx, Food f) {
        Meal m = new Meal("Piatto " + idx, "proc", 100, DayOfWeek.values()[idx / 2],
                idx % 2 == 0 ? MealType.LUNCH : MealType.DINNER);
        RecipeIngredient ing = new RecipeIngredient(1.0, 0, f.getId());
        ing.setFood(f);
        m.addIngredient(ing);
        return m;
    }

    private static List<Meal> plan(Food f) {
        List<Meal> l = new ArrayList<>();
        for (int i = 0; i < 14; i++) {
            l.add(meal(i, f));
        }
        return l;
    }

    @BeforeEach
    void setUp() {
        dao = mock(InDispensabileDAO.class);
        auth = mock(AuthProfileControl.class);
        pantryControl = mock(PantryControl.class);
        engine = mock(AIEngine.class);
        facade = new AIPlanningFacade(auth, pantryControl, engine, dao, CLOCK, Runnable::run, 5);
        PantryItem p = new PantryItem(10, TODAY.plusDays(1), 7, 1);
        p.setId(100);
        p.setFood(food(1, "Pasta"));
        PantryItem p2 = new PantryItem(5, TODAY.plusDays(30), 7, 2);
        p2.setId(101);
        p2.setFood(food(2, "Latte"));
        pantry = List.of(p, p2);
        when(auth.isValidDietStyle("OMNIVORE")).thenReturn(true);
        when(pantryControl.getAvailableStock(7)).thenReturn(pantry);
        when(auth.getUserAllergens(7)).thenReturn(List.of(new Allergen("Arachidi", 7)));
    }

    private WeeklyMenu get(CompletableFuture<WeeklyMenu> f) throws Exception {
        return f.get(5, TimeUnit.SECONDS);
    }

    private static Throwable failure(CompletableFuture<?> f) {
        ExecutionException e = assertThrows(ExecutionException.class, () -> f.get(5, TimeUnit.SECONDS));
        return e.getCause();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void invalidUserFailsWithoutTouchingDependencies(int userId) {
        assertInstanceOf(ValidationException.class, failure(facade.generateWeeklyPlan(userId, "OMNIVORE", null)));
        verify(engine, never()).generateWeeklyMeals(any(), any(), any(), any());
    }

    @Test
    void unknownOrNullDietFails() {
        assertInstanceOf(ValidationException.class, failure(facade.generateWeeklyPlan(7, "PALEO", null)));
        indispensabile.model.User u = new indispensabile.model.User();
        u.setDietPreference("PALEO");
        when(auth.getDietaryProfile(7)).thenReturn(u);
        assertInstanceOf(ValidationException.class, failure(facade.generateWeeklyPlan(7, null, null)));
    }

    @Test
    void dietCatalogErrorIsPropagated() {
        when(auth.isValidDietStyle("X")).thenThrow(new DataAccessException("diets.json non trovato"));
        assertInstanceOf(DataAccessException.class, failure(facade.generateWeeklyPlan(7, "X", null)));
    }

    @Test
    void successSavesFourteenMealsOnce() throws Exception {
        when(engine.generateWeeklyMeals(eq("OMNIVORE"), eq(pantry), anyList(), isNull())).thenReturn(plan(food(1, "Pasta")));
        WeeklyMenu menu = get(facade.generateWeeklyPlan(7, "OMNIVORE", null));
        assertEquals(14, menu.getMeals().size());
        assertEquals(7, menu.getUserId());
        assertEquals(TODAY, menu.getStartDate());
        assertEquals(TODAY.plusDays(6), menu.getEndDate());
        ArgumentCaptor<List<Integer>> ids = ArgumentCaptor.forClass(List.class);
        verify(dao, times(1)).saveWeeklyMenu(any(WeeklyMenu.class), ids.capture());
        assertEquals(List.of(100), ids.getValue());
        verify(engine, never()).replaceMeal(any(), anyString(), anyList(), anyList(), any());
    }

    @Test
    void singleArgumentUsesDefaultDiet() throws Exception {
        when(engine.generateWeeklyMeals(eq("OMNIVORE"), anyList(), anyList(), any())).thenReturn(plan(food(1, "Pasta")));
        assertEquals(14, get(facade.generateWeeklyPlan(7)).getMeals().size());
    }

    @Test
    void allergenMealIsReplacedWithinRetries() throws Exception {
        List<Meal> bad = plan(food(1, "Pasta"));
        bad.set(5, meal(5, food(2, "Burro di arachidi")));
        when(engine.generateWeeklyMeals(anyString(), anyList(), anyList(), any())).thenReturn(bad);
        // 1o retry ancora allergenico, 2o retry pulito
        when(engine.replaceMeal(any(), anyString(), anyList(), anyList(), any()))
                .thenReturn(meal(5, food(3, "Arachidi tostate")))
                .thenReturn(meal(5, food(1, "Pasta")));
        WeeklyMenu menu = get(facade.generateWeeklyPlan(7, "OMNIVORE", null));
        verify(engine, times(2)).replaceMeal(any(), anyString(), anyList(), anyList(), any());
        assertEquals("Piatto 5", menu.getMeals().get(5).getName());
        verify(dao).saveWeeklyMenu(any(), anyList());
    }

    @Test
    void allergenResolvedAtLastRetryStillSaves() throws Exception {
        List<Meal> bad = plan(food(1, "Pasta"));
        bad.set(0, meal(0, food(2, "Arachidi")));
        when(engine.generateWeeklyMeals(anyString(), anyList(), anyList(), any())).thenReturn(bad);
        when(engine.replaceMeal(any(), anyString(), anyList(), anyList(), any()))
                .thenReturn(meal(0, food(2, "Arachidi")))
                .thenReturn(meal(0, food(2, "Arachidi")))
                .thenReturn(meal(0, food(1, "Pasta")));
        get(facade.generateWeeklyPlan(7, "OMNIVORE", null));
        verify(engine, times(AIPlanningFacade.MAX_RETRIES)).replaceMeal(any(), anyString(), anyList(), anyList(), any());
        verify(dao).saveWeeklyMenu(any(), anyList());
    }

    @Test
    void persistentAllergenAfterMaxRetriesIsRejectedAndNotSaved() {
        List<Meal> bad = plan(food(1, "Pasta"));
        bad.set(0, meal(0, food(2, "Arachidi")));
        when(engine.generateWeeklyMeals(anyString(), anyList(), anyList(), any())).thenReturn(bad);
        when(engine.replaceMeal(any(), anyString(), anyList(), anyList(), any()))
                .thenReturn(meal(0, food(2, "Arachidi")));
        Throwable t = failure(facade.generateWeeklyPlan(7, "OMNIVORE", null));
        assertInstanceOf(ValidationException.class, t);
        verify(engine, times(AIPlanningFacade.MAX_RETRIES)).replaceMeal(any(), anyString(), anyList(), anyList(), any());
        verify(dao, never()).saveWeeklyMenu(any(), anyList());
    }

    @Test
    void temporaryExclusionsAreEnforcedToo() {
        when(engine.generateWeeklyMeals(anyString(), anyList(), anyList(), any())).thenReturn(plan(food(1, "Pasta")));
        Throwable t = failure(facade.generateWeeklyPlan(7, "OMNIVORE", "pasta"));
        assertInstanceOf(ValidationException.class, t);
    }

    @Test
    void replaceReturningNullIsRejected() {
        List<Meal> bad = plan(food(1, "Pasta"));
        bad.set(0, meal(0, food(2, "Arachidi")));
        when(engine.generateWeeklyMeals(anyString(), anyList(), anyList(), any())).thenReturn(bad);
        assertInstanceOf(ValidationException.class, failure(facade.generateWeeklyPlan(7, "OMNIVORE", null)));
    }

    @Test
    void wrongMealCountIsRejected() {
        when(engine.generateWeeklyMeals(anyString(), anyList(), anyList(), any()))
                .thenReturn(plan(food(1, "Pasta")).subList(0, 13));
        assertInstanceOf(ValidationException.class, failure(facade.generateWeeklyPlan(7, "OMNIVORE", null)));
        verify(dao, never()).saveWeeklyMenu(any(), anyList());
    }

    @Test
    void daoFailureIsPropagatedAsDataAccessException() {
        when(engine.generateWeeklyMeals(anyString(), anyList(), anyList(), any())).thenReturn(plan(food(1, "Pasta")));
        org.mockito.Mockito.doThrow(new DataAccessException("db")).when(dao).saveWeeklyMenu(any(), anyList());
        assertInstanceOf(DataAccessException.class, failure(facade.generateWeeklyPlan(7, "OMNIVORE", null)));
    }

    @Test
    void unexpectedEngineErrorIsWrappedAsDataAccessException() {
        when(engine.generateWeeklyMeals(anyString(), anyList(), anyList(), any())).thenThrow(new IllegalStateException("x"));
        assertInstanceOf(DataAccessException.class, failure(facade.generateWeeklyPlan(7, "OMNIVORE", null)));
    }

    @Test
    void slowEngineTimesOut() throws Exception {
        AIPlanningFacade slow = new AIPlanningFacade(auth, pantryControl, engine, dao, CLOCK,
                r -> new Thread(r).start(), 1);
        when(engine.generateWeeklyMeals(anyString(), anyList(), anyList(), any())).thenAnswer(inv -> {
            Thread.sleep(3000);
            return plan(food(1, "Pasta"));
        });
        CompletableFuture<WeeklyMenu> f = slow.generateWeeklyPlan(7, "OMNIVORE", null);
        Throwable t = assertThrows(ExecutionException.class, () -> f.get(5, TimeUnit.SECONDS)).getCause();
        assertInstanceOf(DataAccessException.class, t);
        assertEquals(AIPlanningFacade.TIMEOUT_MESSAGE, t.getMessage());
        verify(dao, never()).saveWeeklyMenu(any(), anyList());
    }

    @Test
    void timeoutConstantIsBelowThirtySeconds() {
        assertTrue(AIPlanningFacade.TIMEOUT_SECONDS < 30);
        assertThrows(IllegalArgumentException.class,
                () -> new AIPlanningFacade(auth, pantryControl, engine, dao, CLOCK, null, 1));
        assertThrows(IllegalArgumentException.class,
                () -> new AIPlanningFacade(auth, pantryControl, engine, dao, CLOCK, Runnable::run, 0));
    }

    @Test
    void dietCodesAreDelegatedToAuthControl() {
        when(auth.getDietStyleCodes()).thenReturn(List.of("OMNIVORE"));
        assertEquals(List.of("OMNIVORE"), facade.getDietStyleCodes());
    }

    @Test
    void joinStyleFailureUnwrapsToDomainException() {
        CompletableFuture<WeeklyMenu> f = facade.generateWeeklyPlan(0, "OMNIVORE", null);
        CompletionException e = assertThrows(CompletionException.class, f::join);
        assertInstanceOf(ValidationException.class, e.getCause());
    }

    // Category Partition dispensa: 0 alimenti | 1 alimento (sotto soglia) | 2 alimenti = boundary (accettato)
    @ParameterizedTest
    @ValueSource(ints = {0, 1})
    void pantryBelowMinimumBlocksGenerationWithoutSaving(int size) {
        when(pantryControl.getAvailableStock(7)).thenReturn(pantry.subList(0, size));
        Throwable t = failure(facade.generateWeeklyPlan(7, "OMNIVORE", null));
        assertInstanceOf(ValidationException.class, t);
        assertEquals(AIPlanningFacade.NOT_ENOUGH_PANTRY_MESSAGE, t.getMessage());
        verify(engine, never()).generateWeeklyMeals(any(), any(), any(), any());
        verify(dao, never()).saveWeeklyMenu(any(), anyList());
    }

    @Test
    void pantryAtMinimumBoundaryAllowsGeneration() throws Exception {
        assertEquals(2, AIPlanningFacade.MIN_PANTRY_ITEMS);
        when(engine.generateWeeklyMeals(eq("OMNIVORE"), eq(pantry), anyList(), isNull()))
                .thenReturn(plan(food(1, "Pasta")));
        assertEquals(14, get(facade.generateWeeklyPlan(7, "OMNIVORE", null)).getMeals().size());
    }

    @Test
    void countAvailablePantryItemsDelegatesToPantryControl() {
        assertEquals(2, facade.countAvailablePantryItems(7));
    }

    @Test
    void getProfileDietReturnsSavedDietOrNull() {
        indispensabile.model.User u = org.mockito.Mockito.mock(indispensabile.model.User.class);
        when(u.getDietPreference()).thenReturn("VEGAN");
        when(auth.getDietaryProfile(7)).thenReturn(u);
        assertEquals("VEGAN", facade.getProfileDiet(7));
        when(auth.getDietaryProfile(7)).thenReturn(null);
        org.junit.jupiter.api.Assertions.assertNull(facade.getProfileDiet(7));
    }
}

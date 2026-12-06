package indispensabile.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.Food;
import indispensabile.model.Meal;
import indispensabile.model.PantryItem;
import indispensabile.model.RecipeIngredient;
import indispensabile.model.enums.FoodCategory;
import indispensabile.persistence.InDispensabileDAO;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

/**
 * Test unitari di {@link PantryControl} con DAO mockato (UC_GDP_01..03, RF_GDP_02/05/08, SC_GDP_02).
 *
 * <p>Category Partition (oggi = 2026-01-01 da Clock fisso):
 * <ul>
 *   <li>userId: &lt;0 | =0 (invalido) | &gt;0 (valido). Boundary: 0 e 1.</li>
 *   <li>quantity (add/update): NaN | &lt;0 | =0 (invalide) | &gt;0 (valida). Boundary: -0.1, 0, 0.1.
 *       Per updateItemQuantity: &lt;0 invalida, =0 rimozione, &gt;0 aggiornamento.</li>
 *   <li>expirationDate: null | passata (ieri) | odierna | futura. Boundary: ieri (invalida) / oggi (valida).</li>
 *   <li>foodName: null | vuoto/blank | valido (esistente | nuovo).</li>
 *   <li>itemId: &lt;=0 | non appartenente all'utente | appartenente.</li>
 *   <li>days (getExpiringItems): &lt;0 (invalido) | 0 | 1 | &gt;1. Boundary: -1, 0, 1.</li>
 *   <li>Stock (getAvailableStock): quantita 0 | scaduto (ieri) | scade oggi | futuro.</li>
 *   <li>Observer update: utente non associato | associato; pasto null | senza ingredienti | con ingredienti;
 *       scorta sufficiente | parziale | assente; dose rettificata assente | valida | non valida.</li>
 * </ul>
 * Vincoli: dati invalidi implicano nessuna scrittura sul DAO.
 */
class PantryControlTest {

    private static final int USER = 5;
    private static final LocalDate TODAY = LocalDate.of(2026, 1, 1);
    private static final String INVALID = "Dati inseriti invalidi, riprovare";

    private InDispensabileDAO dao;
    private PantryControl control;

    @BeforeEach
    void setUp() {
        dao = mock(InDispensabileDAO.class);
        Clock clock = Clock.fixed(Instant.parse("2026-01-01T10:00:00Z"), ZoneOffset.UTC);
        control = new PantryControl(dao, clock);
    }

    private static PantryItem item(int id, int foodId, double qty, LocalDate exp) {
        PantryItem p = new PantryItem(qty, exp, USER, foodId);
        p.setId(id);
        return p;
    }

    private static Meal mealWith(RecipeIngredient... ings) {
        Meal m = new Meal();
        m.setIngredients(List.of(ings));
        return m;
    }

    // ---- getAvailableStock ----

    @ParameterizedTest
    @ValueSource(ints = {-1, 0})
    void getAvailableStock_invalidUser_throws(int userId) {
        ValidationException ex = assertThrows(ValidationException.class, () -> control.getAvailableStock(userId));
        assertEquals("Utente non valido", ex.getMessage());
        verify(dao, never()).findPantryByUser(any(Integer.class));
    }

    @Test
    void getAvailableStock_filtersZeroQuantityAndExpired() {
        PantryItem zero = item(1, 1, 0.0, TODAY.plusDays(3));
        PantryItem expired = item(2, 1, 2.0, TODAY.minusDays(1));
        PantryItem today = item(3, 1, 1.0, TODAY);
        PantryItem future = item(4, 2, 4.0, TODAY.plusDays(9));
        when(dao.findPantryByUser(USER)).thenReturn(List.of(zero, expired, today, future));

        List<PantryItem> out = control.getAvailableStock(USER);

        assertEquals(List.of(today, future), out);
    }

    @Test
    void getAvailableStock_emptyPantry_returnsEmpty() {
        when(dao.findPantryByUser(USER)).thenReturn(List.of());
        assertEquals(List.of(), control.getAvailableStock(USER));
    }

    // ---- getExpiringItems ----

    @ParameterizedTest
    @CsvSource({"0,2025-12-31", "1,2026-01-01", "2,2026-01-02", "7,2026-01-07"})
    void getExpiringItems_days_passesReferenceDateMinusOne(int days, String expectedRef) {
        List<PantryItem> expected = List.of(item(1, 1, 1.0, TODAY));
        when(dao.findExpiringItems(USER, LocalDate.parse(expectedRef))).thenReturn(expected);

        assertEquals(expected, control.getExpiringItems(USER, days));
        verify(dao).findExpiringItems(USER, LocalDate.parse(expectedRef));
    }

    @Test
    void getExpiringItems_default_usesOneDay() {
        when(dao.findExpiringItems(USER, TODAY)).thenReturn(List.of());
        control.getExpiringItems(USER);
        verify(dao).findExpiringItems(USER, TODAY);
    }

    @Test
    void getExpiringItems_negativeDays_throws() {
        assertThrows(ValidationException.class, () -> control.getExpiringItems(USER, -1));
        verify(dao, never()).findExpiringItems(any(Integer.class), any());
    }

    @ParameterizedTest
    @ValueSource(ints = {-3, 0})
    void getExpiringItems_invalidUser_throws(int userId) {
        assertThrows(ValidationException.class, () -> control.getExpiringItems(userId));
        assertThrows(ValidationException.class, () -> control.getExpiringItems(userId, 1));
    }

    // ---- addPantryItem ----

    static Stream<Arguments> invalidAddInputs() {
        LocalDate ok = TODAY.plusDays(2);
        return Stream.of(
                Arguments.of(0, "dummy-food", 1.0, ok),
                Arguments.of(-1, "dummy-food", 1.0, ok),
                Arguments.of(USER, null, 1.0, ok),
                Arguments.of(USER, "", 1.0, ok),
                Arguments.of(USER, "   ", 1.0, ok),
                Arguments.of(USER, "dummy-food", -0.1, ok),
                Arguments.of(USER, "dummy-food", 0.0, ok),
                Arguments.of(USER, "dummy-food", Double.NaN, ok),
                Arguments.of(USER, "dummy-food", Double.POSITIVE_INFINITY, ok),
                Arguments.of(USER, "dummy-food", 1.0, null),
                Arguments.of(USER, "dummy-food", 1.0, TODAY.minusDays(1)));
    }

    @ParameterizedTest
    @MethodSource("invalidAddInputs")
    void addPantryItem_invalidInput_throwsAndNeverWrites(int userId, String name, double qty, LocalDate exp) {
        ValidationException ex = assertThrows(ValidationException.class,
                () -> control.addPantryItem(userId, name, qty, exp));
        assertEquals(INVALID, ex.getMessage());
        verifyNoMoreInteractions(dao);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 30})
    void addPantryItem_validExistingFood_savesWithoutCreatingFood(int plusDays) {
        Food food = new Food("dummy-food", FoodCategory.OTHER, indispensabile.model.enums.UnitType.PIECES, 0.0);
        food.setId(11);
        when(dao.findFoodByName("dummy-food")).thenReturn(Optional.of(food));

        PantryItem saved = control.addPantryItem(USER, "  dummy-food ", 2.5, TODAY.plusDays(plusDays));

        assertEquals(11, saved.getFoodId());
        assertEquals(USER, saved.getUserId());
        assertEquals(2.5, saved.getQuantity());
        verify(dao, never()).saveFood(any());
        verify(dao).savePantryItem(saved);
    }

    @Test
    void addPantryItem_newFood_createsFoodThenSavesItem() {
        when(dao.findFoodByName("dummy-new")).thenReturn(Optional.empty());

        PantryItem saved = control.addPantryItem(USER, "dummy-new", 1.0, TODAY);

        ArgumentCaptor<Food> cap = ArgumentCaptor.forClass(Food.class);
        InOrder order = inOrder(dao);
        order.verify(dao).findFoodByName("dummy-new");
        order.verify(dao).saveFood(cap.capture());
        order.verify(dao).savePantryItem(saved);
        assertEquals("dummy-new", cap.getValue().getName());
        assertSame(cap.getValue(), saved.getFood());
    }

    @Test
    void addPantryItem_daoFailure_propagates() {
        when(dao.findFoodByName(any())).thenThrow(new DataAccessException("dummy"));
        assertThrows(DataAccessException.class, () -> control.addPantryItem(USER, "dummy-food", 1.0, TODAY));
    }

    // ---- updateItemQuantity ----

    @ParameterizedTest
    @CsvSource({"0,1,1.0", "-1,1,1.0", "5,0,1.0", "5,-2,1.0", "5,1,-0.1", "5,1,NaN", "5,1,Infinity"})
    void updateItemQuantity_invalidInput_throws(int userId, int itemId, double qty) {
        assertThrows(ValidationException.class, () -> control.updateItemQuantity(userId, itemId, qty));
        verify(dao, never()).updatePantryItem(any());
        verify(dao, never()).deletePantryItem(any(Integer.class));
    }

    @Test
    void updateItemQuantity_itemNotOwned_throwsNotFound() {
        when(dao.findPantryByUser(USER)).thenReturn(List.of(item(1, 1, 1.0, TODAY)));
        ValidationException ex = assertThrows(ValidationException.class,
                () -> control.updateItemQuantity(USER, 99, 2.0));
        assertEquals(PantryControl.ITEM_NOT_FOUND_MESSAGE, ex.getMessage());
        verify(dao, never()).updatePantryItem(any());
    }

    @Test
    void updateItemQuantity_zero_deletesItem() {
        when(dao.findPantryByUser(USER)).thenReturn(List.of(item(1, 1, 3.0, TODAY)));
        control.updateItemQuantity(USER, 1, 0.0);
        verify(dao).deletePantryItem(1);
        verify(dao, never()).updatePantryItem(any());
    }

    @Test
    void updateItemQuantity_positive_updates() {
        PantryItem stored = item(1, 1, 3.0, TODAY);
        when(dao.findPantryByUser(USER)).thenReturn(List.of(stored));
        when(dao.updatePantryItem(stored)).thenReturn(true);
        control.updateItemQuantity(USER, 1, 0.1);
        assertEquals(0.1, stored.getQuantity());
        verify(dao).updatePantryItem(stored);
    }

    @Test
    void updateItemQuantity_daoReturnsFalse_throwsNotFound() {
        PantryItem stored = item(1, 1, 3.0, TODAY);
        when(dao.findPantryByUser(USER)).thenReturn(List.of(stored));
        when(dao.updatePantryItem(stored)).thenReturn(false);
        assertThrows(ValidationException.class, () -> control.updateItemQuantity(USER, 1, 2.0));
    }

    // ---- updatePantryItem ----

    static Stream<Arguments> invalidUpdateItems() {
        PantryItem noId = item(0, 1, 1.0, TODAY);
        PantryItem zeroQty = item(1, 1, 0.0, TODAY);
        PantryItem expired = item(1, 1, 1.0, TODAY.minusDays(1));
        return Stream.of(Arguments.of((PantryItem) null), Arguments.of(noId), Arguments.of(zeroQty),
                Arguments.of(expired), Arguments.of(new PantryItem()));
    }

    @ParameterizedTest
    @MethodSource("invalidUpdateItems")
    void updatePantryItem_invalidItem_throws(PantryItem input) {
        ValidationException ex = assertThrows(ValidationException.class, () -> control.updatePantryItem(USER, input));
        assertEquals(INVALID, ex.getMessage());
        verify(dao, never()).updatePantryItem(any());
    }

    @Test
    void updatePantryItem_invalidUser_throws() {
        assertThrows(ValidationException.class, () -> control.updatePantryItem(0, item(1, 1, 1.0, TODAY)));
    }

    @Test
    void updatePantryItem_notOwned_throwsNotFound() {
        when(dao.findPantryByUser(USER)).thenReturn(List.of());
        ValidationException ex = assertThrows(ValidationException.class,
                () -> control.updatePantryItem(USER, item(1, 1, 1.0, TODAY)));
        assertEquals(PantryControl.ITEM_NOT_FOUND_MESSAGE, ex.getMessage());
    }

    @Test
    void updatePantryItem_valid_updatesQuantityAndDateKeepingFood() {
        PantryItem stored = item(1, 8, 3.0, TODAY.plusDays(1));
        when(dao.findPantryByUser(USER)).thenReturn(List.of(stored));
        when(dao.updatePantryItem(stored)).thenReturn(true);

        control.updatePantryItem(USER, item(1, 99, 4.0, TODAY));

        assertEquals(4.0, stored.getQuantity());
        assertEquals(TODAY, stored.getExpirationDate());
        assertEquals(8, stored.getFoodId());
        verify(dao).updatePantryItem(stored);
    }

    @Test
    void updatePantryItem_daoReturnsFalse_throwsNotFound() {
        PantryItem stored = item(1, 8, 3.0, TODAY);
        when(dao.findPantryByUser(USER)).thenReturn(List.of(stored));
        when(dao.updatePantryItem(stored)).thenReturn(false);
        assertThrows(ValidationException.class, () -> control.updatePantryItem(USER, item(1, 8, 1.0, TODAY)));
    }

    // ---- deletePantryItem ----

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void deletePantryItem_invalidItemId_throwsNotFound(int itemId) {
        ValidationException ex = assertThrows(ValidationException.class, () -> control.deletePantryItem(USER, itemId));
        assertEquals(PantryControl.ITEM_NOT_FOUND_MESSAGE, ex.getMessage());
    }

    @Test
    void deletePantryItem_invalidUser_throws() {
        assertThrows(ValidationException.class, () -> control.deletePantryItem(0, 1));
    }

    @Test
    void deletePantryItem_notOwned_neverDeletes() {
        when(dao.findPantryByUser(USER)).thenReturn(List.of(item(1, 1, 1.0, TODAY)));
        assertThrows(ValidationException.class, () -> control.deletePantryItem(USER, 2));
        verify(dao, never()).deletePantryItem(any(Integer.class));
    }

    @Test
    void deletePantryItem_daoReturnsFalse_throwsNotFound() {
        when(dao.findPantryByUser(USER)).thenReturn(List.of(item(1, 1, 1.0, TODAY)));
        when(dao.deletePantryItem(1)).thenReturn(false);
        assertThrows(ValidationException.class, () -> control.deletePantryItem(USER, 1));
    }

    @Test
    void deletePantryItem_owned_deletes() {
        when(dao.findPantryByUser(USER)).thenReturn(List.of(item(1, 1, 1.0, TODAY)));
        when(dao.deletePantryItem(1)).thenReturn(true);
        control.deletePantryItem(USER, 1);
        verify(dao).deletePantryItem(1);
    }

    // ---- Observer: update(Meal) ----

    @Test
    void update_withoutBoundUser_throws() {
        assertThrows(ValidationException.class, () -> control.update(new Meal()));
        verifyNoMoreInteractions(dao);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -4})
    void bindNotifyingUser_invalid_throws(int userId) {
        assertThrows(ValidationException.class, () -> control.bindNotifyingUser(userId));
    }

    @Test
    void update_afterClear_throws() {
        control.bindNotifyingUser(USER);
        control.clearNotifyingUser();
        assertThrows(ValidationException.class, () -> control.update(new Meal()));
    }

    @Test
    void update_boundUser_scalesInExpiryOrderDeletingDepletedAndUpdatingOthers() {
        PantryItem first = item(1, 7, 3.0, TODAY.plusDays(1));
        PantryItem second = item(2, 7, 5.0, TODAY.plusDays(5));
        PantryItem other = item(3, 8, 9.0, TODAY.plusDays(2));
        when(dao.findPantryByUser(USER)).thenReturn(List.of(first, other, second));

        control.bindNotifyingUser(USER);
        try {
            control.update(mealWith(new RecipeIngredient(5.0, 1, 7)));
        } finally {
            control.clearNotifyingUser();
        }

        InOrder order = inOrder(dao);
        order.verify(dao).deletePantryItem(1);
        order.verify(dao).updatePantryItem(second);
        assertEquals(3.0, second.getQuantity(), 1e-9);
        assertEquals(9.0, other.getQuantity());
        verify(dao, never()).updatePantryItem(other);
    }

    @Test
    void update_exactQuantity_deletesItem() {
        PantryItem only = item(1, 7, 2.0, TODAY);
        when(dao.findPantryByUser(USER)).thenReturn(List.of(only));
        control.update(USER, mealWith(new RecipeIngredient(2.0, 1, 7)), null);
        verify(dao).deletePantryItem(1);
        verify(dao, never()).updatePantryItem(any());
    }

    @Test
    void update_insufficientStock_consumesAvailableWithoutError() {
        PantryItem only = item(1, 7, 2.0, TODAY);
        when(dao.findPantryByUser(USER)).thenReturn(List.of(only));
        control.update(USER, mealWith(new RecipeIngredient(10.0, 1, 7)), null);
        verify(dao).deletePantryItem(1);
    }

    @Test
    void update_ingredientNotInPantry_noWrites() {
        when(dao.findPantryByUser(USER)).thenReturn(List.of(item(1, 8, 2.0, TODAY)));
        control.update(USER, mealWith(new RecipeIngredient(1.0, 1, 7)), null);
        verify(dao, never()).deletePantryItem(any(Integer.class));
        verify(dao, never()).updatePantryItem(any());
    }

    @Test
    void update_skipsZeroQuantityItems() {
        PantryItem zero = item(1, 7, 0.0, TODAY);
        PantryItem real = item(2, 7, 4.0, TODAY.plusDays(1));
        when(dao.findPantryByUser(USER)).thenReturn(List.of(zero, real));
        when(dao.updatePantryItem(real)).thenReturn(true);
        control.update(USER, mealWith(new RecipeIngredient(1.0, 1, 7)), null);
        verify(dao, never()).deletePantryItem(1);
        verify(dao).updatePantryItem(real);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -2})
    void update_invalidUser_throws(int userId) {
        assertThrows(ValidationException.class, () -> control.update(userId, new Meal(), null));
    }

    @Test
    void update_nullMeal_throws() {
        assertThrows(ValidationException.class, () -> control.update(USER, null, null));
    }

    @Test
    void update_mealWithoutIngredientsAndNoId_doesNothing() {
        control.update(USER, new Meal(), null);
        verifyNoMoreInteractions(dao);
    }

    @Test
    void update_mealWithIdLoadsIngredientsFromDao() {
        Meal stored = mealWith(new RecipeIngredient(1.0, 4, 7));
        Meal ref = new Meal();
        ref.setId(4);
        PantryItem p = item(1, 7, 1.0, TODAY);
        when(dao.findMealById(4, USER)).thenReturn(Optional.of(stored));
        when(dao.findPantryByUser(USER)).thenReturn(List.of(p));

        control.update(USER, ref, null);

        verify(dao).deletePantryItem(1);
    }

    @Test
    void update_mealWithIdNotFound_doesNothing() {
        Meal ref = new Meal();
        ref.setId(4);
        when(dao.findMealById(4, USER)).thenReturn(Optional.empty());
        control.update(USER, ref, null);
        verify(dao, never()).findPantryByUser(any(Integer.class));
    }

    @Test
    void update_rectifiedDose_overridesRecipeDose() {
        PantryItem p = item(1, 7, 10.0, TODAY);
        when(dao.findPantryByUser(USER)).thenReturn(List.of(p));
        when(dao.updatePantryItem(p)).thenReturn(true);
        control.update(USER, mealWith(new RecipeIngredient(1.0, 1, 7)), Map.of(7, 4.0));
        assertEquals(6.0, p.getQuantity(), 1e-9);
    }

    @ParameterizedTest
    @ValueSource(doubles = {0.0, -1.0, Double.NaN})
    void update_invalidRectifiedDose_throws(double dose) {
        when(dao.findPantryByUser(USER)).thenReturn(List.of(item(1, 7, 10.0, TODAY)));
        Meal m = mealWith(new RecipeIngredient(1.0, 1, 7));
        Map<Integer, Double> doses = Map.of(7, dose);
        assertThrows(ValidationException.class, () -> control.update(USER, m, doses));
        verify(dao, never()).updatePantryItem(any());
    }

    @Test
    void update_rectifiedDoseForOtherFood_keepsRecipeDose() {
        PantryItem p = item(1, 7, 10.0, TODAY);
        when(dao.findPantryByUser(USER)).thenReturn(List.of(p));
        when(dao.updatePantryItem(p)).thenReturn(true);
        control.update(USER, mealWith(new RecipeIngredient(2.0, 1, 7)), Map.of(99, 5.0));
        assertEquals(8.0, p.getQuantity(), 1e-9);
    }
}

package indispensabile.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.Food;
import indispensabile.model.Meal;
import indispensabile.model.PantryItem;
import indispensabile.model.RecipeIngredient;
import indispensabile.model.ShoppingList;
import indispensabile.model.ShoppingListItem;
import indispensabile.model.enums.FoodCategory;
import indispensabile.model.enums.ShoppingListStatus;
import indispensabile.model.enums.UnitType;
import indispensabile.persistence.InDispensabileDAO;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Test unitari ShoppingListControl (Mockito, Clock fisso: oggi = 2030-06-10).
 *
 * <p>Category Partition:
 * <ul>
 *   <li>userId: &lt;= 0 (invalido, boundary 0) | &gt; 0 (valido, boundary 1)</li>
 *   <li>nome prodotto: null | blank | 1 char (boundary) | 100 char (boundary) | 101 char (invalido)</li>
 *   <li>quantity: &lt; 0 | 0 (boundary invalido) | &gt; 0</li>
 *   <li>expirationDate: null | ieri (invalida) | oggi (boundary valido) | domani</li>
 *   <li>totalSpent: &lt; 0 | 0 (boundary valido) | &gt; 0</li>
 *   <li>lista: assente | non coincidente con l'attiva | vuota | con voci</li>
 * </ul>
 */
class ShoppingListControlTest {

    private static final int USER = 7;
    private static final int LIST = 3;
    private static final LocalDate TODAY = LocalDate.of(2030, 6, 10);

    private InDispensabileDAO dao;
    private ShoppingListControl control;
    private ShoppingList active;

    @BeforeEach
    void setUp() {
        dao = mock(InDispensabileDAO.class);
        Clock clock = Clock.fixed(Instant.parse("2030-06-10T10:00:00Z"), ZoneOffset.UTC);
        control = new ShoppingListControl(dao, clock);
        active = new ShoppingList(TODAY, USER);
        active.setId(LIST);
        active.setStatus(ShoppingListStatus.ACTIVE);
    }

    private ShoppingListItem listItem(int id, int foodId, boolean bought) {
        ShoppingListItem i = new ShoppingListItem(1.0, LIST, foodId);
        i.setId(id);
        i.setBought(bought);
        return i;
    }

    // ---------------------------------------------------------------- getActiveShoppingList

    @ParameterizedTest
    @ValueSource(ints = {-1, 0})
    void getActiveRejectsInvalidUser(int userId) {
        assertThrows(ValidationException.class, () -> control.getActiveShoppingList(userId));
    }

    @Test
    void getActiveReturnsExisting() {
        when(dao.findActiveShoppingListByUser(USER)).thenReturn(Optional.of(active));
        assertSame(active, control.getActiveShoppingList(USER));
        verify(dao, never()).saveShoppingList(any());
    }

    @Test
    void getActiveCreatesWhenAbsent() {
        when(dao.findActiveShoppingListByUser(USER)).thenReturn(Optional.empty());
        ShoppingList created = control.getActiveShoppingList(USER);
        assertEquals(ShoppingListStatus.ACTIVE, created.getStatus());
        assertEquals(TODAY, created.getCreationDate());
        verify(dao).saveShoppingList(created);
    }

    @Test
    void emptyListExposesExactMessage() {
        when(dao.findActiveShoppingListByUser(USER)).thenReturn(Optional.of(active));
        when(dao.findShoppingListItems(USER, LIST)).thenReturn(new ArrayList<>());
        assertEquals("La tua lista è vuota.", control.getListMessage(USER));
    }

    @Test
    void nonEmptyListHasNoMessage() {
        when(dao.findActiveShoppingListByUser(USER)).thenReturn(Optional.of(active));
        when(dao.findShoppingListItems(USER, LIST)).thenReturn(List.of(listItem(1, 5, false)));
        assertNull(control.getListMessage(USER));
    }

    // ---------------------------------------------------------------- addItem

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    void addByNameRejectsNullBlank(String name) {
        assertThrows(ValidationException.class, () -> control.addItem(USER, name, 1.0));
        verify(dao, never()).addShoppingListItem(anyInt(), anyInt(), any());
    }

    @Test
    void addByNameRejectsTooLong() {
        assertThrows(ValidationException.class, () -> control.addItem(USER, "a".repeat(101), 1.0));
    }

    @ParameterizedTest
    @CsvSource({"1", "100"})
    void addByNameAcceptsBoundaryLengths(int len) {
        Food food = new Food("x", FoodCategory.OTHER, UnitType.PIECES, 0);
        food.setId(9);
        when(dao.findActiveShoppingListByUser(USER)).thenReturn(Optional.of(active));
        when(dao.findFoodByName(any())).thenReturn(Optional.of(food));
        when(dao.findFoodById(9)).thenReturn(Optional.of(food));
        ShoppingListItem res = control.addItem(USER, "a".repeat(len), 2.0);
        assertEquals(9, res.getFoodId());
        verify(dao).addShoppingListItem(eq(USER), eq(LIST), any());
    }

    @ParameterizedTest
    @ValueSource(doubles = {-1.0, 0.0})
    void addByNameRejectsNonPositiveQuantity(double q) {
        assertThrows(ValidationException.class, () -> control.addItem(USER, "Latte", q));
    }

    @Test
    void addByNameRequiresActiveList() {
        when(dao.findActiveShoppingListByUser(USER)).thenReturn(Optional.empty());
        assertThrows(ValidationException.class, () -> control.addItem(USER, "Latte", 1.0));
    }

    @Test
    void addByNameCreatesUnknownFood() {
        when(dao.findActiveShoppingListByUser(USER)).thenReturn(Optional.of(active));
        when(dao.findFoodByName("Zafferano")).thenReturn(Optional.empty());
        when(dao.findFoodById(anyInt())).thenReturn(Optional.of(new Food()));
        org.mockito.Mockito.doAnswer(inv -> {
            ((Food) inv.getArgument(0)).setId(12);
            return null;
        }).when(dao).saveFood(any());
        ShoppingListItem res = control.addItem(USER, " Zafferano ", 1.0);
        assertEquals(12, res.getFoodId());
    }

    @Test
    void addItemRejectsWrongList() {
        when(dao.findFoodById(5)).thenReturn(Optional.of(new Food()));
        when(dao.findActiveShoppingListByUser(USER)).thenReturn(Optional.of(active));
        assertThrows(ValidationException.class,
                () -> control.addItem(USER, LIST + 1, new ShoppingListItem(1.0, LIST + 1, 5)));
    }

    @Test
    void addItemRejectsNullItemAndUnknownFood() {
        assertThrows(ValidationException.class, () -> control.addItem(USER, LIST, null));
        when(dao.findFoodById(5)).thenReturn(Optional.empty());
        assertThrows(ValidationException.class,
                () -> control.addItem(USER, LIST, new ShoppingListItem(1.0, LIST, 5)));
    }

    @Test
    void addItemDelegatesToDao() {
        when(dao.findFoodById(5)).thenReturn(Optional.of(new Food()));
        when(dao.findActiveShoppingListByUser(USER)).thenReturn(Optional.of(active));
        ShoppingListItem item = new ShoppingListItem(2.0, LIST, 5);
        assertSame(item, control.addItem(USER, LIST, item));
        verify(dao).addShoppingListItem(USER, LIST, item);
    }

    // ---------------------------------------------------------------- removeItem

    @ParameterizedTest
    @CsvSource({"0,1", "7,0", "7,-1"})
    void removeRejectsInvalidIds(int userId, int itemId) {
        assertThrows(ValidationException.class, () -> control.removeItem(userId, itemId));
    }

    @Test
    void removeRejectsItemNotInActiveList() {
        when(dao.findActiveShoppingListByUser(USER)).thenReturn(Optional.of(active));
        when(dao.findShoppingListItems(USER, LIST)).thenReturn(List.of(listItem(1, 5, false)));
        assertThrows(ValidationException.class, () -> control.removeItem(USER, 99));
        verify(dao, never()).removeShoppingListItem(anyInt(), anyInt());
    }

    @Test
    void removeDeletesItem() {
        when(dao.findActiveShoppingListByUser(USER)).thenReturn(Optional.of(active));
        when(dao.findShoppingListItems(USER, LIST)).thenReturn(List.of(listItem(1, 5, false)));
        when(dao.removeShoppingListItem(USER, 1)).thenReturn(true);
        control.removeItem(USER, 1);
        verify(dao).removeShoppingListItem(USER, 1);
    }

    // ---------------------------------------------------------------- checkout

    private void stubFullList() {
        when(dao.findActiveShoppingListByUser(USER)).thenReturn(Optional.of(active));
        when(dao.findShoppingListItems(USER, LIST)).thenReturn(List.of(listItem(1, 5, false)));
    }

    @Test
    void checkoutBlockedWhenNoActiveList() {
        when(dao.findActiveShoppingListByUser(USER)).thenReturn(Optional.empty());
        ValidationException ex = assertThrows(ValidationException.class,
                () -> control.checkoutShoppingList(USER, LIST, List.of(new CheckoutItem(5, 1, TODAY)), 1));
        assertEquals("La tua lista della spesa è vuota", ex.getMessage());
    }

    @Test
    void checkoutBlockedWhenListEmptyOrWrong() {
        when(dao.findActiveShoppingListByUser(USER)).thenReturn(Optional.of(active));
        when(dao.findShoppingListItems(USER, LIST)).thenReturn(List.of());
        ValidationException ex = assertThrows(ValidationException.class,
                () -> control.checkoutShoppingList(USER, LIST, List.of(new CheckoutItem(5, 1, TODAY)), 1));
        assertEquals(ShoppingListControl.EMPTY_CHECKOUT_MESSAGE, ex.getMessage());
        assertThrows(ValidationException.class,
                () -> control.checkoutShoppingList(USER, LIST + 1, List.of(new CheckoutItem(5, 1, TODAY)), 1));
        verify(dao, never()).completeShoppingListCheckout(anyInt(), anyInt(), anyDouble(), any(), any());
    }

    @Test
    void checkoutBlockedWhenPurchasedEmpty() {
        stubFullList();
        assertThrows(ValidationException.class, () -> control.checkoutShoppingList(USER, LIST, List.of(), 1));
        assertThrows(ValidationException.class, () -> control.checkoutShoppingList(USER, LIST, null, 1));
    }

    @ParameterizedTest
    @CsvSource({
            "0,2030-06-10,1.0",       // quantity boundary invalido
            "-1,2030-06-10,1.0",      // quantity negativa
            "1,2030-06-09,1.0",       // scadenza ieri
            "1,2030-06-10,-0.01"      // totale negativo
    })
    void checkoutRejectsInvalid(double qty, String date, double total) {
        stubFullList();
        assertThrows(ValidationException.class, () -> control.checkoutShoppingList(
                USER, LIST, List.of(new CheckoutItem(5, qty, LocalDate.parse(date))), total));
        verify(dao, never()).completeShoppingListCheckout(anyInt(), anyInt(), anyDouble(), any(), any());
    }

    @Test
    void checkoutRejectsNullExpiration() {
        stubFullList();
        assertThrows(ValidationException.class, () -> control.checkoutShoppingList(
                USER, LIST, List.of(new CheckoutItem(5, 1, null)), 1));
    }

    @ParameterizedTest
    @CsvSource({"2030-06-10,0.0", "2030-06-11,12.5"})
    void checkoutDelegatesToDaoOnBoundaryValid(String date, double total) {
        stubFullList();
        control.checkoutShoppingList(USER, LIST,
                List.of(new CheckoutItem(5, 2.0, LocalDate.parse(date))), total);
        verify(dao).completeShoppingListCheckout(eq(USER), eq(LIST), eq(total),
                org.mockito.ArgumentMatchers.<List<PantryItem>>argThat(l -> l.size() == 1
                        && l.get(0).getFoodId() == 5 && l.get(0).getQuantity() == 2.0
                        && l.get(0).getUserId() == USER),
                eq(TODAY));
        assertEquals("Prodotti trasferiti con successo nella tua dispensa!",
                ShoppingListControl.CHECKOUT_SUCCESS_MESSAGE);
    }

    @Test
    void checkoutPropagatesDataAccessException() {
        stubFullList();
        org.mockito.Mockito.doThrow(new DataAccessException("db")).when(dao)
                .completeShoppingListCheckout(anyInt(), anyInt(), anyDouble(), any(), any());
        assertThrows(DataAccessException.class, () -> control.checkoutShoppingList(
                USER, LIST, List.of(new CheckoutItem(5, 1, TODAY)), 1));
    }

    // ---------------------------------------------------------------- Observer

    private Meal mealWith(int... foodIds) {
        Meal m = new Meal();
        m.setId(1);
        for (int f : foodIds) {
            RecipeIngredient ing = new RecipeIngredient();
            ing.setFoodId(f);
            ing.setRequiredQuantity(3.0);
            m.addIngredient(ing);
        }
        return m;
    }

    private PantryItem pantry(int foodId, double qty) {
        return new PantryItem(qty, TODAY.plusDays(5), USER, foodId);
    }

    @Test
    void updateAddsOnlyDepletedIngredients() {
        when(dao.findPantryByUser(USER)).thenReturn(List.of(pantry(1, 100)));
        when(dao.findActiveShoppingListByUser(USER)).thenReturn(Optional.of(active));
        when(dao.findShoppingListItems(USER, LIST)).thenReturn(new ArrayList<>());
        control.update(USER, mealWith(1, 2));
        verify(dao).addShoppingListItem(eq(USER), eq(LIST),
                org.mockito.ArgumentMatchers.argThat(i -> i.getFoodId() == 2 && i.getQuantityToBuy() == 3.0));
        verify(dao, never()).addShoppingListItem(eq(USER), eq(LIST),
                org.mockito.ArgumentMatchers.argThat(i -> i.getFoodId() == 1));
    }

    @Test
    void updateSkipsAlreadyListedIngredient() {
        when(dao.findPantryByUser(USER)).thenReturn(List.of());
        when(dao.findActiveShoppingListByUser(USER)).thenReturn(Optional.of(active));
        when(dao.findShoppingListItems(USER, LIST)).thenReturn(new ArrayList<>(List.of(listItem(1, 2, false))));
        control.update(USER, mealWith(2));
        verify(dao, never()).addShoppingListItem(anyInt(), anyInt(), any());
    }

    @Test
    void updateViaObserverUsesBoundUser() {
        when(dao.findPantryByUser(USER)).thenReturn(List.of());
        when(dao.findActiveShoppingListByUser(USER)).thenReturn(Optional.of(active));
        when(dao.findShoppingListItems(USER, LIST)).thenReturn(new ArrayList<>());
        assertThrows(ValidationException.class, () -> control.update(mealWith(2)));
        control.bindNotifyingUser(USER);
        try {
            control.update(mealWith(2));
        } finally {
            control.clearNotifyingUser();
        }
        verify(dao).addShoppingListItem(eq(USER), eq(LIST), any());
    }

    @Test
    void updateRejectsNullMeal() {
        assertThrows(ValidationException.class, () -> control.update(USER, null));
    }
}

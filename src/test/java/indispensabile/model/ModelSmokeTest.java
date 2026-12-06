package indispensabile.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import indispensabile.model.enums.DayOfWeek;
import indispensabile.model.enums.DietType;
import indispensabile.model.enums.FoodCategory;
import indispensabile.model.enums.MealType;
import indispensabile.model.enums.ShoppingListStatus;
import indispensabile.model.enums.UnitType;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Smoke test completo delle 11 Entity in indispensabile.model e relativi Enum (Onda 0). */
class ModelSmokeTest {

    private static final LocalDate REF_DATE = LocalDate.of(2030, 6, 10);
    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2030-06-10T10:00:00Z"), ZoneOffset.UTC);

    @Test
    void allergenGettersSettersAndValidation() {
        Allergen empty = new Allergen();
        empty.setId(5);
        empty.setName("  Glutine ");
        empty.setUserId(10);
        assertEquals(5, empty.getId());
        assertEquals("Glutine", empty.getName());
        assertEquals(10, empty.getUserId());
        assertTrue(empty.toString().contains("Glutine"));

        Allergen constructed = new Allergen("Lattosio", 3);
        assertEquals("Lattosio", constructed.getName());
        assertEquals(3, constructed.getUserId());

        assertThrows(IllegalArgumentException.class, () -> new Allergen(null, 1));
        assertThrows(IllegalArgumentException.class, () -> new Allergen("   ", 1));
    }

    @Test
    void balanceGettersSettersAddExpenseAndValidation() {
        Balance empty = new Balance();
        empty.setId(2);
        empty.setUserId(7);
        empty.setTotalSpent(10.50);
        empty.addExpense(4.50);
        assertEquals(2, empty.getId());
        assertEquals(7, empty.getUserId());
        assertEquals(15.0, empty.getTotalSpent());
        assertTrue(empty.toString().contains("15.0"));

        Balance zero = new Balance(0.0, 1);
        assertEquals(0.0, zero.getTotalSpent());

        assertThrows(IllegalArgumentException.class, () -> new Balance(-0.01, 1));
        assertThrows(IllegalArgumentException.class, () -> zero.setTotalSpent(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> zero.setTotalSpent(Double.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> zero.addExpense(-1.0));
        assertThrows(IllegalArgumentException.class, () -> zero.addExpense(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> zero.addExpense(Double.NEGATIVE_INFINITY));
    }

    @Test
    void expenseRecordManualAndLinkedAndValidation() {
        ExpenseRecord empty = new ExpenseRecord();
        empty.setId(9);
        empty.setDate(REF_DATE);
        empty.setAmount(12.34);
        empty.setBalanceId(4);
        empty.setShoppingListId(null);
        assertEquals(9, empty.getId());
        assertEquals(REF_DATE, empty.getDate());
        assertEquals(12.34, empty.getAmount());
        assertEquals(4, empty.getBalanceId());
        assertNull(empty.getShoppingListId());
        assertTrue(empty.isManual());
        assertTrue(empty.toString().contains("12.34"));

        ExpenseRecord linked = new ExpenseRecord(REF_DATE, 0.0, 4, 88);
        assertFalse(linked.isManual());
        assertEquals(88, linked.getShoppingListId());

        assertThrows(IllegalArgumentException.class, () -> new ExpenseRecord(null, 5.0, 1, null));
        assertThrows(IllegalArgumentException.class, () -> new ExpenseRecord(REF_DATE, -1.0, 1, null));
        assertThrows(IllegalArgumentException.class, () -> linked.setAmount(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> linked.setAmount(Double.POSITIVE_INFINITY));
    }

    @Test
    void foodGettersSettersAndValidation() {
        FoodCategory cat = FoodCategory.values()[0];
        UnitType unit = UnitType.values()[0];

        Food empty = new Food();
        empty.setId(11);
        empty.setName("  Mela  ");
        empty.setCategory(cat);
        empty.setUnitType(unit);
        empty.setKcalPerUnit(52.0);
        assertEquals(11, empty.getId());
        assertEquals("Mela", empty.getName());
        assertEquals(cat, empty.getCategory());
        assertEquals(unit, empty.getUnitType());
        assertEquals(52.0, empty.getKcalPerUnit());
        assertTrue(empty.toString().contains("Mela"));

        Food built = new Food("Acqua", cat, unit, 0.0);
        assertEquals(0.0, built.getKcalPerUnit());

        assertThrows(IllegalArgumentException.class, () -> new Food(null, cat, unit, 1.0));
        assertThrows(IllegalArgumentException.class, () -> new Food(" ", cat, unit, 1.0));
        assertThrows(IllegalArgumentException.class, () -> new Food("Pane", null, unit, 1.0));
        assertThrows(IllegalArgumentException.class, () -> new Food("Pane", cat, null, 1.0));
        assertThrows(IllegalArgumentException.class, () -> new Food("Pane", cat, unit, -1.0));
        assertThrows(IllegalArgumentException.class, () -> built.setKcalPerUnit(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> built.setKcalPerUnit(Double.POSITIVE_INFINITY));
    }

    @Test
    void mealAndRecipeIngredientGettersSettersAndValidation() {
        DayOfWeek day = DayOfWeek.values()[0];
        MealType type = MealType.values()[0];

        Meal empty = new Meal();
        empty.setId(3);
        empty.setName("  Pasta al pomodoro ");
        empty.setRecipeProcedure("Cuocere 10 minuti");
        empty.setTotalKcal(450.0);
        empty.setDay(day);
        empty.setTime(type);
        empty.setConsumed(true);
        empty.setWeeklyMenuId(20);
        assertEquals(3, empty.getId());
        assertEquals("Pasta al pomodoro", empty.getName());
        assertEquals("Cuocere 10 minuti", empty.getRecipeProcedure());
        assertEquals(450.0, empty.getTotalKcal());
        assertEquals(day, empty.getDay());
        assertEquals(type, empty.getTime());
        assertTrue(empty.isConsumed());
        assertEquals(20, empty.getWeeklyMenuId());
        assertTrue(empty.toString().contains("Pasta al pomodoro"));

        Meal built = new Meal("Insalata", null, 0.0, day, type);
        assertFalse(built.isConsumed());

        RecipeIngredient ri = new RecipeIngredient(100.0, 3, 15);
        ri.setId(7);
        ri.setMealId(3);
        ri.setFoodId(15);
        Food food = new Food("Pomodoro", FoodCategory.values()[0], UnitType.values()[0], 18.0);
        food.setId(99);
        ri.setFood(food);
        assertEquals(7, ri.getId());
        assertEquals(100.0, ri.getRequiredQuantity());
        assertEquals(3, ri.getMealId());
        assertEquals(99, ri.getFoodId());
        assertSame(food, ri.getFood());
        assertTrue(ri.toString().contains("100.0"));
        ri.setFood(null);
        assertNull(ri.getFood());

        RecipeIngredient defaultRi = new RecipeIngredient();
        assertEquals(1.0, defaultRi.getRequiredQuantity());

        built.addIngredient(ri);
        assertEquals(1, built.getIngredients().size());
        built.setIngredients(null);
        assertTrue(built.getIngredients().isEmpty());
        built.setIngredients(List.of(ri));
        assertEquals(1, built.getIngredients().size());

        assertThrows(IllegalArgumentException.class, () -> built.addIngredient(null));
        assertThrows(IllegalArgumentException.class, () -> built.setName(null));
        assertThrows(IllegalArgumentException.class, () -> built.setName("  "));
        assertThrows(IllegalArgumentException.class, () -> built.setTotalKcal(-1.0));
        assertThrows(IllegalArgumentException.class, () -> built.setTotalKcal(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> built.setTotalKcal(Double.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> built.setDay(null));
        assertThrows(IllegalArgumentException.class, () -> built.setTime(null));

        assertThrows(IllegalArgumentException.class, () -> new RecipeIngredient(0.0, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> new RecipeIngredient(-5.0, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> ri.setRequiredQuantity(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> ri.setRequiredQuantity(Double.POSITIVE_INFINITY));
    }

    @Test
    void pantryItemBoundariesDecreaseAndExpirationClock() {
        PantryItem empty = new PantryItem();
        assertThrows(IllegalStateException.class, () -> empty.isExpiringWithin24Hours(FIXED_CLOCK));
        assertThrows(IllegalArgumentException.class, () -> empty.isExpiringWithin24Hours(null));

        PantryItem item = new PantryItem(100.0, REF_DATE.plusDays(1), 1, 2);
        item.setId(4);
        item.setUserId(1);
        item.setFoodId(2);
        assertEquals(4, item.getId());
        assertEquals(1, item.getUserId());
        assertEquals(2, item.getFoodId());
        assertFalse(item.isDepleted());
        assertTrue(item.isExpiringWithin24Hours(FIXED_CLOCK));
        assertTrue(item.toString().contains("100.0"));

        Food food = new Food("Latte", FoodCategory.values()[0], UnitType.values()[0], 60.0);
        food.setId(55);
        item.setFood(food);
        assertEquals(55, item.getFoodId());
        assertSame(food, item.getFood());
        item.setFood(null);
        assertNull(item.getFood());

        item.setExpirationDate(REF_DATE.minusDays(1));
        assertTrue(item.isExpiringWithin24Hours(FIXED_CLOCK));
        item.setExpirationDate(REF_DATE.plusDays(2));
        assertFalse(item.isExpiringWithin24Hours(FIXED_CLOCK));

        item.setExpirationDate(LocalDate.now().plusDays(10));
        assertFalse(item.isExpiringWithin24Hours());

        item.decreaseQuantity(40.0);
        assertEquals(60.0, item.getQuantity());
        assertFalse(item.isDepleted());
        item.decreaseQuantity(100.0);
        assertEquals(0.0, item.getQuantity());
        assertTrue(item.isDepleted());

        assertThrows(IllegalArgumentException.class, () -> item.setQuantity(-0.01));
        assertThrows(IllegalArgumentException.class, () -> item.setQuantity(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> item.setQuantity(Double.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> item.decreaseQuantity(0.0));
        assertThrows(IllegalArgumentException.class, () -> item.decreaseQuantity(-1.0));
        assertThrows(IllegalArgumentException.class, () -> item.decreaseQuantity(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> item.decreaseQuantity(Double.POSITIVE_INFINITY));
        assertThrows(IllegalArgumentException.class, () -> item.setExpirationDate(null));
    }

    @Test
    void shoppingListAndItemGettersSettersAndValidation() {
        ShoppingList empty = new ShoppingList();
        assertEquals(ShoppingListStatus.DRAFT, empty.getStatus());
        empty.setId(6);
        empty.setCreationDate(REF_DATE);
        empty.setTotalSpent(25.5);
        empty.setStatus(ShoppingListStatus.ACTIVE);
        empty.setUserId(2);
        assertEquals(6, empty.getId());
        assertEquals(REF_DATE, empty.getCreationDate());
        assertEquals(25.5, empty.getTotalSpent());
        assertEquals(ShoppingListStatus.ACTIVE, empty.getStatus());
        assertEquals(2, empty.getUserId());
        assertTrue(empty.toString().contains("ACTIVE"));

        ShoppingList built = new ShoppingList(REF_DATE, 3);
        assertEquals(ShoppingListStatus.DRAFT, built.getStatus());
        assertThrows(IllegalArgumentException.class, () -> built.setCreationDate(null));
        assertThrows(IllegalArgumentException.class, () -> built.setStatus(null));
        assertThrows(IllegalArgumentException.class, () -> built.setTotalSpent(-1.0));
        assertThrows(IllegalArgumentException.class, () -> built.setTotalSpent(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> built.setTotalSpent(Double.POSITIVE_INFINITY));

        ShoppingListItem emptyItem = new ShoppingListItem();
        assertEquals(1.0, emptyItem.getQuantityToBuy());
        ShoppingListItem item = new ShoppingListItem(2.5, 6, 10);
        item.setId(8);
        item.setShoppingListId(6);
        item.setFoodId(10);
        assertEquals(8, item.getId());
        assertEquals(2.5, item.getQuantityToBuy());
        assertEquals(6, item.getShoppingListId());
        assertEquals(10, item.getFoodId());
        assertFalse(item.isBought());
        item.markAsBought();
        assertTrue(item.isBought());
        item.setBought(false);
        assertFalse(item.isBought());
        assertTrue(item.toString().contains("2.5"));

        assertThrows(IllegalArgumentException.class, () -> new ShoppingListItem(0.0, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> new ShoppingListItem(-2.0, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> item.setQuantityToBuy(Double.NaN));
        assertThrows(IllegalArgumentException.class, () -> item.setQuantityToBuy(Double.POSITIVE_INFINITY));
    }

    @Test
    void userBcryptHashingExclusionsLockoutAndValidation() {
        User fresh = new User();
        assertFalse(fresh.verifyPassword("anything"));

        User user = new User("  mario ", " mario@example.it ", "P4ssw0rd45!");
        user.setId(1);
        user.setDietPreference("  MEDITERRANEAN ");
        user.setTemporaryExclusions("aglio,cipolla");
        user.setFailedLoginAttempts(2);
        LocalDateTime until = LocalDateTime.of(2030, 6, 10, 12, 30);
        user.setLockoutUntil(until);
        user.setOnboardingCompleted(true);
        user.setResetToken("tok-123");
        user.setResetTokenExpiry(until.plusHours(1));

        assertEquals(1, user.getId());
        assertEquals("mario", user.getUsername());
        assertEquals("mario@example.it", user.getEmail());
        assertEquals("MEDITERRANEAN", user.getDietPreference());
        assertEquals("aglio,cipolla", user.getTemporaryExclusions());
        assertEquals(2, user.getFailedLoginAttempts());
        assertEquals(until, user.getLockoutUntil());
        assertTrue(user.isOnboardingCompleted());
        assertEquals("tok-123", user.getResetToken());
        assertEquals(until.plusHours(1), user.getResetTokenExpiry());
        assertTrue(user.verifyPassword("P4ssw0rd45!"));
        assertFalse(user.verifyPassword(null));
        assertFalse(user.verifyPassword("wrong"));

        String str = user.toString();
        assertTrue(str.contains("mario"));
        assertFalse(str.contains("tok-123"));
        assertFalse(str.contains(user.getPassword()));

        String existingHash = user.getPassword();
        user.setPasswordHash(existingHash);
        assertEquals(existingHash, user.getPassword());
        user.setPasswordHash("not-a-bcrypt-hash");
        assertFalse(user.verifyPassword("P4ssw0rd45!"));

        assertThrows(IllegalArgumentException.class, () -> user.setUsername(null));
        assertThrows(IllegalArgumentException.class, () -> user.setUsername("  "));
        assertThrows(IllegalArgumentException.class, () -> user.setEmail(null));
        assertThrows(IllegalArgumentException.class, () -> user.setEmail("  "));
        assertThrows(IllegalArgumentException.class, () -> user.setEmail("senza-chiocciola"));
        assertThrows(IllegalArgumentException.class, () -> user.setPassword(null));
        assertThrows(IllegalArgumentException.class, () -> user.setPassword(""));
        assertThrows(IllegalArgumentException.class, () -> user.setPasswordHash(null));
        assertThrows(IllegalArgumentException.class, () -> user.setPasswordHash(""));
        assertThrows(IllegalArgumentException.class, () -> user.setDietPreference(null));
        assertThrows(IllegalArgumentException.class, () -> user.setDietPreference("  "));
        assertThrows(IllegalArgumentException.class, () -> user.setDietPreference("x".repeat(101)));
        assertThrows(IllegalArgumentException.class, () -> user.setFailedLoginAttempts(-1));
    }

    @Test
    void weeklyMenuPeriodMealsPrioritizedItemsAndValidation() {
        WeeklyMenu empty = new WeeklyMenu();
        empty.setId(12);
        empty.setUserId(4);
        empty.setStartDate(REF_DATE);
        empty.setEndDate(REF_DATE.plusDays(6));
        assertEquals(12, empty.getId());
        assertEquals(4, empty.getUserId());
        assertEquals(REF_DATE, empty.getStartDate());
        assertEquals(REF_DATE.plusDays(6), empty.getEndDate());
        assertEquals("OMNIVORE", empty.getDietPreference());
        assertTrue(empty.toString().contains("OMNIVORE"));

        WeeklyMenu endFirst = new WeeklyMenu();
        endFirst.setEndDate(REF_DATE.plusDays(3));
        endFirst.setStartDate(REF_DATE);
        assertThrows(IllegalArgumentException.class, () -> endFirst.setStartDate(REF_DATE.plusDays(4)));
        assertThrows(IllegalArgumentException.class, () -> endFirst.setEndDate(REF_DATE.minusDays(1)));
        assertThrows(IllegalArgumentException.class, () -> endFirst.setStartDate(null));
        assertThrows(IllegalArgumentException.class, () -> endFirst.setEndDate(null));

        WeeklyMenu menu = new WeeklyMenu(REF_DATE, REF_DATE.plusDays(6), "VEGAN", 4);
        Meal m = new Meal("Zuppa", "Bollire", 300.0, DayOfWeek.values()[0], MealType.values()[0]);
        PantryItem p = new PantryItem(2.0, REF_DATE.plusDays(1), 4, 1);
        menu.setMeals(List.of(m));
        menu.setPrioritizedItems(List.of(p));
        assertEquals(1, menu.getMeals().size());
        assertEquals(1, menu.getPrioritizedItems().size());
        menu.setMeals(null);
        menu.setPrioritizedItems(null);
        assertTrue(menu.getMeals().isEmpty());
        assertTrue(menu.getPrioritizedItems().isEmpty());

        assertThrows(IllegalArgumentException.class, () -> menu.setPeriod(null, REF_DATE));
        assertThrows(IllegalArgumentException.class, () -> menu.setPeriod(REF_DATE, null));
        assertThrows(IllegalArgumentException.class, () -> menu.setPeriod(REF_DATE.plusDays(1), REF_DATE));
        assertThrows(IllegalArgumentException.class, () -> menu.setDietPreference(null));
        assertThrows(IllegalArgumentException.class, () -> menu.setDietPreference(" "));
        assertThrows(IllegalArgumentException.class, () -> menu.setDietPreference("d".repeat(101)));
    }

    @Test
    void allEnumsArePopulated() {
        assertTrue(DayOfWeek.values().length > 0);
        assertTrue(DietType.values().length > 0);
        assertTrue(FoodCategory.values().length > 0);
        assertTrue(MealType.values().length > 0);
        assertTrue(ShoppingListStatus.values().length > 0);
        assertTrue(UnitType.values().length > 0);
        assertNotNull(DietType.valueOf(DietType.values()[0].name()));
        assertNotEquals(0, DayOfWeek.values().length);
    }
}

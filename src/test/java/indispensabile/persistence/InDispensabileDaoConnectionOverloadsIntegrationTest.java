package indispensabile.persistence;

import static indispensabile.persistence.H2TestSupport.freshDb;
import static indispensabile.persistence.H2TestSupport.newUser;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Integrazione H2 degli overload con Connection (ODG_01): consumo pasto atomico.
 *
 * <p>Category Partition:
 * <ul>
 *   <li>esito transazione: commit (tutte le modifiche visibili) | rollback (nessuna modifica)</li>
 *   <li>markMealConsumed: pasto proprio | pasto di altro utente | connection null</li>
 *   <li>pantry: quantity &gt; 0 (update) | quantity = 0 (delete) | elemento di altro utente (filtro user_id)</li>
 *   <li>shopping list: food nuovo (insert) | food gia' presente non acquistato (somma) | lista altrui</li>
 * </ul>
 */
class InDispensabileDaoConnectionOverloadsIntegrationTest {

    private static final LocalDate REF = LocalDate.of(2030, 6, 10);

    private DBConnection db;
    private InDispensabileDAO dao;
    private User user;
    private User other;
    private Food food;
    private Meal meal;
    private PantryItem pantry;
    private ShoppingList list;

    @BeforeEach
    void setUp() {
        db = freshDb();
        dao = new InDispensabileDAO(db);
        user = newUser(dao, "a@example.com");
        other = newUser(dao, "b@example.com");
        food = new Food("OvlRiso", FoodCategory.OTHER, UnitType.GRAMS, 100.0);
        dao.saveFood(food);
        WeeklyMenu w = new WeeklyMenu(REF, REF.plusDays(6), "OMNIVORE", user.getId());
        DayOfWeek[] days = DayOfWeek.values();
        for (int i = 0; i < 14; i++) {
            Meal m = new Meal("Piatto" + i, "procedura", 500.0, days[(i / 2) % 7],
                    i % 2 == 0 ? MealType.LUNCH : MealType.DINNER);
            m.addIngredient(new RecipeIngredient(50.0, 0, food.getId()));
            w.getMeals().add(m);
        }
        dao.saveWeeklyMenu(w, null);
        meal = dao.findActiveWeeklyMenuByUser(user.getId(), REF).orElseThrow().getMeals().get(0);
        pantry = new PantryItem(200.0, REF.plusDays(5), user.getId(), food.getId());
        dao.savePantryItem(pantry);
        list = new ShoppingList(REF, user.getId());
        dao.saveShoppingList(list);
    }

    private void consume(boolean fail) {
        dao.executeInTransaction(c -> {
            assertTrue(dao.markMealConsumed(c, meal.getId(), user.getId()));
            pantry.setQuantity(50.0);
            assertTrue(dao.updatePantryItem(c, user.getId(), pantry));
            dao.addShoppingListItem(c, user.getId(), list.getId(),
                    new ShoppingListItem(30.0, list.getId(), food.getId()));
            if (fail) {
                throw new java.sql.SQLException("errore simulato");
            }
            return null;
        });
    }

    private boolean consumed() {
        return dao.findMealById(meal.getId(), user.getId()).orElseThrow().isConsumed();
    }

    @Test
    void commitPersistsAllChanges() {
        consume(false);
        assertTrue(consumed());
        assertEquals(50.0, dao.findPantryByUser(user.getId()).get(0).getQuantity());
        var items = dao.findShoppingListItems(user.getId(), list.getId());
        assertEquals(1, items.size());
        assertEquals(30.0, items.get(0).getQuantityToBuy());
    }

    @Test
    void rollbackRevertsAllChanges() {
        assertThrows(DataAccessException.class, () -> consume(true));
        assertFalse(consumed());
        assertEquals(200.0, dao.findPantryByUser(user.getId()).get(0).getQuantity());
        assertTrue(dao.findShoppingListItems(user.getId(), list.getId()).isEmpty());
    }

    @Test
    void deleteOverloadCommitAndRollback() {
        assertThrows(DataAccessException.class, () -> dao.executeInTransaction(c -> {
            assertTrue(dao.deletePantryItem(c, user.getId(), pantry.getId()));
            throw new java.sql.SQLException("errore simulato");
        }));
        assertEquals(1, dao.findPantryByUser(user.getId()).size());
        Boolean deleted = dao.executeInTransaction(c -> dao.deletePantryItem(c, user.getId(), pantry.getId()));
        assertTrue(deleted);
        assertTrue(dao.findPantryByUser(user.getId()).isEmpty());
    }

    @Test
    void userFilterBlocksForeignData() {
        dao.executeInTransaction(c -> {
            assertFalse(dao.markMealConsumed(c, meal.getId(), other.getId()));
            assertFalse(dao.deletePantryItem(c, other.getId(), pantry.getId()));
            assertFalse(dao.updatePantryItem(c, other.getId(), pantry));
            return null;
        });
        assertFalse(consumed());
        assertEquals(1, dao.findPantryByUser(user.getId()).size());
        assertThrows(DataAccessException.class, () -> dao.executeInTransaction(c -> {
            dao.addShoppingListItem(c, other.getId(), list.getId(),
                    new ShoppingListItem(1.0, list.getId(), food.getId()));
            return null;
        }));
    }

    @Test
    void shoppingItemSumsQuantityForSameFood() {
        dao.executeInTransaction(c -> {
            dao.addShoppingListItem(c, user.getId(), list.getId(),
                    new ShoppingListItem(10.0, list.getId(), food.getId()));
            dao.addShoppingListItem(c, user.getId(), list.getId(),
                    new ShoppingListItem(5.0, list.getId(), food.getId()));
            return null;
        });
        var items = dao.findShoppingListItems(user.getId(), list.getId());
        assertEquals(1, items.size());
        assertEquals(15.0, items.get(0).getQuantityToBuy());
    }

    @Test
    void nullConnectionRejected() {
        assertThrows(IllegalArgumentException.class, () -> dao.markMealConsumed(null, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> dao.deletePantryItem(null, 1));
        assertThrows(IllegalArgumentException.class, () -> dao.updatePantryItem(null, pantry));
    }

    @Test
    void publicSignaturesStillWork() {
        assertTrue(dao.markMealConsumed(meal.getId(), user.getId()));
        assertTrue(consumed());
        assertTrue(dao.updatePantryItem(pantry));
        assertTrue(dao.deletePantryItem(pantry.getId()));
    }
}

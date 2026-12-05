package indispensabile.persistence;

import static indispensabile.persistence.H2TestSupport.count;
import static indispensabile.persistence.H2TestSupport.exec;
import static indispensabile.persistence.H2TestSupport.freshDb;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Smoke test dello schema H2 (Onda 0).
 *
 * <p>Category Partition vincoli CHECK/UNIQUE:
 * <ul>
 *   <li>food.category: valido (OTHER) | invalido ('JUNK', minuscolo 'fruit', vuoto)</li>
 *   <li>food.unit_type: valido (GRAMS) | invalido ('OUNCES')</li>
 *   <li>pantry_item.quantity: -0.01 (rifiutata, boundary) | 0 (ok) | &gt;0 (ok)</li>
 *   <li>shopping_list.status: 4 valori validi | invalido ('PENDING')</li>
 *   <li>expense_record.shopping_list_id: piu' NULL (ok) | due uguali non-NULL (rifiutati)</li>
 * </ul>
 */
class SchemaIntegrationTest {

    /** Alimenti presenti in seed.sql (catalogo base + estensione cucina italiana). */
    private static final long SEED_FOOD_COUNT = 281L;

    private static final List<String> TABLES = List.of("user", "allergen", "balance", "food", "pantry_item",
            "shopping_list", "shopping_list_item", "expense_record", "weekly_menu", "weekly_menu_pantry",
            "meal", "recipe_ingredient");

    private static String insertFood(String category, String unit) {
        return "INSERT INTO food (name, category, unit_type, kcal_per_unit) VALUES ('X_" + System.nanoTime()
                + "', '" + category + "', '" + unit + "', 1.0)";
    }

    private static void seedUser(DBConnection db) throws SQLException {
        exec(db, "INSERT INTO `user` (username, email, password) VALUES ('u','u@x.it','h')");
    }

    @Test
    void twelveTablesCreated() {
        DBConnection db = freshDb();
        for (String t : TABLES) {
            String quoted = t.equals("user") ? "`user`" : t;
            assertEquals(0L, count(db, "SELECT COUNT(*) FROM " + quoted + " WHERE 1=0"),
                    "tabella mancante: " + t);
        }
        assertEquals(12L, count(db, "SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES "
                + "WHERE TABLE_SCHEMA = 'public' AND TABLE_TYPE = 'BASE TABLE'"));
    }

    @Test
    void seedHasExpandedFoodCatalogAndIsIdempotent() {
        String url = H2TestSupport.newUrl();
        DBConnection db = new DBConnection(url, "sa", "");
        assertEquals(SEED_FOOD_COUNT, count(db, "SELECT COUNT(*) FROM food"));
        DBConnection.resetInitializationCache();
        new DBConnection(url, "sa", "");
        assertEquals(SEED_FOOD_COUNT, count(db, "SELECT COUNT(*) FROM food"));
        assertEquals(12L, count(db, "SELECT COUNT(*) FROM INFORMATION_SCHEMA.TABLES "
                + "WHERE TABLE_SCHEMA = 'public' AND TABLE_TYPE = 'BASE TABLE'"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"JUNK", "fruit", ""})
    void foodInvalidCategoryRejected(String category) {
        DBConnection db = freshDb();
        assertThrows(SQLException.class, () -> exec(db, insertFood(category, "GRAMS")));
    }

    @Test
    void foodInvalidUnitTypeRejected() {
        DBConnection db = freshDb();
        assertThrows(SQLException.class, () -> exec(db, insertFood("OTHER", "OUNCES")));
    }

    @Test
    void foodValidCategoryAndUnitAccepted() throws SQLException {
        DBConnection db = freshDb();
        exec(db, insertFood("OTHER", "GRAMS"));
        assertEquals(SEED_FOOD_COUNT + 1, count(db, "SELECT COUNT(*) FROM food"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.01", "-5"})
    void pantryNegativeQuantityRejected(String qty) throws SQLException {
        DBConnection db = freshDb();
        seedUser(db);
        assertThrows(SQLException.class, () -> exec(db,
                "INSERT INTO pantry_item (quantity, expiration_date, user_id, food_id) "
                        + "VALUES (" + qty + ", '2030-01-01', 1, 1)"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.01", "100"})
    void pantryNonNegativeQuantityAccepted(String qty) throws SQLException {
        DBConnection db = freshDb();
        seedUser(db);
        exec(db, "INSERT INTO pantry_item (quantity, expiration_date, user_id, food_id) "
                + "VALUES (" + qty + ", '2030-01-01', 1, 1)");
        assertEquals(1L, count(db, "SELECT COUNT(*) FROM pantry_item"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"DRAFT", "ACTIVE", "COMPLETED", "CANCELLED"})
    void shoppingListValidStatusAccepted(String status) throws SQLException {
        DBConnection db = freshDb();
        seedUser(db);
        exec(db, "INSERT INTO shopping_list (creation_date, status, user_id) VALUES ('2030-01-01','" + status + "',1)");
        assertEquals(1L, count(db, "SELECT COUNT(*) FROM shopping_list"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"PENDING", "draft", ""})
    void shoppingListInvalidStatusRejected(String status) throws SQLException {
        DBConnection db = freshDb();
        seedUser(db);
        assertThrows(SQLException.class, () -> exec(db,
                "INSERT INTO shopping_list (creation_date, status, user_id) VALUES ('2030-01-01','" + status + "',1)"));
    }

    @Test
    void expenseRecordNullShoppingListIdMultipleAllowedButDuplicateNonNullRejected() throws SQLException {
        DBConnection db = freshDb();
        seedUser(db);
        exec(db, "INSERT INTO balance (total_spent, user_id) VALUES (0.00, 1)");
        exec(db, "INSERT INTO shopping_list (creation_date, status, user_id) VALUES ('2030-01-01','ACTIVE',1)");
        exec(db, "INSERT INTO expense_record (`date`, amount, balance_id, shopping_list_id) VALUES ('2030-01-01', 1.00, 1, NULL)");
        exec(db, "INSERT INTO expense_record (`date`, amount, balance_id, shopping_list_id) VALUES ('2030-01-02', 2.00, 1, NULL)");
        assertEquals(2L, count(db, "SELECT COUNT(*) FROM expense_record WHERE shopping_list_id IS NULL"));
        exec(db, "INSERT INTO expense_record (`date`, amount, balance_id, shopping_list_id) VALUES ('2030-01-03', 3.00, 1, 1)");
        assertThrows(SQLException.class, () -> exec(db,
                "INSERT INTO expense_record (`date`, amount, balance_id, shopping_list_id) VALUES ('2030-01-04', 4.00, 1, 1)"));
        assertTrue(count(db, "SELECT COUNT(*) FROM expense_record") == 3L);
    }
}

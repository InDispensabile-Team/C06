package indispensabile.testCategoryPartition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import indispensabile.logic.CheckoutItem;
import indispensabile.logic.ShoppingListControl;
import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.Food;
import indispensabile.model.ShoppingList;
import indispensabile.model.ShoppingListItem;
import indispensabile.model.User;
import indispensabile.model.enums.FoodCategory;
import indispensabile.model.enums.ShoppingListStatus;
import indispensabile.model.enums.UnitType;
import indispensabile.persistence.DBConnection;
import indispensabile.persistence.InDispensabileDAO;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * UC_GLS_06 - Checkout Lista Spesa (TCS 1.6). Metodo target: ShoppingListControl.checkoutShoppingList.
 *
 * <p>Categorie, Scelte e Vincoli:
 * <ul>
 *   <li>Stato Lista Attiva [SL]: SL1 lista assente/non ACTIVE/vuota [errore];
 *       SL2 lista ACTIVE con &gt;= 1 prodotti [PROPERTY_SL_OK]</li>
 *   <li>Valore Quantita [QT] [if PROPERTY_SL_OK]: QT1 quantity &lt;= 0 [errore];
 *       QT2 quantity &gt; 0 [PROPERTY_QT_OK]</li>
 *   <li>Validita Scadenza [DS] [if PROPERTY_QT_OK]: DS1 null o &lt; oggi [errore];
 *       DS2 &gt;= oggi [PROPERTY_DS_OK]</li>
 *   <li>Validita Importo [IM] [if PROPERTY_DS_OK]: IM1 totalSpent &lt; 0 [errore];
 *       IM2 totalSpent &gt;= 0 [PROPERTY_IM_OK]</li>
 *   <li>Stato Transazione [CN] [if PROPERTY_IM_OK]: CN1 errore SQL, rollback [errore];
 *       CN2 commit atomico su shopping_list, pantry_item, expense_record, balance [PROPERTY_CN_OK]</li>
 * </ul>
 * Boundary extra: expirationDate == oggi, totalSpent == 0.
 * Clock fisso: 2026-10-15 (2026-10-28 valida, 2026-10-10 scaduta). DB: H2 in-memory reale.
 * Tutte le query di supporto usano PreparedStatement (ODG_02); i foodId usati appartengono alla lista attiva.
 */
@ExtendWith(CategoryPartitionReportExtension.class)
class CheckoutListaSpesaCPTest {

    private static final String UC = "UC_GLS_06 - Checkout Lista Spesa";
    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-10-15T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate VALID_EXP = LocalDate.of(2026, 10, 28);

    private DBConnection db;
    private InDispensabileDAO dao;
    private ShoppingListControl control;
    private User user;
    private Food chicken;

    @BeforeEach
    void setUp() {
        String url = "jdbc:h2:mem:t" + UUID.randomUUID().toString().replace("-", "")
                + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1";
        db = new DBConnection(url, "sa", "");
        dao = new InDispensabileDAO(db);
        control = new ShoppingListControl(dao, CLOCK);
        user = new User("marco", "marco" + UUID.randomUUID() + "@test.it", "P4ssw0rd45!");
        dao.saveUser(user);
        chicken = new Food("Petto di pollo " + UUID.randomUUID(), FoodCategory.MEAT, UnitType.GRAMS, 1.0);
        dao.saveFood(chicken);
    }

    private ShoppingList activeListWithChicken() {
        ShoppingList list = control.getActiveShoppingList(user.getId());
        dao.addShoppingListItem(user.getId(), list.getId(), new ShoppingListItem(400.0, list.getId(), chicken.getId()));
        return list;
    }

    private long count(String sql, Object... params) {
        return (long) scalar(sql, params);
    }

    private double scalar(String sql, Object... params) {
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getDouble(1);
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    private String statusOf(int listId) {
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT status FROM shopping_list WHERE id = ?")) {
            ps.setInt(1, listId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getString(1);
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    private void assertNothingChanged(int listId) {
        assertEquals(ShoppingListStatus.ACTIVE, dao.findActiveShoppingListByUser(user.getId()).orElseThrow().getStatus());
        assertEquals(listId, dao.findActiveShoppingListByUser(user.getId()).orElseThrow().getId());
        assertEquals(0, dao.findPantryByUser(user.getId()).size());
        assertEquals(0, dao.findExpensesByUser(user.getId()).size());
        assertEquals(0.0, dao.findBalanceByUser(user.getId()).orElseThrow().getTotalSpent(), 0.0001);
    }

    @Test
    @DisplayName("TC_GLS_CHK_01 [SL1] - Lista vuota: 'La tua lista della spesa e' vuota'")
    @CategoryPartitionCase(id = "TC_GLS_CHK_01", useCase = UC, frame = "SL1",
            oracle = "Procedura interrotta con messaggio 'La tua lista della spesa è vuota'; nessuna modifica")
    void tcGlsChk01_listaVuota() {
        ShoppingList list = control.getActiveShoppingList(user.getId());
        ValidationException ex = assertThrows(ValidationException.class, () ->
                control.checkoutShoppingList(user.getId(), list.getId(),
                        List.of(new CheckoutItem(chicken.getId(), 400.0, VALID_EXP)), 20.0));
        assertEquals("La tua lista della spesa è vuota", ex.getMessage());
        assertEquals("La tua lista della spesa è vuota", ShoppingListControl.EMPTY_CHECKOUT_MESSAGE);
        assertNothingChanged(list.getId());
    }

    @ParameterizedTest(name = "quantity = {0}")
    @ValueSource(doubles = {0.0, -200.0})
    @DisplayName("TC_GLS_CHK_02 [SL2, QT1] - Quantita 0: ValidationException, nessun trasferimento")
    @CategoryPartitionCase(id = "TC_GLS_CHK_02", useCase = UC, frame = "SL2, QT1",
            oracle = "ValidationException; nessun prodotto in dispensa, lista ACTIVE, nessuna spesa")
    void tcGlsChk02_quantitaNonPositiva(double q) {
        ShoppingList list = activeListWithChicken();
        assertThrows(ValidationException.class, () -> control.checkoutShoppingList(user.getId(), list.getId(),
                List.of(new CheckoutItem(chicken.getId(), q, VALID_EXP)), 20.0));
        assertNothingChanged(list.getId());
    }

    @ParameterizedTest(name = "expirationDate = {0}")
    @NullSource
    @ValueSource(strings = {"2026-10-10", "2026-10-14"})
    @DisplayName("TC_GLS_CHK_03 [SL2, QT2, DS1] - Scadenza passata o nulla: ValidationException")
    @CategoryPartitionCase(id = "TC_GLS_CHK_03", useCase = UC, frame = "SL2, QT2, DS1",
            oracle = "ValidationException per scadenza nulla/precedente a oggi (2026-10-15); nessun salvataggio")
    void tcGlsChk03_scadenzaNonValida(String date) {
        LocalDate d = date == null ? null : LocalDate.parse(date);
        ShoppingList list = activeListWithChicken();
        assertThrows(ValidationException.class, () -> control.checkoutShoppingList(user.getId(), list.getId(),
                List.of(new CheckoutItem(chicken.getId(), 400.0, d)), 20.0));
        assertNothingChanged(list.getId());
    }

    @Test
    @DisplayName("TC_GLS_CHK_03 [SL2, QT2, DS2] boundary - Scadenza == oggi: accettata")
    @CategoryPartitionCase(id = "TC_GLS_CHK_03_BVA", useCase = UC, frame = "SL2, QT2, DS2",
            oracle = "Boundary expirationDate == oggi (2026-10-15): checkout completato, PantryItem con scadenza oggi")
    void tcGlsChk03_boundaryScadenzaOggi() {
        LocalDate today = LocalDate.now(CLOCK);
        ShoppingList list = activeListWithChicken();
        control.checkoutShoppingList(user.getId(), list.getId(),
                List.of(new CheckoutItem(chicken.getId(), 400.0, today)), 20.0);
        assertEquals("COMPLETED", statusOf(list.getId()));
        assertEquals(1, dao.findPantryByUser(user.getId()).size());
        assertEquals(today, dao.findPantryByUser(user.getId()).get(0).getExpirationDate());
    }

    @Test
    @DisplayName("TC_GLS_CHK_04 [SL2, QT2, DS2, IM1] - Importo negativo: ValidationException")
    @CategoryPartitionCase(id = "TC_GLS_CHK_04", useCase = UC, frame = "SL2, QT2, DS2, IM1",
            oracle = "ValidationException per importo -5.00; nessuno stato alterato su DB")
    void tcGlsChk04_importoNegativo() {
        ShoppingList list = activeListWithChicken();
        assertThrows(ValidationException.class, () -> control.checkoutShoppingList(user.getId(), list.getId(),
                List.of(new CheckoutItem(chicken.getId(), 400.0, VALID_EXP)), -5.0));
        assertNothingChanged(list.getId());
    }

    @Test
    @DisplayName("TC_GLS_CHK_04 [SL2, QT2, DS2, IM2] boundary - totalSpent == 0: accettato")
    @CategoryPartitionCase(id = "TC_GLS_CHK_04_BVA", useCase = UC, frame = "SL2, QT2, DS2, IM2",
            oracle = "Boundary totalSpent == 0: checkout completato, balance invariato a 0.00")
    void tcGlsChk04_boundaryImportoZero() {
        ShoppingList list = activeListWithChicken();
        control.checkoutShoppingList(user.getId(), list.getId(),
                List.of(new CheckoutItem(chicken.getId(), 400.0, VALID_EXP)), 0.0);
        assertEquals("COMPLETED", statusOf(list.getId()));
        assertEquals(1, dao.findPantryByUser(user.getId()).size());
        assertEquals(0.0, dao.findBalanceByUser(user.getId()).orElseThrow().getTotalSpent(), 0.0001);
    }

    @Test
    @DisplayName("TC_GLS_CHK_05 [SL2, QT2, DS2, IM2, CN1] - Errore SQL a meta' transazione: rollback ACID")
    @CategoryPartitionCase(id = "TC_GLS_CHK_05", useCase = UC, frame = "SL2, QT2, DS2, IM2, CN1",
            oracle = "Rollback ACID (RNF_R_01): lista resta ACTIVE, nessun PantryItem, nessun ExpenseRecord, balance invariato")
    void tcGlsChk05_rollbackAcid() throws SQLException {
        ShoppingList list = activeListWithChicken();
        // Errore SQL dopo update lista e carico dispensa: expense_record non esiste piu'
        try (Connection c = db.getConnection();
             PreparedStatement ps = c.prepareStatement("DROP TABLE expense_record")) {
            ps.execute();
        }
        assertThrows(DataAccessException.class, () -> control.checkoutShoppingList(user.getId(), list.getId(),
                List.of(new CheckoutItem(chicken.getId(), 400.0, VALID_EXP)), 20.0));
        assertEquals(ShoppingListStatus.ACTIVE.name(),
                dao.findActiveShoppingListByUser(user.getId()).orElseThrow().getStatus().name());
        assertEquals(0L, count("SELECT COUNT(*) FROM pantry_item"));
        assertEquals(0.0, scalar("SELECT total_spent FROM balance"), 0.0001);
        assertEquals(0.0, scalar("SELECT total_spent FROM shopping_list"), 0.0001);
    }

    @Test
    @DisplayName("TC_GLS_CHK_06 [SL2, QT2, DS2, IM2, CN2] - Commit atomico: 'Prodotti trasferiti con successo'")
    @CategoryPartitionCase(id = "TC_GLS_CHK_06", useCase = UC, frame = "SL2, QT2, DS2, IM2, CN2",
            oracle = "Commit: lista COMPLETED 20.00, PantryItem +400g (2026-10-28), ExpenseRecord 20.00, Balance 20.00, messaggio di successo")
    void tcGlsChk06_commitCompleto() {
        ShoppingList list = activeListWithChicken();
        control.checkoutShoppingList(user.getId(), list.getId(),
                List.of(new CheckoutItem(chicken.getId(), 400.0, VALID_EXP)), 20.0);

        assertEquals("Prodotti trasferiti con successo nella tua dispensa!",
                ShoppingListControl.CHECKOUT_SUCCESS_MESSAGE);
        assertEquals("COMPLETED", statusOf(list.getId()));
        assertEquals(20.0, scalar("SELECT total_spent FROM shopping_list WHERE id = ?", list.getId()), 0.0001);
        assertEquals(1, dao.findPantryByUser(user.getId()).size());
        assertEquals(400.0, dao.findPantryByUser(user.getId()).get(0).getQuantity(), 0.0001);
        assertEquals(VALID_EXP, dao.findPantryByUser(user.getId()).get(0).getExpirationDate());
        assertEquals(1, dao.findExpensesByUser(user.getId()).size());
        assertEquals(20.0, dao.findExpensesByUser(user.getId()).get(0).getAmount(), 0.0001);
        assertEquals(list.getId(), dao.findExpensesByUser(user.getId()).get(0).getShoppingListId());
        assertEquals(20.0, dao.findBalanceByUser(user.getId()).orElseThrow().getTotalSpent(), 0.0001);
        assertTrue(dao.findActiveShoppingListByUser(user.getId()).isEmpty());
    }
}

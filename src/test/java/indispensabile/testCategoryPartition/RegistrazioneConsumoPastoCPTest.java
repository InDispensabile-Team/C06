package indispensabile.testCategoryPartition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verifyNoInteractions;

import indispensabile.logic.AIPlanningFacade;
import indispensabile.logic.MealConsumptionContext;
import indispensabile.logic.MealPlanControl;
import indispensabile.logic.PantryControl;
import indispensabile.logic.ShoppingListControl;
import indispensabile.logic.TransactionalObserver;
import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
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
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * UC_GIA_02 - Registrazione Consumo Pasto (TCS 1.2). Metodo target: MealPlanControl.recordMealConsumption
 * (Observer Push: 1o PantryControl, 2o ShoppingListControl).
 *
 * <p>Categorie, Scelte e Vincoli:
 * <ul>
 *   <li>Validita Pasto [SP]: SP1 meal null o isConsumed [errore]; SP2 meal != null e non consumato [PROPERTY_SP_OK]</li>
 *   <li>Scelta Conferma [AZ] [if PROPERTY_SP_OK]: AZ1 "Annulla" [errore]; AZ2 "Conferma Consumo" [PROPERTY_AZ_OK]</li>
 *   <li>Validita Dosi [DI] [if PROPERTY_AZ_OK]: DI1 almeno una dose &lt;= 0 [errore];
 *       DI2 tutte le dosi &gt; 0 [PROPERTY_DI_OK]</li>
 *   <li>Presenza DB [ID] [if PROPERTY_DI_OK]: ID1 ingrediente mancante in dispensa [errore];
 *       ID2 tutti presenti [PROPERTY_ID_OK]</li>
 *   <li>Stato Connessione [CN] [if PROPERTY_ID_OK]: CN1 SQLException a meta transazione, rollback [errore];
 *       CN2 commit OK [PROPERTY_CN_OK]</li>
 *   <li>Esito Scorte [GR] [if PROPERTY_CN_OK]: GR1 giacenze residue &gt; 0 [PROPERTY_GR_POS];
 *       GR2 almeno un ingrediente a 0, rimozione + auto-aggiunta in lista (RF_GDP_09) [PROPERTY_GR_ZERO]</li>
 * </ul>
 * Clock fisso 2026-10-15. DB: H2 in-memory reale con rollback ACID (RNF_R_01); ordine Observer con
 * Mockito.inOrder su spy di PantryControl e ShoppingListControl.
 * AZ1 ("Annulla") e' un'azione di sola UI: il Controller non viene invocato (verificato con verifyNoInteractions).
 */
@ExtendWith(CategoryPartitionReportExtension.class)
@ExtendWith(MockitoExtension.class)
class RegistrazioneConsumoPastoCPTest {

    private static final String UC = "UC_GIA_02 - Registrazione Consumo Pasto";
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-10-15T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate REF = LocalDate.of(2026, 10, 15);
    private static final LocalDate PANTRY_EXP = LocalDate.of(2026, 10, 25);

    private InDispensabileDAO dao;
    private User user;
    private Food rice;
    private Food chicken;
    private ShoppingList list;
    private Meal meal;
    private PantryControl pantryControl;
    private ShoppingListControl shoppingListControl;
    private MealPlanControl control;

    @BeforeEach
    void setUp() {
        String url = "jdbc:h2:mem:t" + UUID.randomUUID().toString().replace("-", "")
                + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1";
        dao = new InDispensabileDAO(new DBConnection(url, "sa", ""));
        user = new User("marco", "marco" + UUID.randomUUID() + "@test.it", "P4ssw0rd45!");
        dao.saveUser(user);
        rice = new Food("Riso " + UUID.randomUUID(), FoodCategory.OTHER, UnitType.GRAMS, 3.6);
        chicken = new Food("Petto di pollo " + UUID.randomUUID(), FoodCategory.MEAT, UnitType.GRAMS, 1.1);
        dao.saveFood(rice);
        dao.saveFood(chicken);

        WeeklyMenu menu = new WeeklyMenu(REF, REF.plusDays(6), "OMNIVORE", user.getId());
        DayOfWeek[] days = DayOfWeek.values();
        for (int i = 0; i < 14; i++) {
            Meal m = new Meal("Riso e Petto di Pollo " + i, "procedura", 600.0, days[(i / 2) % 7],
                    i % 2 == 0 ? MealType.LUNCH : MealType.DINNER);
            m.addIngredient(new RecipeIngredient(100.0, 0, rice.getId()));
            m.addIngredient(new RecipeIngredient(200.0, 0, chicken.getId()));
            menu.getMeals().add(m);
        }
        dao.saveWeeklyMenu(menu, null);
        meal = dao.findActiveWeeklyMenuByUser(user.getId(), REF).orElseThrow().getMeals().get(0);

        list = new ShoppingList(REF, user.getId());
        dao.saveShoppingList(list);

        pantryControl = spy(new PantryControl(dao, CLOCK));
        shoppingListControl = spy(new ShoppingListControl(dao, CLOCK));
        control = new MealPlanControl(dao, mock(AIPlanningFacade.class), CLOCK);
    }

    private void attachOrdered() {
        control.attach(pantryControl);
        control.attach(shoppingListControl);
    }

    private void pantry(double riceQty, Double chickenQty) {
        dao.savePantryItem(new PantryItem(riceQty, PANTRY_EXP, user.getId(), rice.getId()));
        if (chickenQty != null) {
            dao.savePantryItem(new PantryItem(chickenQty, PANTRY_EXP, user.getId(), chicken.getId()));
        }
    }

    private Meal freshMeal() {
        return dao.findMealById(meal.getId(), user.getId()).orElseThrow();
    }

    private boolean consumedOnDb() {
        return freshMeal().isConsumed();
    }

    /** Quantita in dispensa per foodId, -1 se assente. */
    private double pantryQty(int foodId) {
        return dao.findPantryByUser(user.getId()).stream()
                .filter(p -> p.getFoodId() == foodId).mapToDouble(PantryItem::getQuantity)
                .findFirst().orElse(-1.0);
    }

    private List<ShoppingListItem> listItems() {
        return dao.findShoppingListItems(user.getId(), list.getId());
    }

    @Test
    @DisplayName("TC_GIA_RCP_01 [SP1] - Pasto nullo o gia consumato: operazione rifiutata")
    @CategoryPartitionCase(id = "TC_GIA_RCP_01", useCase = UC, frame = "SP1",
            oracle = "Operazione rifiutata (ValidationException); nessuna modifica a pasto, dispensa o lista della spesa")
    void tcGiaRcp01_pastoNulloOConsumato() {
        pantry(500.0, 400.0);
        attachOrdered();
        Meal consumed = freshMeal();
        consumed.setConsumed(true);

        ValidationException ex = assertThrows(ValidationException.class,
                () -> control.recordMealConsumption(user.getId(), consumed, Map.of(rice.getId(), 100.0)));
        assertEquals(MealPlanControl.ALREADY_CONSUMED_MESSAGE, ex.getMessage());
        assertThrows(ValidationException.class, () -> control.recordMealConsumption(user.getId(), null));

        assertFalse(consumedOnDb());
        assertEquals(500.0, pantryQty(rice.getId()), 0.0001);
        assertEquals(400.0, pantryQty(chicken.getId()), 0.0001);
        assertTrue(listItems().isEmpty());
    }

    @Test
    @DisplayName("TC_GIA_RCP_02 [SP2, AZ1] - Clic su Annulla: nessuna modifica su DB")
    @CategoryPartitionCase(id = "TC_GIA_RCP_02", useCase = UC, frame = "SP2, AZ1",
            oracle = "Operazione annullata senza errori; isConsumed resta false, dispensa invariata (Riso 500g, Pollo 400g)")
    void tcGiaRcp02_annulla() {
        pantry(500.0, 400.0);
        attachOrdered();
        boolean confirmed = false; // AZ1: il Controller non viene invocato

        if (confirmed) {
            control.recordMealConsumption(user.getId(), freshMeal());
        }

        verifyNoInteractions(pantryControl, shoppingListControl);
        assertFalse(consumedOnDb());
        assertEquals(500.0, pantryQty(rice.getId()), 0.0001);
        assertEquals(400.0, pantryQty(chicken.getId()), 0.0001);
        assertTrue(listItems().isEmpty());
    }

    @Test
    @DisplayName("TC_GIA_RCP_03 [SP2, AZ2, DI1] - Dose <= 0: validazione bloccata prima del DB")
    @CategoryPartitionCase(id = "TC_GIA_RCP_03", useCase = UC, frame = "SP2, AZ2, DI1",
            oracle = "ValidationException; richiesta bloccata prima di toccare il DB, pasto non consumato")
    void tcGiaRcp03_doseNonPositiva() {
        pantry(500.0, 400.0);
        attachOrdered();

        ValidationException zero = assertThrows(ValidationException.class, () -> control.recordMealConsumption(
                user.getId(), freshMeal(), Map.of(rice.getId(), 100.0, chicken.getId(), 0.0)));
        assertEquals(MealPlanControl.INVALID_DOSE_MESSAGE, zero.getMessage());
        assertThrows(ValidationException.class, () -> control.recordMealConsumption(
                user.getId(), freshMeal(), Map.of(rice.getId(), 100.0, chicken.getId(), -50.0)));

        verifyNoInteractions(pantryControl, shoppingListControl);
        assertFalse(consumedOnDb());
        assertEquals(500.0, pantryQty(rice.getId()), 0.0001);
        assertEquals(400.0, pantryQty(chicken.getId()), 0.0001);
    }

    @Test
    @DisplayName("TC_GIA_RCP_04 [SP2, AZ2, DI2, ID1] - Ingredienti mancanti: messaggio esatto RAD")
    @CategoryPartitionCase(id = "TC_GIA_RCP_04", useCase = UC, frame = "SP2, AZ2, DI2, ID1",
            oracle = "Messaggio esatto 'Impossibile recuperare gli ingredienti: verificare la dispensa'; nessuna scorta modificata")
    void tcGiaRcp04_ingredientiMancanti() {
        pantry(500.0, null); // Petto di pollo assente
        attachOrdered();

        ValidationException ex = assertThrows(ValidationException.class, () -> control.recordMealConsumption(
                user.getId(), freshMeal(), Map.of(rice.getId(), 100.0, chicken.getId(), 200.0)));

        assertEquals("Impossibile recuperare gli ingredienti: verificare la dispensa", ex.getMessage());
        assertEquals(MealPlanControl.MISSING_INGREDIENTS_MESSAGE, ex.getMessage());
        verifyNoInteractions(pantryControl, shoppingListControl);
        assertFalse(consumedOnDb());
        assertEquals(500.0, pantryQty(rice.getId()), 0.0001);
        assertEquals(-1.0, pantryQty(chicken.getId()), 0.0001);
    }

    @Test
    @DisplayName("TC_GIA_RCP_05 [SP2, AZ2, DI2, ID2, CN1] - Errore SQL a meta transazione: rollback ACID")
    @CategoryPartitionCase(id = "TC_GIA_RCP_05", useCase = UC, frame = "SP2, AZ2, DI2, ID2, CN1",
            oracle = "Rollback ACID (RNF_R_01): pasto e dispensa ripristinati; messaggio 'Errore di aggiornamento dispensa: riprovare'")
    void tcGiaRcp05_rollbackAcid() {
        pantry(500.0, 400.0);
        control.attach(pantryControl);
        // SQLException dopo markMealConsumed e dopo lo scalamento Pantry, prima di ShoppingList
        control.attach(new FailingTransactionalObserver());
        control.attach(shoppingListControl);

        DataAccessException ex = assertThrows(DataAccessException.class, () -> control.recordMealConsumption(
                user.getId(), freshMeal(), Map.of(rice.getId(), 100.0, chicken.getId(), 200.0)));

        assertEquals("Errore di aggiornamento dispensa: riprovare", ex.getMessage());
        assertEquals(MealPlanControl.DB_ERROR_MESSAGE, ex.getMessage());
        assertFalse(consumedOnDb());
        assertEquals(500.0, pantryQty(rice.getId()), 0.0001);
        assertEquals(400.0, pantryQty(chicken.getId()), 0.0001);
        assertTrue(listItems().isEmpty());
    }

    @Test
    @DisplayName("TC_GIA_RCP_06 [SP2, AZ2, DI2, ID2, CN2, GR1] - Commit: scorte scalate, nessuna aggiunta in lista")
    @CategoryPartitionCase(id = "TC_GIA_RCP_06", useCase = UC, frame = "SP2, AZ2, DI2, ID2, CN2, GR1",
            oracle = "isConsumed = true, Observer Pantry poi ShoppingList, Riso 400g e Pollo 200g, lista spesa invariata")
    void tcGiaRcp06_commitGiacenzePositive() throws SQLException {
        pantry(500.0, 400.0);
        attachOrdered();
        Meal input = freshMeal();

        control.recordMealConsumption(user.getId(), input, Map.of(rice.getId(), 100.0, chicken.getId(), 200.0));

        InOrder order = inOrder(pantryControl, shoppingListControl);
        order.verify(pantryControl).update(any(MealConsumptionContext.class), any(Meal.class));
        order.verify(shoppingListControl).update(any(MealConsumptionContext.class), any(Meal.class));
        assertTrue(input.isConsumed());
        assertTrue(consumedOnDb());
        assertEquals(400.0, pantryQty(rice.getId()), 0.0001);
        assertEquals(200.0, pantryQty(chicken.getId()), 0.0001);
        assertTrue(listItems().isEmpty());
    }

    @Test
    @DisplayName("TC_GIA_RCP_07 [SP2, AZ2, DI2, ID2, CN2, GR2] - Ingrediente azzerato: rimosso e aggiunto in lista")
    @CategoryPartitionCase(id = "TC_GIA_RCP_07", useCase = UC, frame = "SP2, AZ2, DI2, ID2, CN2, GR2",
            oracle = "isConsumed = true, Riso 400g, Petto di pollo rimosso e aggiunto alla lista spesa attiva (RF_GDP_09), ordine Pantry -> ShoppingList")
    void tcGiaRcp07_commitIngredienteAzzerato() throws SQLException {
        pantry(500.0, 200.0);
        attachOrdered();

        control.recordMealConsumption(user.getId(), freshMeal(),
                Map.of(rice.getId(), 100.0, chicken.getId(), 200.0));

        InOrder order = inOrder(pantryControl, shoppingListControl);
        order.verify(pantryControl).update(any(MealConsumptionContext.class), any(Meal.class));
        order.verify(shoppingListControl).update(any(MealConsumptionContext.class), any(Meal.class));
        assertTrue(consumedOnDb());
        assertEquals(400.0, pantryQty(rice.getId()), 0.0001);
        assertEquals(-1.0, pantryQty(chicken.getId()), 0.0001);
        List<ShoppingListItem> items = listItems();
        assertEquals(1, items.size());
        assertEquals(chicken.getId(), items.get(0).getFoodId());
    }

    /** Observer transazionale che lancia un errore SQL (CN1) dopo mark del pasto e scalamento dispensa. */
    private static final class FailingTransactionalObserver implements TransactionalObserver {
        @Override
        public void update(MealConsumptionContext ctx, Meal meal) throws SQLException {
            throw new SQLException("errore SQL simulato a meta transazione");
        }

        @Override
        public void update(Meal meal) {
            throw new UnsupportedOperationException();
        }
    }
}

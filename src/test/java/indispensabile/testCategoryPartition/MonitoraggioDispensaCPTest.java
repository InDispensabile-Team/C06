package indispensabile.testCategoryPartition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import indispensabile.logic.PantryControl;
import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.Food;
import indispensabile.model.PantryItem;
import indispensabile.model.User;
import indispensabile.model.enums.FoodCategory;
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
 * UC_GDP_03 - Monitoraggio Dispensa (TCS 1.3).
 * Metodi target: PantryControl.getAvailableStock, getExpiringItems, addPantryItem.
 *
 * <p>Categorie, Scelte e Vincoli:
 * <ul>
 *   <li>ID Utente [IU]: IU1 userId &lt;= 0 [errore]; IU2 userId &gt; 0 [PROPERTY_IU_OK]</li>
 *   <li>Sincronizzazione DB [DB] [if PROPERTY_IU_OK]: DB1 errore connessione/DB non sincronizzato [errore];
 *       DB2 DB attivo [PROPERTY_DB_OK]</li>
 *   <li>Contenuto Scorte [SD] [if PROPERTY_DB_OK]: SD1 dispensa vuota [PROPERTY_SD_EMPTY];
 *       SD2 almeno 1 alimento in scadenza &lt;= 24h [PROPERTY_SD_EXP]</li>
 *   <li>Valore Quantita [QT] [if PROPERTY_SD_EXP]: QT1 quantity &lt;= 0 [errore];
 *       QT2 quantity &gt; 0 [PROPERTY_QT_OK]</li>
 *   <li>Validita Data [DS] [if PROPERTY_QT_OK]: DS1 null o &lt; oggi [errore];
 *       DS2 &gt;= oggi [PROPERTY_DS_OK]</li>
 * </ul>
 * Boundary extra (parametrizzati): userId 0/-1; quantity 0.0/-10.0; expirationDate null/2026-11-29.
 * Clock fisso: 2026-11-30 (2026-11-29 scaduta, 2026-12-01 in scadenza &lt;= 24h, 2026-12-04 valida).
 * DB: H2 in-memory reale (solo PreparedStatement, ODG_02); DB1 simulato con Mockito sul DAO.
 */
@ExtendWith(CategoryPartitionReportExtension.class)
class MonitoraggioDispensaCPTest {

    private static final String UC = "UC_GDP_03 - Monitoraggio Dispensa";
    private static final String INVALID = "Dati inseriti invalidi, riprovare";
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-30T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate EXPIRING = LocalDate.of(2026, 12, 1);
    private static final LocalDate VALID_EXP = LocalDate.of(2026, 12, 4);

    private DBConnection db;
    private InDispensabileDAO dao;
    private PantryControl control;
    private User user;

    @BeforeEach
    void setUp() {
        String url = "jdbc:h2:mem:t" + UUID.randomUUID().toString().replace("-", "")
                + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1";
        db = new DBConnection(url, "sa", "");
        dao = new InDispensabileDAO(db);
        control = new PantryControl(dao, CLOCK);
        user = new User("marco", "marco" + UUID.randomUUID() + "@test.it", "P4ssw0rd45!");
        dao.saveUser(user);
    }

    private PantryItem seedChickenExpiring() {
        Food chicken = new Food("Petto di pollo " + UUID.randomUUID(), FoodCategory.MEAT, UnitType.GRAMS, 1.0);
        dao.saveFood(chicken);
        PantryItem item = new PantryItem(200.0, EXPIRING, user.getId(), chicken.getId());
        dao.savePantryItem(item);
        return item;
    }

    private long count(String sql, Object... params) {
        try (Connection c = db.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }

    private long pantryRows() {
        return count("SELECT COUNT(*) FROM pantry_item WHERE user_id = ?", user.getId());
    }

    private long zuccaFoods() {
        return count("SELECT COUNT(*) FROM food WHERE name = ?", "Zucca");
    }

    @Test
    @DisplayName("TC_GDP_MD_01 [IU1] - userId 0: ValidationException, nessuna query sul DAO")
    @CategoryPartitionCase(id = "TC_GDP_MD_01", useCase = UC, frame = "IU1",
            oracle = "ValidationException per userId <= 0; nessuna query eseguita sul DAO")
    void tcGdpMd01_userIdNonValido() {
        InDispensabileDAO mockDao = mock(InDispensabileDAO.class);
        PantryControl c = new PantryControl(mockDao, CLOCK);
        assertThrows(ValidationException.class, () -> c.getAvailableStock(0));
        verifyNoInteractions(mockDao);
    }

    @ParameterizedTest(name = "userId={0}")
    @ValueSource(ints = {0, -1})
    @DisplayName("TC_GDP_MD_01 [IU1] boundary - userId <= 0 su getAvailableStock/getExpiringItems/addPantryItem")
    @CategoryPartitionCase(id = "TC_GDP_MD_01", useCase = UC, frame = "IU1",
            oracle = "ValidationException per userId 0 e -1 su tutti i metodi target; DAO mai invocato")
    void tcGdpMd01_boundaryUserId(int userId) {
        InDispensabileDAO mockDao = mock(InDispensabileDAO.class);
        PantryControl c = new PantryControl(mockDao, CLOCK);
        assertThrows(ValidationException.class, () -> c.getAvailableStock(userId));
        assertThrows(ValidationException.class, () -> c.getExpiringItems(userId));
        ValidationException ex = assertThrows(ValidationException.class,
                () -> c.addPantryItem(userId, "Zucca", 500.0, VALID_EXP));
        assertEquals(INVALID, ex.getMessage());
        verifyNoInteractions(mockDao);
    }

    @Test
    @DisplayName("TC_GDP_MD_02 [IU2, DB1] - DataAccessException propagata (Dispensa offline)")
    @CategoryPartitionCase(id = "TC_GDP_MD_02", useCase = UC, frame = "IU2, DB1",
            oracle = "DataAccessException propagata: stato offline/non sincronizzato della Dispensa")
    void tcGdpMd02_dbOffline() {
        InDispensabileDAO mockDao = mock(InDispensabileDAO.class);
        when(mockDao.findPantryByUser(1)).thenThrow(new DataAccessException("DB non sincronizzato"));
        PantryControl c = new PantryControl(mockDao, CLOCK);
        assertThrows(DataAccessException.class, () -> c.getAvailableStock(1));
    }

    @Test
    @DisplayName("TC_GDP_MD_03 [IU2, DB2, SD1] - Dispensa vuota: lista vuota senza errori")
    @CategoryPartitionCase(id = "TC_GDP_MD_03", useCase = UC, frame = "IU2, DB2, SD1",
            oracle = "getAvailableStock restituisce [] senza eccezioni")
    void tcGdpMd03_dispensaVuota() {
        List<PantryItem> stock = control.getAvailableStock(user.getId());
        assertNotNull(stock);
        assertTrue(stock.isEmpty());
        assertTrue(control.getExpiringItems(user.getId()).isEmpty());
    }

    @Test
    @DisplayName("TC_GDP_MD_04 [IU2, DB2, SD2, QT1] - quantity 0.0: 'Dati inseriti invalidi, riprovare'")
    @CategoryPartitionCase(id = "TC_GDP_MD_04", useCase = UC, frame = "IU2, DB2, SD2, QT1",
            oracle = "ValidationException 'Dati inseriti invalidi, riprovare'; nessun record inserito")
    void tcGdpMd04_quantitaZero() {
        seedChickenExpiring();
        long before = pantryRows();
        long foodsBefore = zuccaFoods();
        ValidationException ex = assertThrows(ValidationException.class,
                () -> control.addPantryItem(user.getId(), "Zucca", 0.0, VALID_EXP));
        assertEquals(INVALID, ex.getMessage());
        assertEquals(before, pantryRows());
        assertEquals(foodsBefore, zuccaFoods());
    }

    @ParameterizedTest(name = "quantity={0}")
    @ValueSource(doubles = {0.0, -10.0})
    @DisplayName("TC_GDP_MD_04 [IU2, DB2, SD2, QT1] boundary - quantity <= 0 (add e update)")
    @CategoryPartitionCase(id = "TC_GDP_MD_04", useCase = UC, frame = "IU2, DB2, SD2, QT1",
            oracle = "ValidationException 'Dati inseriti invalidi, riprovare' per quantity 0.0 e -10.0; DB invariato")
    void tcGdpMd04_boundaryQuantita(double quantity) {
        PantryItem seeded = seedChickenExpiring();
        long before = pantryRows();
        long foodsBefore = zuccaFoods();
        ValidationException add = assertThrows(ValidationException.class,
                () -> control.addPantryItem(user.getId(), "Zucca", quantity, VALID_EXP));
        assertEquals(INVALID, add.getMessage());

        if (quantity < 0) {
            // l'Entity rifiuta quantity negative: la rettifica negativa passa da updateItemQuantity
            ValidationException upd = assertThrows(ValidationException.class,
                    () -> control.updateItemQuantity(user.getId(), seeded.getId(), quantity));
            assertEquals(INVALID, upd.getMessage());
        }

        assertEquals(before, pantryRows());
        assertEquals(foodsBefore, zuccaFoods());
        assertEquals(200.0, dao.findPantryByUser(user.getId()).get(0).getQuantity(), 0.0001);
    }

    @Test
    @DisplayName("TC_GDP_MD_05 [IU2, DB2, SD2, QT2, DS1] - scadenza 2026-11-29: 'Dati inseriti invalidi, riprovare'")
    @CategoryPartitionCase(id = "TC_GDP_MD_05", useCase = UC, frame = "IU2, DB2, SD2, QT2, DS1",
            oracle = "ValidationException 'Dati inseriti invalidi, riprovare'; nessun record salvato")
    void tcGdpMd05_scadenzaPassata() {
        seedChickenExpiring();
        long before = pantryRows();
        long foodsBefore = zuccaFoods();
        ValidationException ex = assertThrows(ValidationException.class,
                () -> control.addPantryItem(user.getId(), "Zucca", 500.0, LocalDate.of(2026, 11, 29)));
        assertEquals(INVALID, ex.getMessage());
        assertEquals(before, pantryRows());
        assertEquals(foodsBefore, zuccaFoods());
    }

    @ParameterizedTest(name = "expirationDate={0}")
    @NullSource
    @ValueSource(strings = {"2026-11-29"})
    @DisplayName("TC_GDP_MD_05 [DS1] boundary - expirationDate null o < oggi")
    @CategoryPartitionCase(id = "TC_GDP_MD_05", useCase = UC, frame = "IU2, DB2, SD2, QT2, DS1",
            oracle = "ValidationException 'Dati inseriti invalidi, riprovare' per data null e 2026-11-29; DB invariato")
    void tcGdpMd05_boundaryScadenza(String date) {
        seedChickenExpiring();
        long before = pantryRows();
        long foodsBefore = zuccaFoods();
        LocalDate exp = date == null ? null : LocalDate.parse(date);
        ValidationException ex = assertThrows(ValidationException.class,
                () -> control.addPantryItem(user.getId(), "Zucca", 500.0, exp));
        assertEquals(INVALID, ex.getMessage());
        assertEquals(before, pantryRows());
        assertEquals(foodsBefore, zuccaFoods());
    }

    @Test
    @DisplayName("TC_GDP_MD_06 [IU2, DB2, SD2, QT2, DS2] - alert <= 24h e Zucca salvata su DB")
    @CategoryPartitionCase(id = "TC_GDP_MD_06", useCase = UC, frame = "IU2, DB2, SD2, QT2, DS2",
            oracle = "getExpiringItems individua Petto di pollo; Zucca 500g 2026-12-04 persistita su DB")
    void tcGdpMd06_alertEAggiuntaValida() {
        PantryItem chicken = seedChickenExpiring();
        long foodsBefore = zuccaFoods();
        List<PantryItem> expiring = control.getExpiringItems(user.getId());
        assertEquals(1, expiring.size());
        assertEquals(chicken.getId(), expiring.get(0).getId());

        PantryItem zucca = control.addPantryItem(user.getId(), "Zucca", 500.0, VALID_EXP);
        assertTrue(zucca.getId() > 0);
        assertEquals(2, pantryRows());
        assertEquals(foodsBefore + (foodsBefore == 0 ? 1 : 0), zuccaFoods());

        PantryItem stored = dao.findPantryByUser(user.getId()).stream()
                .filter(p -> p.getId() == zucca.getId()).findFirst().orElseThrow();
        assertEquals(500.0, stored.getQuantity(), 0.0001);
        assertEquals(VALID_EXP, stored.getExpirationDate());
        // la Zucca (scadenza 2026-12-04) non e' in alert <= 24h
        assertFalse(control.getExpiringItems(user.getId()).stream().anyMatch(p -> p.getId() == zucca.getId()));
        assertEquals(2, control.getAvailableStock(user.getId()).size());
    }
}

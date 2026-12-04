package indispensabile.testCategoryPartition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import indispensabile.logic.ShoppingListControl;
import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.Food;
import indispensabile.model.ShoppingList;
import indispensabile.model.ShoppingListItem;
import indispensabile.model.User;
import indispensabile.model.enums.FoodCategory;
import indispensabile.model.enums.UnitType;
import indispensabile.persistence.DBConnection;
import indispensabile.persistence.InDispensabileDAO;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * UC_GLS_04 - Consultazione Lista Spesa (TCS 1.4). Metodi target: ShoppingListControl.getActiveShoppingList /
 * getActiveShoppingListItems / getListMessage e ShoppingListControl.removeItem.
 *
 * <p>Categorie, Scelte e Vincoli:
 * <ul>
 *   <li>Validita ID [IU]: IU1 userId &lt;= 0 [errore]; IU2 userId &gt; 0 [PROPERTY_IU_OK]</li>
 *   <li>Accesso DB [DB] [if PROPERTY_IU_OK]: DB1 DataAccessException in lettura [errore];
 *       DB2 lettura OK [PROPERTY_DB_OK]</li>
 *   <li>Stato Lista [CL] [if PROPERTY_DB_OK]: CL1 lista vuota (0 prodotti) [errore];
 *       CL2 &gt;= 1 prodotti [PROPERTY_CL_OK]</li>
 *   <li>Presenza Voce [PR] [if PROPERTY_CL_OK]: PR1 itemId &lt;= 0 o assente [errore];
 *       PR2 itemId &gt; 0 presente [PROPERTY_PR_OK]</li>
 * </ul>
 * Boundary: userId 0 / -1, itemId 0 / -1 / 999. DB: Mockito (DB1) e H2 in-memory reale (DB2).
 * Clock fisso 2026-10-15.
 */
@ExtendWith(CategoryPartitionReportExtension.class)
@ExtendWith(MockitoExtension.class)
class ConsultazioneListaSpesaCPTest {

    private static final String UC = "UC_GLS_04 - Consultazione Lista Spesa";
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-10-15T10:00:00Z"), ZoneOffset.UTC);
    private static final List<String> NAMES =
            List.of("Latte", "Uova", "Riso", "Yogurt Greco alla Vaniglia", "Tonno in scatola");

    @Mock
    private InDispensabileDAO mockDao;

    private InDispensabileDAO dao;
    private ShoppingListControl control;
    private User user;

    @BeforeEach
    void setUp() {
        String url = "jdbc:h2:mem:t" + UUID.randomUUID().toString().replace("-", "")
                + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1";
        dao = new InDispensabileDAO(new DBConnection(url, "sa", ""));
        control = new ShoppingListControl(dao, CLOCK);
        user = new User("luca", "luca" + UUID.randomUUID() + "@test.it", "P4ssw0rd45!");
        dao.saveUser(user);
    }

    private Food food(String name) {
        return dao.findFoodByName(name).orElseGet(() -> {
            Food f = new Food(name, FoodCategory.OTHER, UnitType.PIECES, 1.0);
            dao.saveFood(f);
            return f;
        });
    }

    private ShoppingList fillFiveProducts() {
        ShoppingList list = control.getActiveShoppingList(user.getId());
        for (String n : NAMES) {
            dao.addShoppingListItem(user.getId(), list.getId(),
                    new ShoppingListItem(1.0, list.getId(), food(n).getId()));
        }
        return list;
    }

    private List<String> namesOnDb(int listId) {
        return dao.findShoppingListItems(user.getId(), listId).stream()
                .map(i -> dao.findFoodById(i.getFoodId()).orElseThrow().getName())
                .sorted()
                .collect(Collectors.toList());
    }

    @Test
    @DisplayName("TC_GLS_CLS_01 [IU1] - userId <= 0: operazione rifiutata")
    @CategoryPartitionCase(id = "TC_GLS_CLS_01", useCase = UC, frame = "IU1",
            oracle = "Operazione rifiutata per ID utente non valido (ValidationException)")
    void tcGlsCls01_userIdNonValido() {
        assertThrows(ValidationException.class, () -> control.getActiveShoppingListItems(0));
        assertThrows(ValidationException.class, () -> control.getActiveShoppingListItems(-1));
        assertThrows(ValidationException.class, () -> control.getActiveShoppingList(0));
        assertThrows(ValidationException.class, () -> control.getListMessage(0));
    }

    @Test
    @DisplayName("TC_GLS_CLS_02 [IU2, DB1] - Errore lettura DB: DataAccessException")
    @CategoryPartitionCase(id = "TC_GLS_CLS_02", useCase = UC, frame = "IU2, DB1",
            oracle = "Viene sollevata DataAccessException per errore di lettura DB")
    void tcGlsCls02_erroreLetturaDb() {
        when(mockDao.findActiveShoppingListByUser(2))
                .thenThrow(new DataAccessException("Errore di lettura dal database"));
        ShoppingListControl failing = new ShoppingListControl(mockDao, CLOCK);

        assertThrows(DataAccessException.class, () -> failing.getActiveShoppingListItems(2));
    }

    @Test
    @DisplayName("TC_GLS_CLS_03 [IU2, DB2, CL1] - Lista vuota: 'La tua lista è vuota.'")
    @CategoryPartitionCase(id = "TC_GLS_CLS_03", useCase = UC, frame = "IU2, DB2, CL1",
            oracle = "Rilevati 0 prodotti e messaggio esatto 'La tua lista è vuota.'")
    void tcGlsCls03_listaVuota() {
        assertTrue(control.getActiveShoppingListItems(user.getId()).isEmpty());
        assertEquals("La tua lista è vuota.", control.getListMessage(user.getId()));
        assertEquals("La tua lista è vuota.", ShoppingListControl.EMPTY_LIST_MESSAGE);
    }

    @Test
    @DisplayName("TC_GLS_CLS_04 [IU2, DB2, CL2, PR1] - itemId non valido o assente: nessuna rimozione")
    @CategoryPartitionCase(id = "TC_GLS_CLS_04", useCase = UC, frame = "IU2, DB2, CL2, PR1",
            oracle = "Rimozione bloccata (ValidationException); tutti e 5 i prodotti restano intatti su DB")
    void tcGlsCls04_itemIdNonValido() {
        ShoppingList list = fillFiveProducts();
        assertNull(control.getListMessage(user.getId()));

        assertThrows(ValidationException.class, () -> control.removeItem(user.getId(), 999));
        assertThrows(ValidationException.class, () -> control.removeItem(user.getId(), 0));
        assertThrows(ValidationException.class, () -> control.removeItem(user.getId(), -1));

        assertEquals(5, dao.findShoppingListItems(user.getId(), list.getId()).size());
        assertEquals(NAMES.stream().sorted().collect(Collectors.toList()), namesOnDb(list.getId()));
    }

    @Test
    @DisplayName("TC_GLS_CLS_05 [IU2, DB2, CL2, PR2] - Voce rimossa persistentemente da DB")
    @CategoryPartitionCase(id = "TC_GLS_CLS_05", useCase = UC, frame = "IU2, DB2, CL2, PR2",
            oracle = "'Yogurt Greco alla Vaniglia' eliminato da DB; lista con esattamente 4 elementi (Latte, Uova, Riso, Tonno in scatola)")
    void tcGlsCls05_rimozioneVoce() {
        ShoppingList list = fillFiveProducts();
        List<ShoppingListItem> before = control.getActiveShoppingListItems(user.getId());
        assertEquals(5, before.size());
        int yogurtItemId = before.stream()
                .filter(i -> i.getFoodId() == food("Yogurt Greco alla Vaniglia").getId())
                .findFirst().orElseThrow().getId();

        control.removeItem(user.getId(), yogurtItemId);

        assertEquals(List.of("Latte", "Uova", "Riso", "Tonno in scatola").stream().sorted().collect(Collectors.toList()), namesOnDb(list.getId()));
        assertEquals(4, new ShoppingListControl(dao, CLOCK).getActiveShoppingListItems(user.getId()).size());
    }
}

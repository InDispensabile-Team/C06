package indispensabile.testCategoryPartition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import indispensabile.logic.ShoppingListControl;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.Food;
import indispensabile.model.ShoppingList;
import indispensabile.model.ShoppingListItem;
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
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * UC_GLS_05 - Aggiunta Prodotto alla Lista Spesa (TCS 1.5). Metodi target: ShoppingListControl.addItem(userId,
 * productName, quantity) e addItem(userId, listId, ShoppingListItem) (la firma TCS con UnitType non esiste).
 *
 * <p>Categorie, Scelte e Vincoli:
 * <ul>
 *   <li>Nome Prodotto [NP]: NP1 null, vuoto, soli spazi o lunghezza &gt; 100 [errore];
 *       NP2 lunghezza 1..100 [PROPERTY_NP_OK]</li>
 *   <li>Quantita [QT] [if PROPERTY_NP_OK]: QT1 quantity &lt;= 0 [errore]; QT2 quantity &gt; 0 [PROPERTY_QT_OK]</li>
 *   <li>Stato Lista [SL] [if PROPERTY_QT_OK]: SL1 listId &lt;= 0 o lista assente/non ACTIVE [errore];
 *       SL2 lista attiva presente [PROPERTY_SL_OK]</li>
 *   <li>Sicurezza Input RNF_C_02 [SI] [if PROPERTY_SL_OK]: SI1 payload "'; DROP TABLE shopping_list_item; --"
 *       [PROPERTY_SI_SQLI]; SI2 nome standard "Pistacchi sgusciati" [PROPERTY_SI_STD]</li>
 * </ul>
 * Boundary: nome di 100 e 101 caratteri, quantity 0 e -10. DB: H2 in-memory reale (SQL Injection reale,
 * verifica con PreparedStatement). Clock fisso 2026-10-15.
 */
@ExtendWith(CategoryPartitionReportExtension.class)
class AggiuntaProdottoListaSpesaCPTest {

    private static final String UC = "UC_GLS_05 - Aggiunta Prodotto alla Lista Spesa";
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-10-15T10:00:00Z"), ZoneOffset.UTC);
    private static final String SQLI_PAYLOAD = "'; DROP TABLE shopping_list_item; --";
    private static final String STANDARD_NAME = "Pistacchi sgusciati";
    private static final List<String> FIVE_NAMES =
            List.of("Latte", "Pane Integrale", "Pasta", "Petto di Pollo", "Pomodori");

    private DBConnection db;
    private InDispensabileDAO dao;
    private ShoppingListControl control;
    private User user;
    private ShoppingList list;

    @BeforeEach
    void setUp() {
        String url = "jdbc:h2:mem:t" + UUID.randomUUID().toString().replace("-", "")
                + ";MODE=MySQL;DATABASE_TO_LOWER=TRUE;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1";
        db = new DBConnection(url, "sa", "");
        dao = new InDispensabileDAO(db);
        control = new ShoppingListControl(dao, CLOCK);
        user = new User("claudio", "claudio" + UUID.randomUUID() + "@test.it", "P4ssw0rd45!");
        dao.saveUser(user);
        list = control.getActiveShoppingList(user.getId());
        for (String n : FIVE_NAMES) {
            Food f = dao.findFoodByName(n).orElseGet(() -> {
                Food created = new Food(n, FoodCategory.OTHER, UnitType.PIECES, 1.0);
                dao.saveFood(created);
                return created;
            });
            dao.addShoppingListItem(user.getId(), list.getId(), new ShoppingListItem(1.0, list.getId(), f.getId()));
        }
    }

    private long rows(String sql, Object... params) {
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

    private long itemsInList() {
        return rows("SELECT COUNT(*) FROM shopping_list_item WHERE shopping_list_id = ?", list.getId());
    }

    private boolean tableExists() {
        return rows("SELECT COUNT(*) FROM information_schema.tables WHERE LOWER(table_name) = ?",
                "shopping_list_item") == 1;
    }

    @Test
    @DisplayName("TC_GLS_APLS_01 [NP1] - Nome nullo, vuoto, spazi o > 100 caratteri: salvataggio bloccato")
    @CategoryPartitionCase(id = "TC_GLS_APLS_01", useCase = UC, frame = "NP1",
            oracle = "Salvataggio bloccato (ValidationException) per nome non valido; lista su DB invariata (5 prodotti)")
    void tcGlsApls01_nomeNonValido() {
        int uid = user.getId();
        assertThrows(ValidationException.class, () -> control.addItem(uid, "", 250.0));
        assertThrows(ValidationException.class, () -> control.addItem(uid, null, 250.0));
        assertThrows(ValidationException.class, () -> control.addItem(uid, "   ", 250.0));
        assertThrows(ValidationException.class, () -> control.addItem(uid, "x".repeat(101), 250.0));

        assertEquals(5, itemsInList());
    }

    @Test
    @DisplayName("TC_GLS_APLS_01 [NP2] boundary - Nome di 100 caratteri accettato")
    @CategoryPartitionCase(id = "TC_GLS_APLS_01_BVA", useCase = UC, frame = "NP2",
            oracle = "Boundary nome di esattamente 100 caratteri: prodotto aggiunto (6 prodotti)")
    void tcGlsApls01_boundaryNome100() {
        control.addItem(user.getId(), "y".repeat(100), 1.0);

        assertEquals(6, itemsInList());
    }

    @Test
    @DisplayName("TC_GLS_APLS_02 [NP2, QT1] - Quantita <= 0: salvataggio bloccato")
    @CategoryPartitionCase(id = "TC_GLS_APLS_02", useCase = UC, frame = "NP2, QT1",
            oracle = "Salvataggio bloccato (ValidationException) per quantita <= 0; nessun inserimento su DB")
    void tcGlsApls02_quantitaNonPositiva() {
        int uid = user.getId();
        assertThrows(ValidationException.class, () -> control.addItem(uid, STANDARD_NAME, -10.0));
        assertThrows(ValidationException.class, () -> control.addItem(uid, STANDARD_NAME, 0.0));

        assertEquals(5, itemsInList());
        // Il prodotto esiste gia' in anagrafica (seed): nessuna voce deve essere stata inserita in lista
        Food seeded = dao.findFoodByName(STANDARD_NAME).orElseThrow();
        assertEquals(0, rows("SELECT COUNT(*) FROM shopping_list_item WHERE food_id = ?", seeded.getId()));
    }

    @Test
    @DisplayName("TC_GLS_APLS_03 [NP2, QT2, SL1] - Lista non trovata o non attiva: nessun salvataggio")
    @CategoryPartitionCase(id = "TC_GLS_APLS_03", useCase = UC, frame = "NP2, QT2, SL1",
            oracle = "Lista della spesa non trovata (ValidationException); nessun salvataggio effettuato")
    void tcGlsApls03_listaNonTrovata() {
        Food food = dao.findFoodByName("Latte").orElseThrow();
        int uid = user.getId();
        // listId inesistente (999) e listId <= 0 con la firma che riceve listId
        assertThrows(ValidationException.class,
                () -> control.addItem(uid, 999, new ShoppingListItem(1.0, 999, food.getId())));
        assertThrows(ValidationException.class,
                () -> control.addItem(uid, 0, new ShoppingListItem(1.0, 0, food.getId())));
        // utente senza lista attiva: la firma per nome non trova la lista
        User other = new User("altro", "altro" + UUID.randomUUID() + "@test.it", "P4ssw0rd45!");
        dao.saveUser(other);
        assertThrows(ValidationException.class, () -> control.addItem(other.getId(), STANDARD_NAME, 1.0));

        assertEquals(5, itemsInList());
        assertEquals(5, rows("SELECT COUNT(*) FROM shopping_list_item"));
    }

    @Test
    @DisplayName("TC_GLS_APLS_04 [NP2, QT2, SL2, SI1] - SQL Injection (RNF_C_02): tabella intatta")
    @CategoryPartitionCase(id = "TC_GLS_APLS_04", useCase = UC, frame = "NP2, QT2, SL2, SI1",
            oracle = "Nessuna SQL Injection eseguita (PreparedStatement): payload trattato come stringa, shopping_list_item integra con record precedenti")
    void tcGlsApls04_sqlInjection() {
        long before = rows("SELECT COUNT(*) FROM shopping_list_item");

        ShoppingListItem added = control.addItem(user.getId(), SQLI_PAYLOAD, 1.0);

        assertTrue(tableExists(), "la tabella shopping_list_item deve esistere ancora");
        assertEquals(before + 1, rows("SELECT COUNT(*) FROM shopping_list_item"));
        assertEquals(6, itemsInList());
        // i record precedenti sono intatti
        for (String n : FIVE_NAMES) {
            int foodId = dao.findFoodByName(n).orElseThrow().getId();
            assertEquals(1, rows("SELECT COUNT(*) FROM shopping_list_item WHERE shopping_list_id = ? AND food_id = ?",
                    list.getId(), foodId));
        }
        // il payload e' salvato come semplice testo letterale
        assertEquals(SQLI_PAYLOAD, dao.findFoodById(added.getFoodId()).orElseThrow().getName());
        assertEquals(1, rows("SELECT COUNT(*) FROM food WHERE name = ?", SQLI_PAYLOAD));
    }

    @Test
    @DisplayName("TC_GLS_APLS_05 [NP2, QT2, SL2, SI2] - Prodotto standard aggiunto e persistito")
    @CategoryPartitionCase(id = "TC_GLS_APLS_05", useCase = UC, frame = "NP2, QT2, SL2, SI2",
            oracle = "'Pistacchi sgusciati' aggiunto alla lista e salvato su DB; la lista contiene 6 prodotti")
    void tcGlsApls05_prodottoStandard() {
        ShoppingListItem added = control.addItem(user.getId(), STANDARD_NAME, 1.0);

        assertEquals(6, itemsInList());
        assertEquals(6, new ShoppingListControl(dao, CLOCK).getActiveShoppingListItems(user.getId()).size());
        assertEquals(list.getId(), added.getShoppingListId());
        assertEquals(STANDARD_NAME, dao.findFoodById(added.getFoodId()).orElseThrow().getName());
        assertEquals(1.0, added.getQuantityToBuy(), 0.0001);
    }
}

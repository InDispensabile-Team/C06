package indispensabile.testCategoryPartition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import indispensabile.logic.AIEngine;
import indispensabile.logic.AIPlanningFacade;
import indispensabile.logic.AuthProfileControl;
import indispensabile.logic.MealPlanControl;
import indispensabile.logic.PantryControl;
import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.Allergen;
import indispensabile.model.Food;
import indispensabile.model.Meal;
import indispensabile.model.PantryItem;
import indispensabile.model.RecipeIngredient;
import indispensabile.model.WeeklyMenu;
import indispensabile.model.enums.DayOfWeek;
import indispensabile.model.enums.FoodCategory;
import indispensabile.model.enums.MealType;
import indispensabile.model.enums.UnitType;
import indispensabile.persistence.InDispensabileDAO;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * UC_GIA_01 - Generazione Piano Alimentare (TCS 1.1).
 * Metodo target: MealPlanControl.generateWeeklyPlan -> AIPlanningFacade.generateWeeklyPlan.
 *
 * <p>Categorie, Scelte e Vincoli:
 * <ul>
 *   <li>ID Utente [IU]: IU1 userId &lt;= 0 [errore]; IU2 userId &gt; 0 [PROPERTY_IU_OK]</li>
 *   <li>Stile Alimentare [SA] [if PROPERTY_IU_OK]: SA1 null/vuoto/non in diets.json [errore];
 *       SA2 valido [PROPERTY_SA_OK]</li>
 *   <li>Accesso DB [DB] [if PROPERTY_SA_OK]: DB1 DataAccessException in lettura [errore];
 *       DB2 dati recuperati [PROPERTY_DB_OK]</li>
 *   <li>Motore AI [AI] [if PROPERTY_DB_OK]: AI1 non disponibile o risposta &gt;= 30s [errore];
 *       AI2 disponibile e &lt; 30s [PROPERTY_AI_OK]</li>
 *   <li>Allergeni [AL] [if PROPERTY_AI_OK]: AL1 allergene presente dopo 3 retry (MAX_RETRIES) [errore];
 *       AL2 nessun allergene al 1o tentativo [PROPERTY_AL_OK];
 *       AL3 allergene al 1o tentativo, sostituito entro 3 retry [PROPERTY_AL_RETRY_OK]</li>
 * </ul>
 * Isolamento: Mockito su InDispensabileDAO, AIEngine, AuthProfileControl, PantryControl. Clock fisso.
 * Nota AI1: il timeout reale (TIMEOUT_SECONDS = 29 &lt; 30s) richiede ~29s di attesa; il costruttore con
 * executor/timeout espliciti e' package-private, quindi il test usa il costruttore pubblico.
 */
@ExtendWith(CategoryPartitionReportExtension.class)
class GenerazionePianoAlimentareCPTest {

    private static final String UC = "UC_GIA_01 - Generazione Piano Alimentare";
    private static final String DIET = "MEDITERRANEAN";
    private static final int USER = 1;
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 1);

    private InDispensabileDAO dao;
    private AuthProfileControl auth;
    private PantryControl pantryControl;
    private AIEngine engine;
    private MealPlanControl control;
    private List<PantryItem> pantry;

    private static Food food(int id, String name) {
        Food f = new Food(name, FoodCategory.OTHER, UnitType.GRAMS, 1.0);
        f.setId(id);
        return f;
    }

    private static Meal meal(int idx, Food f) {
        Meal m = new Meal("Piatto " + idx, "procedimento", 100, DayOfWeek.values()[idx / 2],
                idx % 2 == 0 ? MealType.LUNCH : MealType.DINNER);
        RecipeIngredient ing = new RecipeIngredient(1.0, 0, f.getId());
        ing.setFood(f);
        m.addIngredient(ing);
        return m;
    }

    private static List<Meal> safePlan() {
        Food rice = food(1, "Riso basmati");
        List<Meal> l = new ArrayList<>();
        for (int i = 0; i < 14; i++) {
            l.add(meal(i, rice));
        }
        return l;
    }

    private static Meal lactoseMeal(int idx) {
        return meal(idx, food(2, "Formaggio Lattosio"));
    }

    private static Throwable failure(CompletableFuture<?> f, long seconds) {
        ExecutionException e = assertThrows(ExecutionException.class, () -> f.get(seconds, TimeUnit.SECONDS));
        return e.getCause();
    }

    @BeforeEach
    void setUp() {
        dao = mock(InDispensabileDAO.class);
        auth = mock(AuthProfileControl.class);
        pantryControl = mock(PantryControl.class);
        engine = mock(AIEngine.class);
        AIPlanningFacade facade = new AIPlanningFacade(auth, pantryControl, engine, dao, CLOCK);
        control = new MealPlanControl(dao, facade, CLOCK);

        PantryItem chicken = new PantryItem(400.0, TODAY.plusDays(1), USER, 1);
        chicken.setId(100);
        chicken.setFood(food(1, "Riso basmati"));
        PantryItem second = new PantryItem(200.0, TODAY.plusDays(20), USER, 3);
        second.setId(101);
        second.setFood(food(3, "Passata di pomodoro"));
        pantry = List.of(chicken, second);
        when(auth.isValidDietStyle(DIET)).thenReturn(true);
        when(auth.isValidDietStyle("")).thenReturn(false);
        when(pantryControl.getAvailableStock(USER)).thenReturn(pantry);
        when(auth.getUserAllergens(USER)).thenReturn(List.of(new Allergen("Lattosio", USER)));
    }

    @Test
    @DisplayName("TC_GIA_GPA_01 [IU1] - userId <= 0 rifiutato, nessun salvataggio")
    @CategoryPartitionCase(id = "TC_GIA_GPA_01", useCase = UC, frame = "IU1",
            oracle = "Generazione bloccata per ID utente non valido (ValidationException); nessun dato salvato")
    void tcGiaGpa01_invalidUserId() {
        Throwable t = failure(control.generateWeeklyPlan(0, DIET, null), 5);
        assertInstanceOf(ValidationException.class, t);
        verifyNoInteractions(engine);
        verify(dao, never()).saveWeeklyMenu(any(), anyList());
    }

    @Test
    @DisplayName("TC_GIA_GPA_02 [IU2, SA1] - stile vuoto rifiutato, nessun salvataggio")
    @CategoryPartitionCase(id = "TC_GIA_GPA_02", useCase = UC, frame = "IU2, SA1",
            oracle = "Generazione non avviata per stile alimentare invalido (ValidationException); nessun salvataggio")
    void tcGiaGpa02_invalidDiet() {
        Throwable t = failure(control.generateWeeklyPlan(USER, "", null), 5);
        assertInstanceOf(ValidationException.class, t);
        assertInstanceOf(ValidationException.class, failure(control.generateWeeklyPlan(USER, null, null), 5));
        verifyNoInteractions(engine);
        verify(dao, never()).saveWeeklyMenu(any(), anyList());
    }

    @Test
    @DisplayName("TC_GIA_GPA_03 [IU2, SA2, DB1] - errore lettura DB propagato come DataAccessException")
    @CategoryPartitionCase(id = "TC_GIA_GPA_03", useCase = UC, frame = "IU2, SA2, DB1",
            oracle = "DataAccessException propagata, utente invitato a riprovare; nessun salvataggio")
    void tcGiaGpa03_dbReadError() {
        when(pantryControl.getAvailableStock(USER)).thenThrow(new DataAccessException("DB irraggiungibile"));
        Throwable t = failure(control.generateWeeklyPlan(USER, DIET, null), 5);
        assertInstanceOf(DataAccessException.class, t);
        verify(dao, never()).saveWeeklyMenu(any(), anyList());
    }

    @Test
    @DisplayName("TC_GIA_GPA_04 [IU2, SA2, DB2, AI1] - AI non disponibile o timeout >= 30s, nessun salvataggio")
    @CategoryPartitionCase(id = "TC_GIA_GPA_04", useCase = UC, frame = "IU2, SA2, DB2, AI1",
            oracle = "Generazione interrotta per indisponibilita/timeout AI; nessun WeeklyMenu salvato")
    void tcGiaGpa04_aiUnavailableOrTimeout() throws Exception {
        // Variante 1: motore non disponibile
        when(engine.generateWeeklyMeals(anyString(), anyList(), anyList(), any()))
                .thenThrow(new IllegalStateException("AI non disponibile"));
        Throwable down = failure(control.generateWeeklyPlan(USER, DIET, null), 5);
        assertInstanceOf(DataAccessException.class, down);

        // Variante 2: risposta oltre il limite (sleep > 30s) -> timeout della facade (29s)
        org.mockito.Mockito.doAnswer(inv -> {
            Thread.sleep(31_000);
            return safePlan();
        }).when(engine).generateWeeklyMeals(anyString(), anyList(), anyList(), any());
        Throwable slow = failure(control.generateWeeklyPlan(USER, DIET, null), 40);
        assertInstanceOf(DataAccessException.class, slow);
        assertEquals(AIPlanningFacade.TIMEOUT_MESSAGE, slow.getMessage());
        assertTrue(AIPlanningFacade.TIMEOUT_SECONDS < 30);
        verify(dao, never()).saveWeeklyMenu(any(), anyList());
    }

    @Test
    @DisplayName("TC_GIA_GPA_05 [IU2, SA2, DB2, AI2, AL1] - allergene dopo 3 retry, salvataggio bloccato")
    @CategoryPartitionCase(id = "TC_GIA_GPA_05", useCase = UC, frame = "IU2, SA2, DB2, AI2, AL1",
            oracle = "Salvataggio bloccato per allergene residuo (ValidationException); saveWeeklyMenu mai invocato")
    void tcGiaGpa05_allergenAfterMaxRetries() {
        List<Meal> bad = safePlan();
        bad.set(3, lactoseMeal(3));
        when(engine.generateWeeklyMeals(anyString(), anyList(), anyList(), any())).thenReturn(bad);
        when(engine.replaceMeal(any(), anyString(), anyList(), anyList(), any())).thenReturn(lactoseMeal(3));
        Throwable t = failure(control.generateWeeklyPlan(USER, DIET, null), 5);
        assertInstanceOf(ValidationException.class, t);
        verify(engine, times(AIPlanningFacade.MAX_RETRIES)).replaceMeal(any(), anyString(), anyList(), anyList(), any());
        verify(dao, never()).saveWeeklyMenu(any(), anyList());
    }

    @Test
    @DisplayName("TC_GIA_GPA_06 [IU2, SA2, DB2, AI2, AL2] - 14 pasti senza allergeni salvati")
    @CategoryPartitionCase(id = "TC_GIA_GPA_06", useCase = UC, frame = "IU2, SA2, DB2, AI2, AL2",
            oracle = "WeeklyMenu con 14 Meal generato, salvato e privo di allergeni")
    void tcGiaGpa06_safePlanSaved() throws Exception {
        when(engine.generateWeeklyMeals(anyString(), anyList(), anyList(), any())).thenReturn(safePlan());
        WeeklyMenu menu = control.generateWeeklyPlan(USER, DIET, null).get(5, TimeUnit.SECONDS);
        assertNotNull(menu);
        assertEquals(14, menu.getMeals().size());
        assertEquals(USER, menu.getUserId());
        assertEquals(TODAY, menu.getStartDate());
        verify(engine, never()).replaceMeal(any(), anyString(), anyList(), anyList(), any());
        verify(dao, times(1)).saveWeeklyMenu(any(WeeklyMenu.class), anyList());
    }

    @Test
    @DisplayName("TC_GIA_GPA_07 [IU2, SA2, DB2, AI2, AL3] - allergene sostituito al 1o retry, menu sicuro salvato")
    @CategoryPartitionCase(id = "TC_GIA_GPA_07", useCase = UC, frame = "IU2, SA2, DB2, AI2, AL3",
            oracle = "Allergene rilevato, retry su AIEngine, 14 piatti ri-validati e WeeklyMenu sicuro salvato")
    void tcGiaGpa07_retrySucceeds() throws Exception {
        List<Meal> bad = safePlan();
        bad.set(3, lactoseMeal(3));
        when(engine.generateWeeklyMeals(anyString(), anyList(), anyList(), any())).thenReturn(bad);
        when(engine.replaceMeal(any(), anyString(), anyList(), anyList(), any()))
                .thenReturn(meal(3, food(1, "Riso basmati")));
        WeeklyMenu menu = control.generateWeeklyPlan(USER, DIET, null).get(5, TimeUnit.SECONDS);
        assertEquals(14, menu.getMeals().size());
        verify(engine, times(1)).replaceMeal(any(), anyString(), anyList(), anyList(), any());
        for (Meal m : menu.getMeals()) {
            for (RecipeIngredient ing : m.getIngredients()) {
                assertTrue(!ing.getFood().getName().contains("Lattosio"));
            }
        }
        verify(dao, times(1)).saveWeeklyMenu(any(WeeklyMenu.class), anyList());
    }
}

package indispensabile.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import indispensabile.logic.exception.AuthenticationException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.Food;
import indispensabile.model.Meal;
import indispensabile.model.PantryItem;
import indispensabile.model.RecipeIngredient;
import indispensabile.model.User;
import indispensabile.model.enums.DayOfWeek;
import indispensabile.model.enums.FoodCategory;
import indispensabile.model.enums.MealType;
import indispensabile.model.enums.UnitType;
import indispensabile.persistence.InDispensabileDAO;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Category Partition: fallback al profilo utente in AIPlanningFacade.generateWeeklyPlan(userId, diet, exclusions).
 * <ul>
 *   <li>Dieta richiesta: null | blank | valida ("VEGAN") | invalida ("PALEO") [boundary: "" e "   "].</li>
 *   <li>Esclusioni richieste: null | blank ('' e '   ', trattate come null) (-> profilo) | valorizzate (prevalgono sul profilo).</li>
 *   <li>Dieta del profilo: null/blank (-> DEFAULT_DIET "OMNIVORE") | valida "KETO".</li>
 *   <li>Utente: esistente | inesistente (-> ValidationException nel future).</li>
 * </ul>
 * Colonne CSV: dieta richiesta, esclusioni richieste, dieta profilo, esclusioni profilo,
 * dieta attesa, esclusioni attese. Il token NULL e' letto come null (nullValues).
 */
class AIPlanningFacadeProfileFallbackTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-01-01T10:00:00Z"), ZoneOffset.UTC);

    private InDispensabileDAO dao;
    private AuthProfileControl auth;
    private PantryControl pantryControl;
    private AIEngine engine;
    private AIPlanningFacade facade;

    @BeforeEach
    void setUp() {
        dao = mock(InDispensabileDAO.class);
        auth = mock(AuthProfileControl.class);
        pantryControl = mock(PantryControl.class);
        engine = mock(AIEngine.class);
        facade = new AIPlanningFacade(auth, pantryControl, engine, dao, CLOCK, Runnable::run, 5);
        for (String d : List.of("OMNIVORE", "VEGAN", "KETO")) {
            when(auth.isValidDietStyle(d)).thenReturn(true);
        }
        when(pantryControl.getAvailableStock(7)).thenReturn(List.of(
                new PantryItem(10, java.time.LocalDate.of(2026, 1, 10), 7, 1),
                new PantryItem(10, java.time.LocalDate.of(2026, 1, 10), 7, 2)));
        when(auth.getUserAllergens(7)).thenReturn(List.of());
    }

    private static List<Meal> plan() {
        Food f = new Food("Riso", FoodCategory.OTHER, UnitType.GRAMS, 1.0);
        f.setId(1);
        List<Meal> l = new ArrayList<>();
        for (int i = 0; i < 14; i++) {
            Meal m = new Meal("Piatto " + i, "proc", 100, DayOfWeek.values()[i / 2],
                    i % 2 == 0 ? MealType.LUNCH : MealType.DINNER);
            RecipeIngredient ing = new RecipeIngredient(1.0, 0, 1);
            ing.setFood(f);
            m.addIngredient(ing);
            l.add(m);
        }
        return l;
    }

    private static User profile(String diet, String exclusions) {
        // mock: il setter di User rifiuta null/blank, ma il profilo letto dal DB puo' non averli
        User u = mock(User.class);
        when(u.getDietPreference()).thenReturn(diet);
        when(u.getTemporaryExclusions()).thenReturn(exclusions);
        return u;
    }

    @ParameterizedTest
    @CsvSource(value = {
        // dieta req, escl req, dieta profilo, escl profilo, dieta attesa, escl attese
        "NULL,   NULL,  KETO, noci,  KETO,     noci",
        "'',     NULL,  KETO, noci,  KETO,     noci",
        "'   ',  NULL,  KETO, noci,  KETO,     noci",
        "NULL,   NULL,  NULL, NULL,  OMNIVORE, NULL",
        "NULL,   NULL,  '',   noci,  OMNIVORE, noci",
        "VEGAN,  NULL,  KETO, noci,  VEGAN,    noci",
        "VEGAN,  latte, KETO, noci,  VEGAN,    latte",
        "NULL,   latte, KETO, noci,  KETO,     latte",
        "'',     '',    KETO, noci,  KETO,     noci",
        "VEGAN,  '',    KETO, noci,  VEGAN,    noci",
        "VEGAN,  '   ', KETO, noci,  VEGAN,    noci",
        "VEGAN,  '',    KETO, NULL,  VEGAN,    NULL"
    }, nullValues = "NULL")
    void profileFallbackResolvesDietAndExclusions(String reqDiet, String reqExcl, String profDiet,
                                                  String profExcl, String expDiet, String expExcl) throws Exception {
        User profileUser = profile(profDiet, profExcl);
        when(auth.getDietaryProfile(7)).thenReturn(profileUser);
        when(engine.generateWeeklyMeals(any(), anyList(), anyList(), any())).thenReturn(plan());

        facade.generateWeeklyPlan(7, reqDiet, reqExcl).get(5, TimeUnit.SECONDS);

        verify(engine).generateWeeklyMeals(eq(expDiet), anyList(), anyList(), eq(expExcl));
    }

    @Test
    void singleArgumentReadsProfile() throws Exception {
        User profileUser = profile("KETO", "noci");
        when(auth.getDietaryProfile(7)).thenReturn(profileUser);
        when(engine.generateWeeklyMeals(any(), anyList(), anyList(), any())).thenReturn(plan());
        facade.generateWeeklyPlan(7).get(5, TimeUnit.SECONDS);
        verify(engine).generateWeeklyMeals(eq("KETO"), anyList(), anyList(), eq("noci"));
    }

    @Test
    void invalidRequestedDietFailsWithoutFallback() {
        ExecutionException e = assertThrows(ExecutionException.class,
                () -> facade.generateWeeklyPlan(7, "PALEO", null).get(5, TimeUnit.SECONDS));
        assertInstanceOf(ValidationException.class, e.getCause());
        verify(engine, never()).generateWeeklyMeals(any(), anyList(), anyList(), any());
    }

    @Test
    void invalidProfileDietFails() {
        User profileUser = profile("PALEO", null);
        when(auth.getDietaryProfile(7)).thenReturn(profileUser);
        ExecutionException e = assertThrows(ExecutionException.class,
                () -> facade.generateWeeklyPlan(7, " ", null).get(5, TimeUnit.SECONDS));
        assertInstanceOf(ValidationException.class, e.getCause());
    }

    @Test
    void missingUserFailsWithValidationException() {
        when(auth.getDietaryProfile(7)).thenThrow(new AuthenticationException("Utente non trovato"));
        ExecutionException e = assertThrows(ExecutionException.class,
                () -> facade.generateWeeklyPlan(7, null, null).get(5, TimeUnit.SECONDS));
        assertInstanceOf(ValidationException.class, e.getCause());
        assertEquals(AIPlanningFacade.INVALID_USER_MESSAGE, e.getCause().getMessage());
    }

    @Test
    void profileNotReadWhenDietAndExclusionsGiven() throws Exception {
        when(engine.generateWeeklyMeals(any(), anyList(), anyList(), any())).thenReturn(plan());
        facade.generateWeeklyPlan(7, "VEGAN", "latte").get(5, TimeUnit.SECONDS);
        verify(auth, never()).getDietaryProfile(7);
    }
}

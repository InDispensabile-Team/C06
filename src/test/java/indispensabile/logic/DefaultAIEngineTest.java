package indispensabile.logic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import indispensabile.logic.exception.ValidationException;
import indispensabile.model.Allergen;
import indispensabile.model.Food;
import indispensabile.model.Meal;
import indispensabile.model.PantryItem;
import indispensabile.model.RecipeIngredient;
import indispensabile.model.enums.DayOfWeek;
import indispensabile.model.enums.FoodCategory;
import indispensabile.model.enums.MealType;
import indispensabile.model.enums.UnitType;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Test di {@link DefaultAIEngine}.
 *
 * <p>Category Partition:
 * <ul>
 *   <li>dietPreference: codice di diets.json | sconosciuto | null/vuoto.</li>
 *   <li>Dispensa: vuota | con scorte valide | con scorte scadute/quantita' 0 | con categorie escluse dallo stile.</li>
 *   <li>Allergeni/esclusioni: nessuno | allergene nel nome | esclusione temporanea (case/accenti diversi).</li>
 *   <li>Boundary: scadenza == oggi (valida) | scadenza ieri (scartata) | 14 pasti sempre prodotti.</li>
 * </ul>
 */
class DefaultAIEngineTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-01-01T10:00:00Z"), ZoneOffset.UTC);
    private static final LocalDate TODAY = LocalDate.of(2026, 1, 1);

    private final DefaultAIEngine engine = new DefaultAIEngine(CLOCK);

    private static PantryItem item(int id, int foodId, String name, FoodCategory cat, double qty, LocalDate exp) {
        Food f = new Food(name, cat, UnitType.GRAMS, 2.0);
        f.setId(foodId);
        PantryItem p = new PantryItem(qty, exp, 1, foodId);
        p.setId(id);
        p.setFood(f);
        return p;
    }

    private static List<PantryItem> pantry() {
        List<PantryItem> l = new ArrayList<>();
        l.add(item(1, 11, "Pasta", FoodCategory.CEREAL, 500, TODAY.plusDays(30)));
        l.add(item(2, 12, "Latte", FoodCategory.DAIRY, 1000, TODAY.plusDays(1)));
        l.add(item(3, 13, "Pollo", FoodCategory.MEAT, 400, TODAY.plusDays(2)));
        l.add(item(4, 14, "Zucchine", FoodCategory.VEGETABLE, 300, TODAY));
        l.add(item(5, 15, "Mela", FoodCategory.FRUIT, 200, TODAY.minusDays(1)));
        return l;
    }

    @Test
    void constructorRejectsNullClock() {
        assertThrows(IllegalArgumentException.class, () -> new DefaultAIEngine(null));
    }

    @Test
    void generatesFourteenMealsCoveringAllSlots() {
        List<Meal> meals = engine.generateWeeklyMeals("OMNIVORE", pantry(), List.of(), null);
        assertEquals(14, meals.size());
        for (DayOfWeek d : DayOfWeek.values()) {
            assertEquals(1, meals.stream().filter(m -> m.getDay() == d && m.getTime() == MealType.LUNCH).count());
            assertEquals(1, meals.stream().filter(m -> m.getDay() == d && m.getTime() == MealType.DINNER).count());
        }
    }

    @Test
    void expiringItemsAreUsedFirstAndExpiredAreSkipped() {
        List<Meal> meals = engine.generateWeeklyMeals("OMNIVORE", pantry(), List.of(), "");
        List<Integer> first = meals.get(0).getIngredients().stream().map(RecipeIngredient::getFoodId).toList();
        assertTrue(first.contains(14), "la scadenza == oggi e' la piu' urgente");
        assertTrue(first.contains(12));
        for (Meal m : meals) {
            assertFalse(m.getIngredients().stream().anyMatch(i -> i.getFoodId() == 15), "mela scaduta");
            m.getIngredients().forEach(i -> assertTrue(i.getRequiredQuantity() > 0));
        }
    }

    @ParameterizedTest
    @CsvSource({"VEGETARIAN,13", "VEGAN,13", "VEGAN,12", "KETOGENIC,11"})
    void dietExcludesConfiguredCategories(String diet, int excludedFoodId) {
        List<Meal> meals = engine.generateWeeklyMeals(diet, pantry(), List.of(), null);
        for (Meal m : meals) {
            assertFalse(m.getIngredients().stream().anyMatch(i -> i.getFoodId() == excludedFoodId));
        }
    }

    @ParameterizedTest
    @CsvSource({"pollo", "POLLO", "P\u00f2llo"})
    void allergensAndTemporaryExclusionsAreAvoided(String token) {
        Allergen a = new Allergen(token, 1);
        List<Meal> viaAllergen = engine.generateWeeklyMeals("OMNIVORE", pantry(), List.of(a), null);
        List<Meal> viaExclusion = engine.generateWeeklyMeals("OMNIVORE", pantry(), List.of(), "xx, " + token);
        for (Meal m : viaAllergen) {
            assertFalse(m.getIngredients().stream().anyMatch(i -> i.getFoodId() == 13));
        }
        for (Meal m : viaExclusion) {
            assertFalse(m.getIngredients().stream().anyMatch(i -> i.getFoodId() == 13));
        }
    }

    @Test
    void emptyPantryStillProducesFourteenMealsWithoutIngredients() {
        List<Meal> meals = engine.generateWeeklyMeals("HEALTHY", List.of(), List.of(), null);
        assertEquals(14, meals.size());
        assertTrue(meals.stream().allMatch(m -> m.getIngredients().isEmpty()));
    }

    @Test
    void generationIsDeterministic() {
        List<Meal> a = engine.generateWeeklyMeals("MEDITERRANEAN", pantry(), List.of(), null);
        List<Meal> b = engine.generateWeeklyMeals("MEDITERRANEAN", pantry(), List.of(), null);
        for (int i = 0; i < 14; i++) {
            assertEquals(a.get(i).getName(), b.get(i).getName());
        }
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  ", "PALEO", "omnivore"})
    void invalidDietIsRejected(String diet) {
        assertThrows(ValidationException.class, () -> engine.generateWeeklyMeals(diet, pantry(), List.of(), null));
    }

    @Test
    void nullPantryOrAllergensAreRejected() {
        assertThrows(ValidationException.class, () -> engine.generateWeeklyMeals("OMNIVORE", null, List.of(), null));
        assertThrows(ValidationException.class, () -> engine.generateWeeklyMeals("OMNIVORE", pantry(), null, null));
    }

    @Test
    void replaceMealKeepsSlotAndPrefersDifferentFoods() {
        Meal original = engine.generateWeeklyMeals("OMNIVORE", pantry(), List.of(), null).get(3);
        Meal repl = engine.replaceMeal(original, "OMNIVORE", pantry(), List.of(), null);
        assertEquals(original.getDay(), repl.getDay());
        assertEquals(original.getTime(), repl.getTime());
        List<Integer> oldIds = original.getIngredients().stream().map(RecipeIngredient::getFoodId).toList();
        assertTrue(repl.getIngredients().stream().anyMatch(i -> !oldIds.contains(i.getFoodId())));
    }

    @Test
    void replaceMealFallsBackToSameFoodsWhenNoAlternatives() {
        List<PantryItem> one = List.of(item(1, 11, "Pasta", FoodCategory.CEREAL, 500, TODAY.plusDays(5)));
        Meal original = engine.generateWeeklyMeals("OMNIVORE", one, List.of(), null).get(0);
        Meal repl = engine.replaceMeal(original, "OMNIVORE", one, List.of(), null);
        assertEquals(1, repl.getIngredients().size());
    }

    @Test
    void replaceMealRejectsNullMeal() {
        assertThrows(ValidationException.class,
                () -> engine.replaceMeal(null, "OMNIVORE", pantry(), List.of(), null));
    }

    @Test
    void mealsHaveNaturalTitleNumberedStepsAndEstimatedKcal() {
        Meal first = engine.generateWeeklyMeals("OMNIVORE", pantry(), List.of(), null).get(0);
        assertFalse(first.getName().contains("Cena con"), "titolo naturale, non 'Stile: Pasto con a, b, c'");
        assertTrue(first.getName().contains(" con "));
        String[] steps = first.getRecipeProcedure().split("\n");
        assertTrue(steps.length >= 3 && steps.length <= 4);
        for (int i = 0; i < steps.length; i++) {
            assertTrue(steps[i].startsWith((i + 1) + ". "));
        }
        assertTrue(first.getRecipeProcedure().contains("in scadenza"));
        assertTrue(first.getRecipeProcedure().contains(" g)"), "dosi con unita' di misura");
        assertTrue(first.getTotalKcal() > 0 && first.getTotalKcal() != 500.0);
    }

    @Test
    void kcalFallsBackToCategoryEstimateWhenCatalogHasZero() {
        Food f = new Food("Pasta secca", FoodCategory.CEREAL, UnitType.GRAMS, 0.0);
        f.setId(21);
        PantryItem p = new PantryItem(500, TODAY.plusDays(9), 1, 21);
        p.setId(9);
        p.setFood(f);
        Meal m = engine.generateWeeklyMeals("OMNIVORE", List.of(p), List.of(), null).get(0);
        assertTrue(m.getTotalKcal() > 0);
        assertEquals("Pasta secca al naturale", m.getName());
    }

    @Test
    void formatQuantityKeepsPrecisionForKilosAndLitres() {
        assertEquals("0,125 kg", DefaultAIEngine.formatQuantity(0.125, UnitType.KILOGRAMS));
        assertEquals("150 g", DefaultAIEngine.formatQuantity(150, UnitType.GRAMS));
        assertEquals("2 pz", DefaultAIEngine.formatQuantity(2, UnitType.PIECES));
    }

    @Test
    void kilogramFoodWithZeroCatalogKcalIsEstimatedPerKilogram() {
        Food f = new Food("Riso", FoodCategory.CEREAL, UnitType.KILOGRAMS, 0.0);
        f.setId(22);
        PantryItem p = new PantryItem(1, TODAY.plusDays(9), 1, 22);
        p.setId(10);
        p.setFood(f);
        assertTrue(engine.generateWeeklyMeals("OMNIVORE", List.of(p), List.of(), null).get(0).getTotalKcal() > 50);
    }
}

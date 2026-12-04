package indispensabile.logic;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import indispensabile.logic.exception.DataAccessException;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.Allergen;
import indispensabile.model.Food;
import indispensabile.model.Meal;
import indispensabile.model.PantryItem;
import indispensabile.model.RecipeIngredient;
import indispensabile.model.enums.DayOfWeek;
import indispensabile.model.enums.FoodCategory;
import indispensabile.model.enums.MealType;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Motore di generazione menu locale, deterministico e offline (nessuna chiamata di rete, nessuna chiave API).
 * Gli stili alimentari e le categorie escluse sono letti da {@code diets.json} (RNF_S_01 / ODG_05).
 * Le scorte piu' vicine alla scadenza sono assegnate ai primi pasti della settimana (anti-spreco);
 * allergeni ed esclusioni temporanee non compaiono mai negli ingredienti ne' nel nome dei pasti.
 */
public class DefaultAIEngine implements AIEngine {

    static final String DIETS_RESOURCE = "/diets.json";
    static final int MEALS_PER_WEEK = 14;
    static final int INGREDIENTS_PER_MEAL = 3;
    private static final double FALLBACK_KCAL = 500.0;

    private final Clock clock;
    private volatile Map<String, DietStyle> styles;

    /** Stile alimentare caricato da diets.json. */
    private record DietStyle(String code, String label, Set<FoodCategory> excluded) {
    }

    /** Struttura JSON di diets.json (popolata da Gson via reflection). */
    private static final class DietsFile {
        private List<DietEntry> dietStyles;
    }

    private static final class DietEntry {
        private String code;
        private String label;
        private List<String> excludedCategories;
    }

    /**
     * @pre clock != null
     * @post motore inizializzato (diets.json caricato lazy)
     * @throws IllegalArgumentException se clock e' null
     */
    public DefaultAIEngine(Clock clock) {
        if (clock == null) {
            throw new IllegalArgumentException("clock non puo' essere null");
        }
        this.clock = clock;
    }

    /**
     * {@inheritDoc}
     *
     * @pre dietPreference presente in diets.json, pantry e allergens non null
     * @post 14 Meal (MONDAY..SUNDAY x LUNCH/DINNER) senza allergeni/esclusioni, ingredienti dalle scorte
     *       non scadute e compatibili con lo stile, ordinate per scadenza
     * @throws ValidationException se input nulli o stile sconosciuto
     * @throws DataAccessException se diets.json manca o non e' valido
     */
    @Override
    public List<Meal> generateWeeklyMeals(String dietPreference, List<PantryItem> pantry, List<Allergen> allergens,
                                          String temporaryExclusions) {
        DietStyle style = requireStyle(dietPreference);
        List<PantryItem> usable = usableItems(style, pantry, allergens, temporaryExclusions);
        int perItemUses = Math.max(1, (int) Math.ceil(
                (double) MEALS_PER_WEEK * INGREDIENTS_PER_MEAL / Math.max(1, usable.size())));
        List<Meal> meals = new ArrayList<>(MEALS_PER_WEEK);
        DayOfWeek[] days = DayOfWeek.values();
        for (int i = 0; i < MEALS_PER_WEEK; i++) {
            DayOfWeek day = days[i / 2];
            MealType time = i % 2 == 0 ? MealType.LUNCH : MealType.DINNER;
            meals.add(buildMeal(style, usable, i * INGREDIENTS_PER_MEAL, perItemUses, day, time));
        }
        return meals;
    }

    /**
     * {@inheritDoc}
     *
     * @pre toReplace != null, dietPreference valido, allergens non null
     * @post Meal con stesso giorno e fascia, preferendo alimenti diversi da quelli del pasto sostituito
     * @throws ValidationException se input nulli o stile sconosciuto
     * @throws DataAccessException se diets.json manca o non e' valido
     */
    @Override
    public Meal replaceMeal(Meal toReplace, String dietPreference, List<PantryItem> pantry,
                            List<Allergen> allergens, String temporaryExclusions) {
        if (toReplace == null) {
            throw new ValidationException("Pasto da sostituire non valido");
        }
        DietStyle style = requireStyle(dietPreference);
        List<PantryItem> usable = usableItems(style, pantry, allergens, temporaryExclusions);
        Set<Integer> previous = new HashSet<>();
        for (RecipeIngredient ing : toReplace.getIngredients()) {
            previous.add(ing.getFoodId());
        }
        List<PantryItem> pool = new ArrayList<>();
        for (PantryItem p : usable) {
            if (!previous.contains(p.getFoodId())) {
                pool.add(p);
            }
        }
        if (pool.isEmpty()) {
            pool = usable;
        }
        int perItemUses = Math.max(1, (int) Math.ceil(
                (double) MEALS_PER_WEEK * INGREDIENTS_PER_MEAL / Math.max(1, pool.size())));
        return buildMeal(style, pool, 0, perItemUses, toReplace.getDay(), toReplace.getTime());
    }

    private List<PantryItem> usableItems(DietStyle style, List<PantryItem> pantry, List<Allergen> allergens,
                                         String temporaryExclusions) {
        if (pantry == null || allergens == null) {
            throw new ValidationException("Dispensa e allergeni sono obbligatori");
        }
        List<String> forbidden = FoodRestrictions.tokens(allergens, temporaryExclusions);
        LocalDate today = LocalDate.now(clock);
        List<PantryItem> out = new ArrayList<>();
        Set<Integer> seenFoods = new HashSet<>();
        List<PantryItem> sorted = new ArrayList<>(pantry);
        sorted.sort(Comparator.comparing(PantryItem::getExpirationDate).thenComparingInt(PantryItem::getId));
        for (PantryItem p : sorted) {
            Food f = p.getFood();
            if (f == null || p.getQuantity() <= 0 || p.getExpirationDate().isBefore(today)
                    || style.excluded().contains(f.getCategory())
                    || FoodRestrictions.containsAny(f.getName(), forbidden)
                    || !seenFoods.add(p.getFoodId())) {
                continue;
            }
            out.add(p);
        }
        return out;
    }

    private static Meal buildMeal(DietStyle style, List<PantryItem> usable, int start, int perItemUses,
                                  DayOfWeek day, MealType time) {
        List<PantryItem> chosen = new ArrayList<>();
        int n = usable.size();
        for (int k = 0; k < Math.min(INGREDIENTS_PER_MEAL, n); k++) {
            chosen.add(usable.get((start + k) % n));
        }
        String slot = time == MealType.LUNCH ? "Pranzo" : "Cena";
        Meal meal;
        if (chosen.isEmpty()) {
            meal = new Meal(style.label() + ": " + slot + " libero",
                    "Nessuna scorta compatibile in dispensa: aggiungi alimenti per ricevere una ricetta.",
                    0.0, day, time);
            return meal;
        }
        List<String> names = new ArrayList<>();
        double kcal = 0.0;
        List<RecipeIngredient> ingredients = new ArrayList<>();
        for (PantryItem p : chosen) {
            double portion = Math.max(0.01, Math.round(p.getQuantity() / perItemUses * 100.0) / 100.0);
            portion = Math.min(portion, p.getQuantity());
            RecipeIngredient ing = new RecipeIngredient(portion, 0, p.getFoodId());
            ing.setFood(p.getFood());
            ingredients.add(ing);
            names.add(p.getFood().getName());
            kcal += portion * p.getFood().getKcalPerUnit();
        }
        String joined = String.join(", ", names);
        meal = new Meal(style.label() + ": " + slot + " con " + joined,
                "Prepara " + joined + " secondo lo stile " + style.label()
                        + ". Gli ingredienti in scadenza sono usati per primi.",
                kcal > 0 ? Math.round(kcal * 10.0) / 10.0 : FALLBACK_KCAL, day, time);
        meal.setIngredients(ingredients);
        return meal;
    }

    private DietStyle requireStyle(String dietPreference) {
        if (dietPreference == null || dietPreference.isBlank()) {
            throw new ValidationException("Stile alimentare non valido");
        }
        DietStyle style = loadStyles().get(dietPreference.trim());
        if (style == null) {
            throw new ValidationException("Stile alimentare non valido");
        }
        return style;
    }

    private Map<String, DietStyle> loadStyles() {
        Map<String, DietStyle> local = styles;
        if (local == null) {
            local = readStyles();
            styles = local;
        }
        return local;
    }

    private static Map<String, DietStyle> readStyles() {
        try (InputStream in = DefaultAIEngine.class.getResourceAsStream(DIETS_RESOURCE)) {
            if (in == null) {
                throw new DataAccessException("diets.json non trovato");
            }
            try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                DietsFile file = new Gson().fromJson(reader, DietsFile.class);
                Map<String, DietStyle> out = new LinkedHashMap<>();
                if (file != null && file.dietStyles != null) {
                    for (DietEntry e : file.dietStyles) {
                        if (e == null || e.code == null || e.code.isBlank()) {
                            continue;
                        }
                        Set<FoodCategory> excluded = EnumSet.noneOf(FoodCategory.class);
                        if (e.excludedCategories != null) {
                            for (String c : e.excludedCategories) {
                                try {
                                    excluded.add(FoodCategory.valueOf(c.trim()));
                                } catch (IllegalArgumentException | NullPointerException ignored) {
                                    // categoria sconosciuta in diets.json: ignorata
                                }
                            }
                        }
                        String code = e.code.trim();
                        out.put(code, new DietStyle(code,
                                e.label == null || e.label.isBlank() ? code : e.label.trim(), excluded));
                    }
                }
                if (out.isEmpty()) {
                    throw new DataAccessException("diets.json non contiene stili alimentari");
                }
                return Map.copyOf(out);
            }
        } catch (IOException | JsonParseException e) {
            throw new DataAccessException("diets.json non valido", e);
        }
    }
}

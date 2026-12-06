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
import indispensabile.model.enums.UnitType;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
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

    private Meal buildMeal(DietStyle style, List<PantryItem> usable, int start, int perItemUses,
                           DayOfWeek day, MealType time) {
        List<PantryItem> chosen = new ArrayList<>();
        int n = usable.size();
        for (int k = 0; k < Math.min(INGREDIENTS_PER_MEAL, n); k++) {
            chosen.add(usable.get((start + k) % n));
        }
        String slot = time == MealType.LUNCH ? "Pranzo" : "Cena";
        if (chosen.isEmpty()) {
            return new Meal(style.label() + ": " + slot + " libero",
                    "Nessuna scorta compatibile in dispensa: aggiungi alimenti per ricevere una ricetta.",
                    0.0, day, time);
        }
        double kcal = 0.0;
        List<RecipeIngredient> ingredients = new ArrayList<>();
        for (PantryItem p : chosen) {
            Food food = p.getFood();
            double portion = Math.max(0.01, Math.round(p.getQuantity() / perItemUses * 100.0) / 100.0);
            portion = Math.min(portion, Math.max(0.01, mealPortionCap(food)));
            portion = Math.min(portion, p.getQuantity());
            RecipeIngredient ing = new RecipeIngredient(portion, 0, p.getFoodId());
            ing.setFood(food);
            ingredients.add(ing);
            kcal += portion * kcalPerUnit(food);
        }
        Meal meal = new Meal(dishTitle(chosen), recipeSteps(style, chosen, ingredients, time),
                Math.round(kcal * 10.0) / 10.0, day, time);
        meal.setIngredients(ingredients);
        return meal;
    }

    /** Kcal per unita': valore del catalogo, oppure stima per categoria se il catalogo riporta 0. */
    private static double kcalPerUnit(Food food) {
        if (food.getKcalPerUnit() > 0) {
            return food.getKcalPerUnit();
        }
        return switch (food.getCategory()) {
            case BEVERAGE -> 0.0;
            case OTHER -> food.getUnitType() == UnitType.PIECES ? 70.0 : 0.0;
            default -> categoryKcalPerBase(food);
        };
    }

    private static double categoryKcalPerBase(Food food) {
        double perGram = switch (food.getCategory()) {
            case CEREAL -> 3.5;
            case MEAT -> 1.8;
            case FISH -> 1.4;
            case DAIRY -> 2.0;
            case LEGUME -> 1.2;
            case SWEETS -> 4.0;
            case FRUIT -> 0.5;
            default -> 0.3;
        };
        return switch (food.getUnitType()) {
            case PIECES -> perGram * 100.0;
            case KILOGRAMS, LITERS -> perGram * 1000.0;
            default -> perGram;
        };
    }

    /** Dose massima ragionevole per un singolo pasto, nell'unita' di misura dell'alimento. */
    private static double mealPortionCap(Food food) {
        double grams = switch (food.getCategory()) {
            case CEREAL -> 100.0;
            case MEAT, FISH -> 150.0;
            case LEGUME -> 120.0;
            case DAIRY -> 125.0;
            case VEGETABLE -> 200.0;
            case FRUIT -> 150.0;
            case SWEETS -> 30.0;
            case BEVERAGE -> 250.0;
            default -> 30.0;
        };
        return switch (food.getUnitType()) {
            case KILOGRAMS, LITERS -> grams / 1000.0;
            case PIECES -> food.getCategory() == FoodCategory.OTHER || food.getCategory() == FoodCategory.DAIRY
                    ? 2.0 : 1.0;
            default -> grams;
        };
    }

    private static int roleRank(Food food) {
        return switch (food.getCategory()) {
            case CEREAL -> 0;
            case MEAT, FISH, LEGUME -> 1;
            case VEGETABLE -> 2;
            default -> 3;
        };
    }

    private static String lower(String name) {
        return name.toLowerCase(Locale.ITALIAN);
    }

    /** Titolo naturale: "Pasta con tonno in scatola e zucchine" (ingrediente principale + contorni). */
    static String dishTitle(List<PantryItem> chosen) {
        List<PantryItem> ordered = new ArrayList<>(chosen);
        ordered.sort(Comparator.comparingInt(p -> roleRank(p.getFood())));
        String main = ordered.get(0).getFood().getName().trim();
        if (ordered.size() == 1) {
            return main + " al naturale";
        }
        List<String> rest = new ArrayList<>();
        for (int i = 1; i < ordered.size(); i++) {
            rest.add(lower(ordered.get(i).getFood().getName().trim()));
        }
        String tail = rest.size() == 1 ? rest.get(0)
                : String.join(", ", rest.subList(0, rest.size() - 1)) + " e " + rest.get(rest.size() - 1);
        return main + " con " + tail;
    }

    static String formatQuantity(double q, UnitType unit) {
        String num = BigDecimal.valueOf(q).setScale(unit == UnitType.KILOGRAMS || unit == UnitType.LITERS
                ? 3 : 1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString().replace('.', ',');
        return num + " " + switch (unit) {
            case GRAMS -> "g";
            case KILOGRAMS -> "kg";
            case MILLILITERS -> "ml";
            case LITERS -> "l";
            case PIECES -> "pz";
        };
    }

    private static String describe(RecipeIngredient ing) {
        return lower(ing.getFood().getName().trim()) + " (" + formatQuantity(ing.getRequiredQuantity(),
                ing.getFood().getUnitType()) + ")";
    }

    private static String listOf(List<RecipeIngredient> items) {
        List<String> parts = new ArrayList<>();
        for (RecipeIngredient i : items) {
            parts.add(describe(i));
        }
        return parts.size() <= 1 ? String.join("", parts)
                : String.join(", ", parts.subList(0, parts.size() - 1)) + " e " + parts.get(parts.size() - 1);
    }

    /** Procedimento numerato (una riga per step, "N. testo"), coerente con gli ingredienti scelti. */
    private String recipeSteps(DietStyle style, List<PantryItem> chosen, List<RecipeIngredient> ingredients,
                               MealType time) {
        LocalDate today = LocalDate.now(clock);
        List<String> urgent = new ArrayList<>();
        for (PantryItem p : chosen) {
            if (!p.getExpirationDate().isAfter(today.plusDays(3))) {
                urgent.add(lower(p.getFood().getName().trim()));
            }
        }
        List<RecipeIngredient> carbs = new ArrayList<>();
        List<RecipeIngredient> proteins = new ArrayList<>();
        List<RecipeIngredient> veggies = new ArrayList<>();
        List<RecipeIngredient> others = new ArrayList<>();
        for (RecipeIngredient i : ingredients) {
            switch (roleRank(i.getFood())) {
                case 0 -> carbs.add(i);
                case 1 -> proteins.add(i);
                case 2 -> veggies.add(i);
                default -> others.add(i);
            }
        }
        List<String> steps = new ArrayList<>();
        String prep = "Prepara gli ingredienti: " + listOf(ingredients) + ".";
        if (!urgent.isEmpty()) {
            prep += " Parti da " + String.join(", ", urgent)
                    + " (in scadenza): da usare per primi per evitare sprechi.";
        }
        steps.add(prep);
        if (!veggies.isEmpty()) {
            steps.add("Lava e taglia " + listOf(veggies) + ", poi cuoci in padella con un filo d'olio per 8-10 minuti.");
        }
        if (!proteins.isEmpty()) {
            steps.add("Cuoci " + listOf(proteins) + " a fuoco medio finche' e' ben cotto, regolando di sale.");
        }
        if (!carbs.isEmpty()) {
            steps.add("Cuoci " + listOf(carbs) + " in acqua salata (o secondo le indicazioni sulla confezione) e scola.");
        }
        if (!others.isEmpty()) {
            steps.add("Aggiungi " + listOf(others) + " a fine preparazione.");
        }
        steps.add("Unisci tutto, mescola e servi caldo: " + (time == MealType.LUNCH ? "un pranzo" : "una cena")
                + " in stile " + style.label() + ".");
        // massimo 4 step: unisce i passaggi intermedi se necessario
        while (steps.size() > 4) {
            String merged = steps.get(1) + " " + steps.get(2);
            steps.remove(2);
            steps.set(1, merged);
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < steps.size(); i++) {
            if (i > 0) {
                sb.append('\n');
            }
            sb.append(i + 1).append(". ").append(steps.get(i));
        }
        return sb.toString();
    }

    /**
     * Etichetta leggibile dello stile alimentare (usata anche dai motori che delegano a questo).
     *
     * @pre dietPreference presente in diets.json
     * @throws ValidationException se lo stile e' nullo o sconosciuto
     */
    String dietLabel(String dietPreference) {
        return requireStyle(dietPreference).label();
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

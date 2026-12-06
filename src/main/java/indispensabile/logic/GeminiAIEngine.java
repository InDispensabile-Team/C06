package indispensabile.logic;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import indispensabile.logic.exception.ValidationException;
import indispensabile.model.Allergen;
import indispensabile.model.Food;
import indispensabile.model.Meal;
import indispensabile.model.PantryItem;
import indispensabile.model.RecipeIngredient;
import indispensabile.model.enums.DayOfWeek;
import indispensabile.model.enums.MealType;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * Motore di generazione menu basato su Gemini (Strategy di {@link AIEngine}).
 * La risposta e' validata in modo difensivo (foodId reali, allergeni, campi malformati); in caso di errore HTTP,
 * timeout o JSON non valido si ricade silenziosamente su {@link DefaultAIEngine}.
 * La chiave API e' passata dal chiamante (variabile d'ambiente) e non viene mai loggata ne' inclusa nei messaggi.
 */
public class GeminiAIEngine implements AIEngine {

    /** Modello di default, sovrascrivibile con la variabile d'ambiente GEMINI_MODEL. */
    public static final String DEFAULT_MODEL = "gemini-3.5-flash-lite";
    static final String ENDPOINT_BASE = "https://generativelanguage.googleapis.com/v1beta/models/";
    static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(20);
    static final int EXPIRING_DAYS = 3;
    private static final Pattern MODEL_NAME = Pattern.compile("[A-Za-z0-9._-]{1,80}");
    private static final int MAX_TEXT = 100;
    private static final double MAX_MEAL_KCAL = 3000.0;
    private static final Logger LOGGER = Logger.getLogger(GeminiAIEngine.class.getName());

    private final String apiKey;
    private final URI endpoint;
    private final Clock clock;
    private final DefaultAIEngine fallback;
    private final HttpClient http;
    private final Gson gson = new Gson();

    /**
     * @pre apiKey non vuota, clock e fallback non null; model nullo/vuoto/non valido => DEFAULT_MODEL
     * @post motore pronto (nessuna chiamata di rete nel costruttore)
     * @throws IllegalArgumentException se apiKey e' vuota o clock/fallback sono null
     */
    public GeminiAIEngine(String apiKey, String model, Clock clock, DefaultAIEngine fallback) {
        this(apiKey, model, clock, fallback, HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
    }

    GeminiAIEngine(String apiKey, String model, Clock clock, DefaultAIEngine fallback, HttpClient http) {
        if (apiKey == null || apiKey.isBlank() || clock == null || fallback == null || http == null) {
            throw new IllegalArgumentException("apiKey, clock e fallback sono obbligatori");
        }
        this.apiKey = apiKey.trim();
        String m = model == null ? "" : model.trim();
        this.endpoint = URI.create(ENDPOINT_BASE + (MODEL_NAME.matcher(m).matches() ? m : DEFAULT_MODEL)
                + ":generateContent");
        this.clock = clock;
        this.fallback = fallback;
        this.http = http;
    }

    /**
     * {@inheritDoc}
     *
     * @pre come {@link AIEngine#generateWeeklyMeals}
     * @post 14 Meal; gli slot non validi o l'intera settimana in caso di errore provengono da DefaultAIEngine
     * @throws ValidationException se input nulli o stile sconosciuto
     */
    @Override
    public List<Meal> generateWeeklyMeals(String dietPreference, List<PantryItem> pantry, List<Allergen> allergens,
                                          String temporaryExclusions) {
        String dietLabel = fallback.dietLabel(dietPreference);
        List<PantryItem> usable = usable(pantry, allergens, temporaryExclusions);
        List<String> forbidden = FoodRestrictions.tokens(allergens, temporaryExclusions);
        if (usable.isEmpty()) {
            return fallback.generateWeeklyMeals(dietPreference, pantry, allergens, temporaryExclusions);
        }
        try {
            String prompt = buildPrompt(dietLabel, usable, allergens, temporaryExclusions,
                    DefaultAIEngine.MEALS_PER_WEEK, null);
            Map<String, Meal> bySlot = parseMeals(call(prompt), usable, forbidden);
            List<Meal> out = new ArrayList<>(DefaultAIEngine.MEALS_PER_WEEK);
            List<Meal> defaults = null;
            for (DayOfWeek d : DayOfWeek.values()) {
                for (MealType t : MealType.values()) {
                    Meal m = bySlot.get(slotKey(d, t));
                    if (m == null) {
                        if (defaults == null) {
                            defaults = fallback.generateWeeklyMeals(dietPreference, pantry, allergens,
                                    temporaryExclusions);
                        }
                        m = slotOf(defaults, d, t);
                    }
                    out.add(m);
                }
            }
            return out;
        } catch (GeminiException e) {
            LOGGER.log(Level.WARNING, "Gemini non disponibile ({0}): uso il motore locale", e.getMessage());
            return fallback.generateWeeklyMeals(dietPreference, pantry, allergens, temporaryExclusions);
        }
    }

    /**
     * {@inheritDoc}
     *
     * @pre come {@link AIEngine#replaceMeal}
     * @post Meal con stesso giorno e fascia; in caso di errore proviene da DefaultAIEngine
     * @throws ValidationException se input nulli o stile sconosciuto
     */
    @Override
    public Meal replaceMeal(Meal toReplace, String dietPreference, List<PantryItem> pantry,
                            List<Allergen> allergens, String temporaryExclusions) {
        if (toReplace == null) {
            throw new ValidationException("Pasto da sostituire non valido");
        }
        String dietLabel = fallback.dietLabel(dietPreference);
        List<PantryItem> usable = usable(pantry, allergens, temporaryExclusions);
        List<String> forbidden = FoodRestrictions.tokens(allergens, temporaryExclusions);
        if (!usable.isEmpty()) {
            try {
                String prompt = buildPrompt(dietLabel, usable, allergens, temporaryExclusions, 1, toReplace);
                Meal m = parseMeals(call(prompt), usable, forbidden).get(slotKey(toReplace.getDay(),
                        toReplace.getTime()));
                if (m != null && !FoodRestrictions.normalize(m.getName())
                        .equals(FoodRestrictions.normalize(toReplace.getName()))) {
                    return m;
                }
                LOGGER.warning("Gemini: sostituzione non valida o identica, uso il motore locale");
            } catch (GeminiException e) {
                LOGGER.log(Level.WARNING, "Gemini non disponibile ({0}): uso il motore locale", e.getMessage());
            }
        }
        return fallback.replaceMeal(toReplace, dietPreference, pantry, allergens, temporaryExclusions);
    }

    // ---------------------------------------------------------------- pantry

    private List<PantryItem> usable(List<PantryItem> pantry, List<Allergen> allergens, String exclusions) {
        if (pantry == null || allergens == null) {
            throw new ValidationException("Dispensa e allergeni sono obbligatori");
        }
        List<String> forbidden = FoodRestrictions.tokens(allergens, exclusions);
        LocalDate today = LocalDate.now(clock);
        List<PantryItem> sorted = new ArrayList<>(pantry);
        sorted.sort(Comparator.comparing(PantryItem::getExpirationDate).thenComparingInt(PantryItem::getId));
        List<PantryItem> out = new ArrayList<>();
        Set<Integer> seen = new HashSet<>();
        for (PantryItem p : sorted) {
            Food f = p.getFood();
            if (f == null || p.getQuantity() <= 0 || p.getExpirationDate().isBefore(today)
                    || FoodRestrictions.containsAny(f.getName(), forbidden) || !seen.add(p.getFoodId())) {
                continue;
            }
            out.add(p);
        }
        return out;
    }

    // ---------------------------------------------------------------- prompt

    /** Rimuove a-capo/controlli e limita la lunghezza: i testi utente non devono alterare la struttura del prompt. */
    private static String clean(String s) {
        if (s == null) {
            return "";
        }
        String t = s.replaceAll("[\\p{Cntrl}\"\\\\]", " ").trim();
        return t.length() > MAX_TEXT ? t.substring(0, MAX_TEXT) : t;
    }

    /**
     * Costruisce il prompt in italiano.
     *
     * @param count numero di pasti richiesti (14, oppure 1 per la sostituzione)
     * @param toReplace pasto da sostituire (nullable)
     */
    String buildPrompt(String dietLabel, List<PantryItem> usable, List<Allergen> allergens, String exclusions,
                       int count, Meal toReplace) {
        LocalDate today = LocalDate.now(clock);
        StringBuilder sb = new StringBuilder(2048);
        sb.append("Sei un nutrizionista italiano esperto di cucina circolare e anti-spreco. ");
        if (toReplace == null) {
            sb.append("Crea un menu settimanale con esattamente ").append(count)
                    .append(" pasti: 7 giorni (MONDAY..SUNDAY), ciascuno con LUNCH (Pranzo) e DINNER (Cena).\n");
        } else {
            sb.append("Crea esattamente 1 pasto sostitutivo per day=").append(toReplace.getDay())
                    .append(" e mealType=").append(toReplace.getTime())
                    .append(", diverso da \"").append(clean(toReplace.getName())).append("\".\n");
        }
        sb.append("Stile alimentare: ").append(clean(dietLabel)).append(".\n");
        sb.append("Alimenti disponibili in dispensa (usa SOLO questi foodId):\n");
        for (PantryItem p : usable) {
            Food f = p.getFood();
            sb.append("- foodId=").append(p.getFoodId()).append(", nome=").append(clean(f.getName()))
                    .append(", disponibile=").append(DefaultAIEngine.formatQuantity(p.getQuantity(), f.getUnitType()))
                    .append(", scadenza=").append(p.getExpirationDate());
            if (!p.getExpirationDate().isAfter(today.plusDays(EXPIRING_DAYS))) {
                sb.append(" (IN SCADENZA: da usare con priorita' nei primi giorni per evitare sprechi)");
            }
            sb.append('\n');
        }
        List<String> avoid = new ArrayList<>();
        for (Allergen a : allergens) {
            if (a != null && !clean(a.getName()).isEmpty()) {
                avoid.add(clean(a.getName()));
            }
        }
        sb.append("Allergeni/intolleranze da evitare ASSOLUTAMENTE (mai negli ingredienti, nei titoli o nei passaggi): ")
                .append(avoid.isEmpty() ? "nessuno" : String.join(", ", avoid)).append(".\n");
        String ex = clean(exclusions);
        sb.append("Esclusioni temporanee da evitare: ").append(ex.isEmpty() ? "nessuna" : ex).append(".\n");
        sb.append("Gli ingredienti dei piatti devono corrispondere ESATTAMENTE agli alimenti della dispensa elencati "
                + "sopra: usa solo i loro foodId e, nei titoli e nei passaggi, esattamente i loro nomi, senza sinonimi "
                + "o ingredienti non presenti.\n");
        sb.append("Regole: titoli naturali in italiano (es. \"Spaghetti con tonno e zucchine\"); calorie realistiche "
                + "per porzione singola; ingredients = array di {foodId, quantity} con dosi realistiche per una "
                + "persona, nell'unita' indicata e mai oltre la quantita' disponibile; steps = 5-6 passaggi molto dettagliati e "
                + "pratici in italiano, senza numerazione. In OGNI passaggio: indica sempre l'utensile (pentola "
                + "capiente, padella antiaderente, teglia, ciotola, scolapasta); ripeti le quantita' esatte degli "
                + "ingredienti usati (es. \"Porta a ebollizione 1 litro d'acqua salata e cuoci 80 g di rigatoni "
                + "per 11 minuti\"); indica fiamma o temperatura (fuoco basso, medio, vivace, forno a 180°C), tempi "
                + "precisi in minuti e segnali visivi (es. \"finche' l'aglio non diventa dorato\", \"finche' la "
                + "salsa non si addensa\").\n");
        sb.append("Rispondi SOLO con JSON valido, senza testo extra, nel formato: {\"meals\":[{\"day\":\"MONDAY\","
                + "\"mealType\":\"LUNCH\",\"title\":\"...\",\"calories\":550,\"ingredients\":[{\"foodId\":1,"
                + "\"quantity\":100}],\"steps\":[\"...\",\"...\",\"...\",\"...\",\"...\"]}]}");
        return sb.toString();
    }

    // ---------------------------------------------------------------- HTTP

    String requestBody(String prompt) {
        JsonObject part = new JsonObject();
        part.addProperty("text", prompt);
        JsonArray parts = new JsonArray();
        parts.add(part);
        JsonObject content = new JsonObject();
        content.addProperty("role", "user");
        content.add("parts", parts);
        JsonArray contents = new JsonArray();
        contents.add(content);
        JsonObject cfg = new JsonObject();
        cfg.addProperty("responseMimeType", "application/json");
        cfg.addProperty("temperature", 0.7);
        JsonObject root = new JsonObject();
        root.add("contents", contents);
        root.add("generationConfig", cfg);
        return gson.toJson(root);
    }

    private String call(String prompt) {
        HttpRequest req = HttpRequest.newBuilder(endpoint)
                .timeout(REQUEST_TIMEOUT)
                .header("Content-Type", "application/json")
                .header("x-goog-api-key", apiKey)
                .POST(HttpRequest.BodyPublishers.ofString(requestBody(prompt)))
                .build();
        try {
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp == null || resp.statusCode() != 200 || resp.body() == null) {
                throw new GeminiException("HTTP " + (resp == null ? "null" : resp.statusCode()));
            }
            return resp.body();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new GeminiException("interrotto");
        } catch (GeminiException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            throw new GeminiException(e.getClass().getSimpleName()); // solo il tipo: nessun dettaglio sensibile
        }
    }

    // --------------------------------------------------------------- parsing

    private static Meal slotOf(List<Meal> week, DayOfWeek d, MealType t) {
        return week.stream().filter(x -> x.getDay() == d && x.getTime() == t).findFirst().orElseThrow();
    }

    private static String slotKey(DayOfWeek d, MealType t) {
        return d + "/" + t;
    }

    /**
     * Estrae e valida i pasti dalla risposta Gemini.
     *
     * @return mappa slot "DAY/TYPE" -> Meal valido (i pasti malformati sono scartati)
     * @throws GeminiException se la risposta non e' JSON valido o non contiene alcun pasto valido
     */
    Map<String, Meal> parseMeals(String responseBody, List<PantryItem> usable, List<String> forbidden) {
        JsonArray raw;
        try {
            JsonObject root = JsonParser.parseString(responseBody).getAsJsonObject();
            JsonObject candidate = firstObject(requireArray(root, "candidates"));
            JsonObject content = requireObject(candidate, "content");
            JsonObject part = firstObject(requireArray(content, "parts"));
            if (!part.has("text") || !part.get("text").isJsonPrimitive()) {
                throw new GeminiException("risposta senza testo");
            }
            JsonElement payload = JsonParser.parseString(stripFence(part.get("text").getAsString()));
            raw = payload.isJsonArray() ? payload.getAsJsonArray() : requireArray(payload.getAsJsonObject(), "meals");
        } catch (JsonParseException | IllegalStateException | ClassCastException | UnsupportedOperationException e) {
            throw new GeminiException("JSON non valido");
        }
        if (raw == null) {
            throw new GeminiException("JSON senza pasti");
        }
        Map<Integer, PantryItem> byFood = new LinkedHashMap<>();
        usable.forEach(p -> byFood.put(p.getFoodId(), p));
        Map<String, Meal> out = new LinkedHashMap<>();
        for (JsonElement e : raw) {
            try {
                Meal m = toMeal(e.getAsJsonObject(), byFood, forbidden);
                if (m != null) {
                    out.putIfAbsent(slotKey(m.getDay(), m.getTime()), m);
                }
            } catch (RuntimeException bad) {
                // pasto malformato: scartato (lo slot sara' coperto dal motore locale); nessun dato nel log
                LOGGER.log(Level.FINE, "Gemini: pasto malformato scartato ({0})", bad.getClass().getSimpleName());
            }
        }
        if (out.isEmpty()) {
            throw new GeminiException("nessun pasto valido");
        }
        return out;
    }

    private static JsonArray requireArray(JsonObject o, String key) {
        if (!o.has(key) || !o.get(key).isJsonArray()) {
            throw new GeminiException("campo mancante: " + key);
        }
        return o.getAsJsonArray(key);
    }

    private static JsonObject requireObject(JsonObject o, String key) {
        if (!o.has(key) || !o.get(key).isJsonObject()) {
            throw new GeminiException("campo mancante: " + key);
        }
        return o.getAsJsonObject(key);
    }

    private static JsonObject firstObject(JsonArray a) {
        if (a.isEmpty() || !a.get(0).isJsonObject()) {
            throw new GeminiException("array vuoto");
        }
        return a.get(0).getAsJsonObject();
    }

    private static String stripFence(String text) {
        String t = text.trim();
        if (t.startsWith("```")) {
            int nl = t.indexOf('\n');
            int end = t.lastIndexOf("```");
            if (nl > 0 && end > nl) {
                t = t.substring(nl + 1, end).trim();
            }
        }
        return t;
    }

    private Meal toMeal(JsonObject o, Map<Integer, PantryItem> byFood, List<String> forbidden) {
        DayOfWeek day = DayOfWeek.valueOf(o.get("day").getAsString().trim().toUpperCase(Locale.ROOT));
        String type = o.get("mealType").getAsString().trim().toUpperCase(Locale.ROOT);
        MealType time = type.equals("PRANZO") ? MealType.LUNCH
                : type.equals("CENA") ? MealType.DINNER : MealType.valueOf(type);
        String title = o.get("title").getAsString().trim();
        if (title.isEmpty() || FoodRestrictions.containsAny(title, forbidden)) {
            return null;
        }
        List<RecipeIngredient> ingredients = new ArrayList<>();
        Set<Integer> used = new HashSet<>();
        double computedKcal = 0.0;
        for (JsonElement ie : o.getAsJsonArray("ingredients")) {
            try {
                JsonObject io = ie.getAsJsonObject();
                PantryItem p = byFood.get(io.get("foodId").getAsInt());
                double qty = io.get("quantity").getAsDouble();
                if (p == null || !used.add(p.getFoodId()) || !(qty > 0) || Double.isInfinite(qty)) {
                    continue;
                }
                qty = Math.min(Math.round(qty * 100.0) / 100.0, p.getQuantity());
                if (qty <= 0) {
                    continue;
                }
                RecipeIngredient ing = new RecipeIngredient(qty, 0, p.getFoodId());
                ing.setFood(p.getFood());
                ingredients.add(ing);
                computedKcal += qty * p.getFood().getKcalPerUnit();
            } catch (RuntimeException e) {
                LOGGER.log(Level.FINE, "Gemini: ingrediente malformato scartato ({0})", e.getClass().getSimpleName());
            }
        }
        if (ingredients.isEmpty()) {
            return null;
        }
        List<String> steps = new ArrayList<>();
        for (JsonElement se : o.getAsJsonArray("steps")) {
            String s = se.getAsString().replaceAll("^\\s*\\d+[.)]\\s*", "").replaceAll("[\\r\\n]+", " ").trim();
            if (!s.isEmpty()) {
                if (FoodRestrictions.containsAny(s, forbidden)) {
                    return null;
                }
                steps.add(s);
            }
        }
        if (steps.isEmpty()) {
            return null;
        }
        double kcal = parseCalories(o);
        if (Double.isNaN(kcal) || kcal <= 0 || kcal > MAX_MEAL_KCAL) {
            kcal = Math.min(Math.round(computedKcal * 10.0) / 10.0, MAX_MEAL_KCAL);
        }
        StringBuilder proc = new StringBuilder();
        for (int i = 0; i < steps.size(); i++) {
            if (i > 0) {
                proc.append('\n');
            }
            proc.append(i + 1).append(". ").append(steps.get(i));
        }
        Meal meal = new Meal(title, proc.toString(), kcal, day, time);
        meal.setIngredients(ingredients);
        return meal;
    }

    /** Calorie dichiarate; 0 se mancanti o non numeriche (verranno calcolate dagli ingredienti). */
    private static double parseCalories(JsonObject o) {
        if (!o.has("calories") || !o.get("calories").isJsonPrimitive()) {
            return 0.0;
        }
        try {
            return o.get("calories").getAsDouble();
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    /** Errore interno (mai propagato fuori): il messaggio non contiene mai la chiave API. */
    private static final class GeminiException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        GeminiException(String message) {
            super(message);
        }
    }
}

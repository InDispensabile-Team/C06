package indispensabile.logic;

import indispensabile.model.Allergen;
import indispensabile.model.Food;
import indispensabile.model.Meal;
import indispensabile.model.RecipeIngredient;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Utility di dominio (package-private) per il confronto di allergeni/esclusioni con nomi di alimenti e pasti.
 * Il confronto e' case-insensitive e ignora gli accenti.
 */
final class FoodRestrictions {

    private FoodRestrictions() {
    }

    /**
     * Costruisce l'elenco normalizzato dei termini vietati (allergeni + esclusioni temporanee separate da
     * virgola, punto e virgola o a capo).
     *
     * @pre nessuna (null ammessi)
     * @post lista non null e non modificabile di termini normalizzati non vuoti
     */
    static List<String> tokens(List<Allergen> allergens, String temporaryExclusions) {
        List<String> out = new ArrayList<>();
        if (allergens != null) {
            for (Allergen a : allergens) {
                addToken(out, a == null ? null : a.getName());
            }
        }
        if (temporaryExclusions != null) {
            for (String part : temporaryExclusions.split("[,;\\n]")) {
                addToken(out, part);
            }
        }
        return List.copyOf(out);
    }

    private static void addToken(List<String> out, String raw) {
        String n = normalize(raw);
        if (!n.isEmpty() && !out.contains(n)) {
            out.add(n);
        }
    }

    /**
     * @pre nessuna
     * @post stringa minuscola senza accenti e senza spazi ai bordi ("" se null)
     */
    static String normalize(String s) {
        if (s == null) {
            return "";
        }
        String decomposed = Normalizer.normalize(s.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{M}", "");
    }

    /**
     * @pre nessuna
     * @post nessuna modifica
     * @return true se text contiene almeno uno dei termini
     */
    static boolean containsAny(String text, List<String> tokens) {
        String n = normalize(text);
        for (String t : tokens) {
            if (n.contains(t)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Verifica se un pasto contiene un termine vietato nel nome o in un ingrediente.
     *
     * @param foodNames mappa foodId -> nome, usata se l'ingrediente non ha il Food caricato (nullable)
     * @pre meal != null
     * @post nessuna modifica
     */
    static boolean mealViolates(Meal meal, List<String> tokens, Map<Integer, String> foodNames) {
        if (tokens.isEmpty()) {
            return false;
        }
        if (containsAny(meal.getName(), tokens)) {
            return true;
        }
        for (RecipeIngredient ing : meal.getIngredients()) {
            Food f = ing.getFood();
            String name = f != null ? f.getName() : (foodNames == null ? null : foodNames.get(ing.getFoodId()));
            if (containsAny(name, tokens)) {
                return true;
            }
        }
        return false;
    }
}

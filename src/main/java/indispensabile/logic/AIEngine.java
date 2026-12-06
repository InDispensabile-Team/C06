package indispensabile.logic;

import indispensabile.model.Allergen;
import indispensabile.model.Meal;
import indispensabile.model.PantryItem;
import java.util.List;

/**
 * Interfaccia del motore IA di generazione menu (isolabile con Mockito).
 * Nessuna chiave API hardcodata: configurazione da config.properties o variabili d'ambiente.
 */
public interface AIEngine {

    /**
     * Genera i 14 pasti (7 giorni x pranzo/cena) del menu settimanale.
     *
     * @pre dietPreference non null (valore di diets.json), pantry e allergens non null
     * @post lista di 14 Meal con ingredienti, giorno e fascia valorizzati
     * @throws indispensabile.logic.exception.ValidationException se input non valido
     * @throws indispensabile.logic.exception.DataAccessException se il servizio IA non e' raggiungibile
     */
    List<Meal> generateWeeklyMeals(String dietPreference, List<PantryItem> pantry, List<Allergen> allergens,
                                   String temporaryExclusions);

    /**
     * Genera un piatto sostitutivo per un pasto che viola le esclusioni.
     *
     * @pre toReplace != null, dietPreference non null, allergens non null
     * @post Meal con stesso giorno e fascia di toReplace
     * @throws indispensabile.logic.exception.DataAccessException se il servizio IA non e' raggiungibile
     */
    Meal replaceMeal(Meal toReplace, String dietPreference, List<PantryItem> pantry, List<Allergen> allergens,
                     String temporaryExclusions);
}

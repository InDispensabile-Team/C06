package indispensabile.model;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Piano alimentare settimanale.
 *
 * @invariant endDate >= startDate (se entrambe impostate) && dietPreference non vuota
 */
public class WeeklyMenu {
    private int id;
    private LocalDate startDate;
    private LocalDate endDate;
    private String dietPreference = "OMNIVORE";
    private int userId;
    private List<Meal> meals = new ArrayList<>();
    private List<PantryItem> prioritizedItems = new ArrayList<>();

    public WeeklyMenu() { }

    /**
     * @pre startDate/endDate non null, endDate >= startDate, dietPreference non vuota
     * @throws IllegalArgumentException se un vincolo e' violato
     */
    public WeeklyMenu(LocalDate startDate, LocalDate endDate, String dietPreference, int userId) {
        setPeriod(startDate, endDate);
        setDietPreference(dietPreference);
        this.userId = userId;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }

    /**
     * Imposta atomicamente il periodo.
     *
     * @pre startDate, endDate non null && endDate >= startDate
     * @post getStartDate() == startDate && getEndDate() == endDate
     * @throws IllegalArgumentException se null o endDate &lt; startDate
     */
    public void setPeriod(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null) {
            throw new IllegalArgumentException("startDate e endDate non possono essere null");
        }
        if (endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("endDate deve essere >= startDate");
        }
        this.startDate = startDate;
        this.endDate = endDate;
    }

    /**
     * @pre startDate != null e (endDate == null oppure startDate &lt;= endDate)
     * @throws IllegalArgumentException altrimenti
     */
    public void setStartDate(LocalDate startDate) {
        if (startDate == null) {
            throw new IllegalArgumentException("startDate non puo' essere null");
        }
        if (endDate != null && endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("endDate deve essere >= startDate");
        }
        this.startDate = startDate;
    }

    /**
     * @pre endDate != null e (startDate == null oppure endDate >= startDate)
     * @throws IllegalArgumentException altrimenti
     */
    public void setEndDate(LocalDate endDate) {
        if (endDate == null) {
            throw new IllegalArgumentException("endDate non puo' essere null");
        }
        if (startDate != null && endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("endDate deve essere >= startDate");
        }
        this.endDate = endDate;
    }

    public String getDietPreference() { return dietPreference; }

    /** @throws IllegalArgumentException se nulla/vuota o &gt; 100 caratteri */
    public void setDietPreference(String dietPreference) {
        if (dietPreference == null || dietPreference.isBlank() || dietPreference.length() > 100) {
            throw new IllegalArgumentException("dietPreference non valida (non vuota, max 100 caratteri)");
        }
        this.dietPreference = dietPreference.trim();
    }

    public int getUserId() { return userId; }
    public void setUserId(int userId) { this.userId = userId; }

    /** @return lista modificabile dei pasti (mai null) */
    public List<Meal> getMeals() { return meals; }
    public void setMeals(List<Meal> meals) {
        this.meals = meals == null ? new ArrayList<>() : new ArrayList<>(meals);
    }

    /** @return lista modificabile degli item prioritari anti-spreco (mai null) */
    public List<PantryItem> getPrioritizedItems() { return prioritizedItems; }
    public void setPrioritizedItems(List<PantryItem> prioritizedItems) {
        this.prioritizedItems = prioritizedItems == null ? new ArrayList<>() : new ArrayList<>(prioritizedItems);
    }

    @Override
    public String toString() {
        return "WeeklyMenu{id=" + id + ", startDate=" + startDate + ", endDate=" + endDate
                + ", dietPreference='" + dietPreference + "', userId=" + userId + "}";
    }
}

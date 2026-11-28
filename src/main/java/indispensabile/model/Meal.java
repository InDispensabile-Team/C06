package indispensabile.model;

import indispensabile.model.enums.DayOfWeek;
import indispensabile.model.enums.MealType;
import java.util.ArrayList;
import java.util.List;

/**
 * Pasto pianificato in un menu settimanale.
 *
 * @invariant name non vuoto && totalKcal >= 0 && ingredients != null
 */
public class Meal {
    private int id;
    private String name;
    private String recipeProcedure;
    private double totalKcal;
    private DayOfWeek day;
    private MealType time;
    private boolean consumed;
    private int weeklyMenuId;
    private List<RecipeIngredient> ingredients = new ArrayList<>();

    public Meal() { }

    /**
     * @pre name non vuoto, totalKcal >= 0, day e time non null
     * @post consumed == false
     * @throws IllegalArgumentException se un vincolo e' violato
     */
    public Meal(String name, String recipeProcedure, double totalKcal, DayOfWeek day, MealType time) {
        setName(name);
        setRecipeProcedure(recipeProcedure);
        setTotalKcal(totalKcal);
        setDay(day);
        setTime(time);
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public String getName() { return name; }

    /** @throws IllegalArgumentException se nullo/vuoto */
    public void setName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Il nome del pasto non puo' essere vuoto");
        }
        this.name = name.trim();
    }

    /** @return procedura ricetta (nullable) */
    public String getRecipeProcedure() { return recipeProcedure; }
    public void setRecipeProcedure(String recipeProcedure) { this.recipeProcedure = recipeProcedure; }
    public double getTotalKcal() { return totalKcal; }

    /** @throws IllegalArgumentException se negativo o non finito */
    public void setTotalKcal(double totalKcal) {
        if (Double.isNaN(totalKcal) || Double.isInfinite(totalKcal) || totalKcal < 0) {
            throw new IllegalArgumentException("totalKcal deve essere >= 0");
        }
        this.totalKcal = totalKcal;
    }

    public DayOfWeek getDay() { return day; }

    /** @throws IllegalArgumentException se null */
    public void setDay(DayOfWeek day) {
        if (day == null) {
            throw new IllegalArgumentException("day non puo' essere null");
        }
        this.day = day;
    }

    public MealType getTime() { return time; }

    /** @throws IllegalArgumentException se null */
    public void setTime(MealType time) {
        if (time == null) {
            throw new IllegalArgumentException("time non puo' essere null");
        }
        this.time = time;
    }

    public boolean isConsumed() { return consumed; }
    public void setConsumed(boolean consumed) { this.consumed = consumed; }
    public int getWeeklyMenuId() { return weeklyMenuId; }
    public void setWeeklyMenuId(int weeklyMenuId) { this.weeklyMenuId = weeklyMenuId; }

    /** @return lista modificabile degli ingredienti (mai null) */
    public List<RecipeIngredient> getIngredients() { return ingredients; }

    /** @post getIngredients() non e' mai null (null viene trattato come lista vuota) */
    public void setIngredients(List<RecipeIngredient> ingredients) {
        this.ingredients = ingredients == null ? new ArrayList<>() : new ArrayList<>(ingredients);
    }

    /** @throws IllegalArgumentException se ingredient null */
    public void addIngredient(RecipeIngredient ingredient) {
        if (ingredient == null) {
            throw new IllegalArgumentException("ingredient non puo' essere null");
        }
        ingredients.add(ingredient);
    }

    @Override
    public String toString() {
        return "Meal{id=" + id + ", name='" + name + "', day=" + day + ", time=" + time
                + ", totalKcal=" + totalKcal + ", consumed=" + consumed + ", weeklyMenuId=" + weeklyMenuId + "}";
    }
}

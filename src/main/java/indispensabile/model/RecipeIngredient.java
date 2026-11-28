package indispensabile.model;

/**
 * Ingrediente richiesto da un pasto.
 *
 * @invariant requiredQuantity > 0
 */
public class RecipeIngredient {
    private int id;
    private double requiredQuantity = 1.0;
    private int mealId;
    private int foodId;
    private Food food;

    public RecipeIngredient() { }

    /**
     * @pre requiredQuantity > 0
     * @throws IllegalArgumentException se requiredQuantity &lt;= 0
     */
    public RecipeIngredient(double requiredQuantity, int mealId, int foodId) {
        setRequiredQuantity(requiredQuantity);
        this.mealId = mealId;
        this.foodId = foodId;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public double getRequiredQuantity() { return requiredQuantity; }

    /** @throws IllegalArgumentException se &lt;= 0 o non finito */
    public void setRequiredQuantity(double requiredQuantity) {
        if (Double.isNaN(requiredQuantity) || Double.isInfinite(requiredQuantity) || requiredQuantity <= 0) {
            throw new IllegalArgumentException("requiredQuantity deve essere > 0");
        }
        this.requiredQuantity = requiredQuantity;
    }

    public int getMealId() { return mealId; }
    public void setMealId(int mealId) { this.mealId = mealId; }
    public int getFoodId() { return foodId; }
    public void setFoodId(int foodId) { this.foodId = foodId; }
    /** @return alimento associato (puo' essere null se non caricato) */
    public Food getFood() { return food; }
    public void setFood(Food food) {
        this.food = food;
        if (food != null) {
            this.foodId = food.getId();
        }
    }

    @Override
    public String toString() {
        return "RecipeIngredient{id=" + id + ", requiredQuantity=" + requiredQuantity
                + ", mealId=" + mealId + ", foodId=" + foodId + "}";
    }
}

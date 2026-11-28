package indispensabile.model;

/**
 * Voce di una lista della spesa.
 *
 * @invariant quantityToBuy > 0
 */
public class ShoppingListItem {
    private int id;
    private double quantityToBuy = 1.0;
    private boolean bought;
    private int shoppingListId;
    private int foodId;

    public ShoppingListItem() { }

    /**
     * @pre quantityToBuy > 0
     * @post bought == false
     * @throws IllegalArgumentException se quantityToBuy &lt;= 0
     */
    public ShoppingListItem(double quantityToBuy, int shoppingListId, int foodId) {
        setQuantityToBuy(quantityToBuy);
        this.shoppingListId = shoppingListId;
        this.foodId = foodId;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public double getQuantityToBuy() { return quantityToBuy; }

    /** @throws IllegalArgumentException se &lt;= 0 o non finito */
    public void setQuantityToBuy(double quantityToBuy) {
        if (Double.isNaN(quantityToBuy) || Double.isInfinite(quantityToBuy) || quantityToBuy <= 0) {
            throw new IllegalArgumentException("quantityToBuy deve essere > 0");
        }
        this.quantityToBuy = quantityToBuy;
    }

    public boolean isBought() { return bought; }
    public void setBought(boolean bought) { this.bought = bought; }

    /** @post isBought() == true */
    public void markAsBought() { this.bought = true; }

    public int getShoppingListId() { return shoppingListId; }
    public void setShoppingListId(int shoppingListId) { this.shoppingListId = shoppingListId; }
    public int getFoodId() { return foodId; }
    public void setFoodId(int foodId) { this.foodId = foodId; }

    @Override
    public String toString() {
        return "ShoppingListItem{id=" + id + ", quantityToBuy=" + quantityToBuy + ", bought=" + bought
                + ", shoppingListId=" + shoppingListId + ", foodId=" + foodId + "}";
    }
}

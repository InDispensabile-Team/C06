package indispensabile.model;

/**
 * Bilancio economico ("Salva-Euro") di un utente.
 *
 * @invariant totalSpent >= 0
 */
public class Balance {
    private int id;
    private double totalSpent;
    private int userId;

    public Balance() { }

    /**
     * @pre totalSpent >= 0
     * @post getTotalSpent() == totalSpent && getUserId() == userId
     * @throws IllegalArgumentException se totalSpent &lt; 0
     */
    public Balance(double totalSpent, int userId) {
        setTotalSpent(totalSpent);
        this.userId = userId;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public double getTotalSpent() { return totalSpent; }

    /**
     * @pre totalSpent >= 0 e finito
     * @post getTotalSpent() == totalSpent
     * @throws IllegalArgumentException se negativo o non finito
     */
    public void setTotalSpent(double totalSpent) {
        if (Double.isNaN(totalSpent) || Double.isInfinite(totalSpent) || totalSpent < 0) {
            throw new IllegalArgumentException("totalSpent deve essere >= 0");
        }
        this.totalSpent = totalSpent;
    }

    /**
     * @pre amount >= 0 e finito
     * @post getTotalSpent() == old getTotalSpent() + amount
     * @throws IllegalArgumentException se amount &lt; 0 o non finito
     */
    public void addExpense(double amount) {
        if (Double.isNaN(amount) || Double.isInfinite(amount) || amount < 0) {
            throw new IllegalArgumentException("amount deve essere >= 0");
        }
        this.totalSpent += amount;
    }

    public int getUserId() { return userId; }
    public void setUserId(int userId) { this.userId = userId; }

    @Override
    public String toString() {
        return "Balance{id=" + id + ", totalSpent=" + totalSpent + ", userId=" + userId + "}";
    }
}

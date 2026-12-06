package indispensabile.model;

import java.time.LocalDate;

/**
 * Voce di spesa. {@code shoppingListId} e' nullable (RF_GEC_02: spesa manuale).
 *
 * @invariant amount >= 0 && date != null (dopo l'impostazione)
 */
public class ExpenseRecord {
    private int id;
    private LocalDate date;
    private double amount;
    private int balanceId;
    private Integer shoppingListId;

    public ExpenseRecord() { }

    /**
     * @pre date != null, amount >= 0
     * @post campi inizializzati; shoppingListId puo' essere null
     * @throws IllegalArgumentException se date nulla o amount &lt; 0
     */
    public ExpenseRecord(LocalDate date, double amount, int balanceId, Integer shoppingListId) {
        setDate(date);
        setAmount(amount);
        this.balanceId = balanceId;
        this.shoppingListId = shoppingListId;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public LocalDate getDate() { return date; }

    /**
     * @pre date != null
     * @throws IllegalArgumentException se date nulla
     */
    public void setDate(LocalDate date) {
        if (date == null) {
            throw new IllegalArgumentException("date non puo' essere null");
        }
        this.date = date;
    }

    public double getAmount() { return amount; }

    /**
     * @pre amount >= 0 e finito
     * @throws IllegalArgumentException se negativo o non finito
     */
    public void setAmount(double amount) {
        if (Double.isNaN(amount) || Double.isInfinite(amount) || amount < 0) {
            throw new IllegalArgumentException("amount deve essere >= 0");
        }
        this.amount = amount;
    }

    public int getBalanceId() { return balanceId; }
    public void setBalanceId(int balanceId) { this.balanceId = balanceId; }
    /** @return id della lista collegata, o null per spesa manuale */
    public Integer getShoppingListId() { return shoppingListId; }
    public void setShoppingListId(Integer shoppingListId) { this.shoppingListId = shoppingListId; }
    /** @return true se la spesa e' manuale (nessuna lista collegata) */
    public boolean isManual() { return shoppingListId == null; }

    @Override
    public String toString() {
        return "ExpenseRecord{id=" + id + ", date=" + date + ", amount=" + amount
                + ", balanceId=" + balanceId + ", shoppingListId=" + shoppingListId + "}";
    }
}

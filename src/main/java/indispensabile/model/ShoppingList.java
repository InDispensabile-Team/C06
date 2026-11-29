package indispensabile.model;

import indispensabile.model.enums.ShoppingListStatus;
import java.time.LocalDate;

/**
 * Lista della spesa.
 *
 * @invariant totalSpent >= 0 && status != null && creationDate != null (dopo l'impostazione)
 */
public class ShoppingList {
    private int id;
    private LocalDate creationDate;
    private double totalSpent;
    private ShoppingListStatus status = ShoppingListStatus.DRAFT;
    private int userId;

    public ShoppingList() { }

    /**
     * @pre creationDate != null
     * @post status == DRAFT, totalSpent == 0
     * @throws IllegalArgumentException se creationDate null
     */
    public ShoppingList(LocalDate creationDate, int userId) {
        setCreationDate(creationDate);
        this.userId = userId;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public LocalDate getCreationDate() { return creationDate; }

    /** @throws IllegalArgumentException se null */
    public void setCreationDate(LocalDate creationDate) {
        if (creationDate == null) {
            throw new IllegalArgumentException("creationDate non puo' essere null");
        }
        this.creationDate = creationDate;
    }

    public double getTotalSpent() { return totalSpent; }

    /** @throws IllegalArgumentException se negativo o non finito */
    public void setTotalSpent(double totalSpent) {
        if (Double.isNaN(totalSpent) || Double.isInfinite(totalSpent) || totalSpent < 0) {
            throw new IllegalArgumentException("totalSpent deve essere >= 0");
        }
        this.totalSpent = totalSpent;
    }

    public ShoppingListStatus getStatus() { return status; }

    /** @throws IllegalArgumentException se null */
    public void setStatus(ShoppingListStatus status) {
        if (status == null) {
            throw new IllegalArgumentException("status non puo' essere null");
        }
        this.status = status;
    }

    public int getUserId() { return userId; }
    public void setUserId(int userId) { this.userId = userId; }

    @Override
    public String toString() {
        return "ShoppingList{id=" + id + ", creationDate=" + creationDate + ", totalSpent=" + totalSpent
                + ", status=" + status + ", userId=" + userId + "}";
    }
}

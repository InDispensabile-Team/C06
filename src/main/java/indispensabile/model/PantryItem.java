package indispensabile.model;

import java.time.Clock;
import java.time.LocalDate;

/**
 * Elemento della dispensa di un utente.
 *
 * @invariant quantity >= 0
 */
public class PantryItem {
    private int id;
    private double quantity;
    private LocalDate expirationDate;
    private int userId;
    private int foodId;
    private Food food;

    public PantryItem() { }

    /**
     * @pre quantity >= 0, expirationDate != null
     * @post campi inizializzati
     * @throws IllegalArgumentException se un vincolo e' violato
     */
    public PantryItem(double quantity, LocalDate expirationDate, int userId, int foodId) {
        setQuantity(quantity);
        setExpirationDate(expirationDate);
        this.userId = userId;
        this.foodId = foodId;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public double getQuantity() { return quantity; }

    /**
     * @pre quantity >= 0 e finito
     * @post getQuantity() == quantity
     * @throws IllegalArgumentException se negativa o non finita
     */
    public void setQuantity(double quantity) {
        if (Double.isNaN(quantity) || Double.isInfinite(quantity) || quantity < 0) {
            throw new IllegalArgumentException("quantity deve essere >= 0");
        }
        this.quantity = quantity;
    }

    /**
     * Scala la quantita' senza mai scendere sotto zero.
     *
     * @pre amount > 0
     * @post getQuantity() == max(0.0, old getQuantity() - amount)
     * @throws IllegalArgumentException se amount &lt;= 0 o non finito
     */
    public void decreaseQuantity(double amount) {
        if (Double.isNaN(amount) || Double.isInfinite(amount) || amount <= 0) {
            throw new IllegalArgumentException("amount deve essere > 0");
        }
        this.quantity = Math.max(0.0, this.quantity - amount);
    }

    /** @return true se la quantita' e' esaurita (== 0) */
    public boolean isDepleted() { return quantity == 0.0; }

    public LocalDate getExpirationDate() { return expirationDate; }

    /** @throws IllegalArgumentException se null */
    public void setExpirationDate(LocalDate expirationDate) {
        if (expirationDate == null) {
            throw new IllegalArgumentException("expirationDate non puo' essere null");
        }
        this.expirationDate = expirationDate;
    }

    /**
     * RF_GDP_05: scadenza "inferiore o uguale a 24 ore". Poiche' expirationDate e' un DATE,
     * la data di riferimento e' {@code LocalDate.now(clock)} e l'alimento e' in scadenza se
     * {@code expirationDate <= oggi + 1 giorno}. Gli alimenti gia' scaduti
     * (expirationDate &lt; oggi) restituiscono true (la condizione RF e' "&lt;=").
     *
     * @pre clock != null, expirationDate != null
     * @post nessuna modifica di stato
     * @throws IllegalArgumentException se clock null
     * @throws IllegalStateException se expirationDate non impostata
     */
    public boolean isExpiringWithin24Hours(Clock clock) {
        if (clock == null) {
            throw new IllegalArgumentException("clock non puo' essere null");
        }
        if (expirationDate == null) {
            throw new IllegalStateException("expirationDate non impostata");
        }
        return !expirationDate.isAfter(LocalDate.now(clock).plusDays(1));
    }

    /**
     * Equivale a {@code isExpiringWithin24Hours(Clock.systemDefaultZone())}.
     *
     * @pre expirationDate != null
     * @throws IllegalStateException se expirationDate non impostata
     */
    public boolean isExpiringWithin24Hours() {
        return isExpiringWithin24Hours(Clock.systemDefaultZone());
    }

    public int getUserId() { return userId; }
    public void setUserId(int userId) { this.userId = userId; }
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
        return "PantryItem{id=" + id + ", quantity=" + quantity + ", expirationDate=" + expirationDate
                + ", userId=" + userId + ", foodId=" + foodId + "}";
    }
}

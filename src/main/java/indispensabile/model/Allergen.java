package indispensabile.model;

/**
 * Allergene dichiarato da un utente.
 *
 * @invariant name != null && !name.isBlank()
 */
public class Allergen {
    private int id;
    private String name;
    private int userId;

    public Allergen() { }

    /**
     * @pre name non nullo/vuoto
     * @post getName() equals name (trim) && getUserId() == userId
     * @throws IllegalArgumentException se name e' nullo o vuoto
     */
    public Allergen(String name, int userId) {
        setName(name);
        this.userId = userId;
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public String getName() { return name; }

    /**
     * @pre name non nullo/vuoto
     * @post getName() equals name.trim()
     * @throws IllegalArgumentException se name e' nullo o vuoto
     */
    public void setName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Il nome dell'allergene non puo' essere vuoto");
        }
        this.name = name.trim();
    }

    public int getUserId() { return userId; }
    public void setUserId(int userId) { this.userId = userId; }

    @Override
    public String toString() {
        return "Allergen{id=" + id + ", name='" + name + "', userId=" + userId + "}";
    }
}

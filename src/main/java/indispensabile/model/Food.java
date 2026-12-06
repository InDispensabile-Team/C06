package indispensabile.model;

import indispensabile.model.enums.FoodCategory;
import indispensabile.model.enums.UnitType;

/**
 * Alimento del catalogo.
 *
 * @invariant name non vuoto && kcalPerUnit >= 0
 */
public class Food {
    private int id;
    private String name;
    private FoodCategory category;
    private UnitType unitType;
    private double kcalPerUnit;

    public Food() { }

    /**
     * @pre name non vuoto, category/unitType non null, kcalPerUnit >= 0
     * @post campi inizializzati
     * @throws IllegalArgumentException se un vincolo e' violato
     */
    public Food(String name, FoodCategory category, UnitType unitType, double kcalPerUnit) {
        setName(name);
        setCategory(category);
        setUnitType(unitType);
        setKcalPerUnit(kcalPerUnit);
    }

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public String getName() { return name; }

    /**
     * @pre name non nullo/vuoto
     * @throws IllegalArgumentException altrimenti
     */
    public void setName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Il nome dell'alimento non puo' essere vuoto");
        }
        this.name = name.trim();
    }

    public FoodCategory getCategory() { return category; }

    /** @throws IllegalArgumentException se category null */
    public void setCategory(FoodCategory category) {
        if (category == null) {
            throw new IllegalArgumentException("category non puo' essere null");
        }
        this.category = category;
    }

    public UnitType getUnitType() { return unitType; }

    /** @throws IllegalArgumentException se unitType null */
    public void setUnitType(UnitType unitType) {
        if (unitType == null) {
            throw new IllegalArgumentException("unitType non puo' essere null");
        }
        this.unitType = unitType;
    }

    public double getKcalPerUnit() { return kcalPerUnit; }

    /** @throws IllegalArgumentException se negativo o non finito */
    public void setKcalPerUnit(double kcalPerUnit) {
        if (Double.isNaN(kcalPerUnit) || Double.isInfinite(kcalPerUnit) || kcalPerUnit < 0) {
            throw new IllegalArgumentException("kcalPerUnit deve essere >= 0");
        }
        this.kcalPerUnit = kcalPerUnit;
    }

    @Override
    public String toString() {
        return "Food{id=" + id + ", name='" + name + "', category=" + category
                + ", unitType=" + unitType + ", kcalPerUnit=" + kcalPerUnit + "}";
    }
}

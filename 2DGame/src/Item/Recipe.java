package Item;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Satu resep forge. Item ditulis pakai NAMA (sama dengan yang di-resolve SaveManager.getItemByName),
 * jadi output resep otomatis ikut tersimpan. Daftar resep ada di {@link RecipeRegistry}.
 */
public class Recipe {

    public enum Category {
        WEAPONS("Weapons"), ARMOR("Armor"), ACCESSORIES("Accessories");

        public final String label;
        Category(String label) { this.label = label; }
    }

    public final String name;
    public final Category category;
    public final String outputName;
    public final int outputQty;
    public final String description;
    private final Map<String, Integer> ingredients = new LinkedHashMap<>();
    private int coinCost;

    public Recipe(String name, Category category, String outputName, int outputQty, String description) {
        if (outputQty <= 0) throw new IllegalArgumentException("outputQty harus > 0: " + name);
        this.name = name;
        this.category = category;
        this.outputName = outputName;
        this.outputQty = outputQty;
        this.description = description;
    }

    /** Tambah bahan. Bahan yang sama ditulis dua kali = jumlahnya dijumlah. */
    public Recipe need(String itemName, int qty) {
        if (qty <= 0) throw new IllegalArgumentException("qty harus > 0: " + itemName);
        ingredients.merge(itemName, qty, Integer::sum);
        return this;
    }

    /** Biaya Coin (opsional). */
    public Recipe coins(int cost) {
        this.coinCost = Math.max(0, cost);
        return this;
    }

    public Map<String, Integer> ingredients() { return Collections.unmodifiableMap(ingredients); }
    public int coinCost() { return coinCost; }
}

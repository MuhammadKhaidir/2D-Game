package Item;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import Item.Recipe.Category;

/**
 * Daftar semua resep forge. Nambah resep = tambah satu blok add(...) di bawah; UI & crafting gak perlu diubah.
 * Kalau output-nya item BARU: daftarkan item-nya di ItemManager dan SaveManager.getItemByName.
 */
public final class RecipeRegistry {

    private static final List<Recipe> RECIPES = new ArrayList<>();

    static {
        add(new Recipe("Rib Ring", Category.ACCESSORIES, "Rib Ring", 1,
                "A ring bent from crypt ribs. Grants Grave Shelter, a bone shield.")
                .need("Bone", 15).need("Putrid Heart", 3).coins(20));
        add(new Recipe("Fang Necklace", Category.ACCESSORIES, "Fang Necklace", 1,
                "Fangs strung on black cord and quenched in troll blood.")
                .need("Bone", 10).need("Putrid Heart", 8).need("Troll Heart", 3).coins(60));
        add(new Recipe("Spine Bracelet", Category.ACCESSORIES, "Spine Bracelet", 1,
                "Vertebrae bound around a shard of colossal soul.")
                .need("Bone", 40).need("Troll Heart", 5).need("Colossus Soul", 3).coins(200));
        add(new Recipe("Red Skull Amulet", Category.ACCESSORIES, "Red Skull Amulet", 1,
                "Death made manifest. Its wearer is followed by a red skull.")
                .need("Skull", 20).need("Troll Heart", 10).need("Colossus Soul", 8)
                .need("Soul of Skeleton", 1).coins(500));
    }

    private RecipeRegistry() {}

    public static void add(Recipe recipe) { RECIPES.add(recipe); }

    public static List<Recipe> byCategory(Category category) {
        List<Recipe> out = new ArrayList<>();
        for (Recipe r : RECIPES) if (r.category == category) out.add(r);
        return out;
    }

    public static List<Recipe> all() { return Collections.unmodifiableList(RECIPES); }
}

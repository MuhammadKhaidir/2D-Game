package Item;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import Main.SaveManager;

/** Aturan crafting. Atomik: semua biaya kepotong dan hasilnya masuk backpack, atau gak ada yang berubah. */
public final class Forge {

    /** Slot backpack = grid BackpackUI (5 x 10). */
    public static final int BACKPACK_SLOTS = 50;

    public enum Result {
        OK("Forged!"),
        MISSING_MATERIALS("Not enough materials."),
        MISSING_COINS("Not enough coins."),
        BACKPACK_FULL("Your backpack is full."),
        UNKNOWN_ITEM("This recipe is broken.");

        public final String message;
        Result(String message) { this.message = message; }
    }

    private Forge() {}

    public static Item item(String name) {
        return SaveManager.getItemByName(ItemManager.get(), name);
    }

    public static Result check(Recipe r) {
        ItemManager im = ItemManager.get();
        Item out = item(r.outputName);
        if (out == null) return Result.UNKNOWN_ITEM;
        for (Map.Entry<String, Integer> e : r.ingredients().entrySet()) {
            Item in = item(e.getKey());
            if (in == null) return Result.UNKNOWN_ITEM;
            if (im.count(in) < cost(r, in, e.getValue())) return Result.MISSING_MATERIALS;
        }
        if (im.count(im.COIN) < cost(r, im.COIN, 0)) return Result.MISSING_COINS;
        if (!hasRoom(r, out)) return Result.BACKPACK_FULL;
        return Result.OK;
    }

    /** Total item ini yang dipotong resep (Coin bisa datang dari coinCost dan/atau daftar bahan). */
    private static int cost(Recipe r, Item item, int fallback) {
        ItemManager im = ItemManager.get();
        int total = 0;
        for (Map.Entry<String, Integer> e : r.ingredients().entrySet()) {
            Item in = item(e.getKey());
            if (in != null && in.name.equals(item.name)) total += e.getValue();
        }
        if (im.COIN != null && item.name.equals(im.COIN.name)) total += r.coinCost();
        return total > 0 ? total : fallback;
    }

    /** Muat gak hasilnya, dihitung setelah stack bahan yang habis dibuang. */
    private static boolean hasRoom(Recipe r, Item out) {
        int slots = 0;
        boolean stacks = false;
        for (ItemStack s : ItemManager.inventory) {
            if (s == null || s.item == null) continue;
            if (s.amount - cost(r, s.item, 0) <= 0) continue;
            slots++;
            if (s.isSame(out) && s.amount + r.outputQty <= out.maxStack) stacks = true;
        }
        if (stacks) return true;
        // item yang sudah ada tapi stack-nya penuh: ItemManager.add gak bikin stack kedua
        for (ItemStack s : ItemManager.inventory) if (s != null && s.isSame(out) && s.amount - cost(r, s.item, 0) > 0) return false;
        return r.outputQty <= out.maxStack && slots < BACKPACK_SLOTS;
    }

    public static Result craft(Recipe r) {
        Result result = check(r);
        if (result != Result.OK) return result;

        ItemManager im = ItemManager.get();
        // cadangan buat rollback
        List<ItemStack> before = new ArrayList<>(ItemManager.inventory);
        int[] amounts = new int[before.size()];
        for (int i = 0; i < amounts.length; i++) amounts[i] = before.get(i) == null ? 0 : before.get(i).amount;

        boolean done = false;
        try {
            for (Map.Entry<String, Integer> e : r.ingredients().entrySet()) {
                if (!im.remove(item(e.getKey()), e.getValue())) return Result.MISSING_MATERIALS;
            }
            if (!im.remove(im.COIN, r.coinCost())) return Result.MISSING_COINS;
            im.add(item(r.outputName), r.outputQty);
            done = true;
            return Result.OK;
        } finally {
            if (!done) {
                ItemManager.inventory.clear();
                for (int i = 0; i < amounts.length; i++) {
                    if (before.get(i) != null) before.get(i).amount = amounts[i];
                    ItemManager.inventory.add(before.get(i));
                }
            }
        }
    }
}

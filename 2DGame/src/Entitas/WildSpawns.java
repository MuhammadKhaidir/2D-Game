package Entitas;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

import Main.GamePanel;

/**
 * Goblin & Troll "stand by" di titik tetap seluruh dunia (tiap petak area punya titik acak yang selalu sama).
 * Biar ringan, yang dihidupkan cuma titik di petak sekitar player, dan itu sudah siap jauh di luar layar.
 */
public class WildSpawns {
    private static final int SAFE_TILES = 20;   // sekitar rumah utama dikosongin

    /** Satu jenis musuh: ukuran petak, jangkauan petak aktif, peluang & jumlah per petak, jeda muncul lagi. */
    private static final class Kind {
        final int id, cell, ring, min, max, respawnTicks;
        final double chance;
        final Entity[] pool;
        final Map<String, Entity> used = new HashMap<>();
        final Map<String, Long> cooldown = new HashMap<>();
        Kind(int id, int cell, int ring, double chance, int min, int max, int respawnTicks, Entity[] pool) {
            this.id = id; this.cell = cell; this.ring = ring; this.chance = chance;
            this.min = min; this.max = max; this.respawnTicks = respawnTicks; this.pool = pool;
        }
    }

    private final GamePanel gp;
    private final Kind goblins, trolls, giants;
    private long now;

    public WildSpawns(GamePanel gp, Entity[] goblinPool, Entity[] trollPool, Entity[] giantPool) {
        this.gp = gp;
        // ---- kepadatan diatur di sini: petak 40 tile, 80% ada kelompok isi 3-5 goblin
        goblins = new Kind(1, 40, 2, 0.8, 3, 5, 3 * 60 * 40, goblinPool);
        // satu troll per area 60 tile
        trolls = new Kind(2, 60, 1, 1.0, 1, 1, 5 * 60 * 40, trollPool);
        // Giant Skeleton: 60% area 50 tile ada satu, muncul lagi 4 menit setelah mati
        giants = new Kind(3, 50, 1, 0.6, 1, 1, 4 * 60 * 40, giantPool);
    }

    public void tick() {
        if (now++ % 20 != 0) return;           // cek 2x per detik sudah cukup
        update(goblins);
        update(trolls);
        update(giants);
    }

    private void update(Kind k) {
        int pc = Math.floorDiv(gp.player.x / gp.tileSize, k.cell), pr = Math.floorDiv(gp.player.y / gp.tileSize, k.cell);
        for (java.util.Iterator<Map.Entry<String, Entity>> it = k.used.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<String, Entity> en = it.next();
            Entity e = en.getValue();
            if (gone(e)) {                                       // mati: titiknya kosong dulu
                k.cooldown.put(en.getKey(), now + k.respawnTicks);
                it.remove();
                continue;
            }
            String[] p = en.getKey().split(",");
            int dist = Math.max(Math.abs(Integer.parseInt(p[0]) - pc), Math.abs(Integer.parseInt(p[1]) - pr));
            if (dist > k.ring + 1) {                             // petaknya sudah jauh: simpan lagi
                leave(e);
                it.remove();
            }
        }
        for (int cx = pc - k.ring; cx <= pc + k.ring; cx++)
            for (int cy = pr - k.ring; cy <= pr + k.ring; cy++) fill(k, cx, cy);
    }

    private void fill(Kind k, int cx, int cy) {
        Random r = new Random(cx * 73856093L ^ cy * 19349663L ^ k.id * 83492791L);
        if (r.nextDouble() >= k.chance) return;
        int count = k.min + r.nextInt(k.max - k.min + 1);
        int campC = cx * k.cell + 5 + r.nextInt(k.cell - 10), campR = cy * k.cell + 5 + r.nextInt(k.cell - 10);
        for (int i = 0; i < count; i++) {
            long seed = r.nextLong();
            String key = cx + "," + cy + "," + i;
            if (k.used.containsKey(key) || k.cooldown.getOrDefault(key, 0L) > now) continue;
            Random spot = new Random(seed);
            for (int attempt = 0; attempt < 6; attempt++) {
                int c = campC + spot.nextInt(9) - 4, row = campR + spot.nextInt(9) - 4;
                Entity free = free(k);
                if (free == null) return;
                if (place(k, free, c, row)) {
                    k.used.put(key, free);
                    break;
                }
            }
        }
    }

    private Entity free(Kind k) {
        for (Entity e : k.pool) if (!k.used.containsValue(e) && gone(e)) return e;
        return null;
    }

    private boolean place(Kind k, Entity e, int c, int r) {
        int ts = gp.tileSize;
        if (c < 1 || r < 1 || c >= bahan.WorldGen.WORLD_COLS - 1 || r >= bahan.WorldGen.WORLD_ROWS - 1) return false;
        if (Math.hypot(c * ts - MonsterLevel.HOME_X, r * ts - MonsterLevel.HOME_Y) < SAFE_TILES * ts) return false;
        if (Math.hypot(c * ts - gp.player.x, r * ts - gp.player.y) < Math.max(900, gp.screenWidth * 0.75)) return false;
        boolean ok = k.id == 1 ? gp.tileM.gen.isPlains(c, r)
                : c < bahan.WorldGen.LAND_COLS && gp.tileM.gen.isLand(c, r) && !bahan.RoyalCastle.inGrounds(c, r) && gp.tileM.gen.curse(c + 0.5f, r + 0.5f) <= bahan.WorldGen.CURSE_OWN;
        if (!ok) return false;
        int x = c * ts + ts / 2 - e.solidAreaDefaultX - 16, y = r * ts + ts / 2 - e.solidAreaDefaultY - 16;
        if (e instanceof Goblin) return ((Goblin) e).standby(c * ts, r * ts);
        return ((ZombieJuggernaut) e).standby(x, y);
    }

    private static boolean gone(Entity e) {
        return e instanceof Goblin ? ((Goblin) e).isGone() : ((ZombieJuggernaut) e).isGone();
    }

    private static void leave(Entity e) {
        if (e instanceof Goblin) ((Goblin) e).leave();
        else ((ZombieJuggernaut) e).leave();
    }
}

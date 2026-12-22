package Main;

import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Daftar collision dunia + indeks petak. near(box) cuma balikin kotak di sekitar box,
 * jadi cek tabrakan tidak perlu menyisir belasan ribu kotak. Indeks dibangun ulang
 * sendiri kalau isi daftar berubah (add / remove). Jangan ubah x/y kotak yang sudah masuk.
 */
public class CollisionList extends ArrayList<Rectangle> {

    private static final int CELL = 256;
    private static final List<Rectangle> NONE = new ArrayList<>();

    private final Map<Long, List<Rectangle>> grid = new HashMap<>();
    private int built = -1;

    public List<Rectangle> near(Rectangle box) {
        if (built != modCount) rebuild();
        int x0 = Math.floorDiv(box.x, CELL), x1 = Math.floorDiv(box.x + Math.max(0, box.width - 1), CELL);
        int y0 = Math.floorDiv(box.y, CELL), y1 = Math.floorDiv(box.y + Math.max(0, box.height - 1), CELL);
        if (x0 == x1 && y0 == y1) return grid.getOrDefault(key(x0, y0), NONE);
        List<Rectangle> out = new ArrayList<>();   // bisa dobel, tidak masalah untuk cek tabrakan
        for (int y = y0; y <= y1; y++)
            for (int x = x0; x <= x1; x++) out.addAll(grid.getOrDefault(key(x, y), NONE));
        return out;
    }

    private void rebuild() {
        grid.clear();
        for (Rectangle r : this) {
            if (r.width <= 0 || r.height <= 0) continue;
            for (int y = Math.floorDiv(r.y, CELL); y <= Math.floorDiv(r.y + r.height - 1, CELL); y++)
                for (int x = Math.floorDiv(r.x, CELL); x <= Math.floorDiv(r.x + r.width - 1, CELL); x++)
                    grid.computeIfAbsent(key(x, y), k -> new ArrayList<>()).add(r);
        }
        built = modCount;
    }

    private static long key(int x, int y) {
        return ((long) x << 32) | (y & 0xFFFFFFFFL);
    }
}

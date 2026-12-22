package Entitas;

/**
 * Pulih HP pelan buat pahlawan: setelah tenang beberapa detik (nggak kena damage), HP naik sedikit tiap detik sampai penuh.
 * Kena damage lagi = hitungan tenang mulai dari awal. Satu objek per pahlawan, dipanggil tiap tick dari update() dia.
 */
final class HeroRegen {

    private static final int CALM_TICKS = 240;       // 6 detik (40 tick = 1 detik) tanpa kena damage
    private static final int STEP_TICKS = 40;        // lalu tiap 1 detik
    private static final double PERCENT = 0.005;     // +0,5% HP maks tiap langkah: dari hampir kosong sampai penuh sekitar 3 menit

    private int calm, step, last = -1;

    void update(Entity e) {
        if (e.isDead || e.life <= 0) { calm = 0; step = 0; last = -1; return; }
        if (last >= 0 && e.life < last) { calm = 0; step = 0; }      // kena damage
        if (e.life < e.maxLife) {
            if (calm < CALM_TICKS) calm++;
            else if (++step >= STEP_TICKS) {
                step = 0;
                e.life = Math.min(e.maxLife, e.life + Math.max(1, (int) Math.round(e.maxLife * PERCENT)));
            }
        } else {
            calm = 0;
            step = 0;
        }
        last = e.life;
    }
}

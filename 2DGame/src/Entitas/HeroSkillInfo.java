package Entitas;

/**
 * Keterangan satu skill pahlawan buat halaman PAHLAWAN di backpack. Dibuat oleh skillInfos() di tiap class hero dari
 * konstanta yang sama dengan yang dipakai waktu bertarung, jadi kalau damage diubah, teksnya ikut berubah.
 */
public final class HeroSkillInfo {

    public final String name, damage, area, cooldown, effect;
    /** Nama file animasi di /Aset/HeroPreview/ (tanpa .gif), direkam oleh tools/HeroPreviewRecorder. */
    public final String gif;

    HeroSkillInfo(String gif, String name, String damage, String area, String cooldown, String effect) {
        this.gif = gif;
        this.name = name;
        this.damage = damage;
        this.area = area;
        this.cooldown = cooldown;
        this.effect = effect;
    }

    /** Angka gaya Indonesia: 10500 -> "10.500", 2.5 -> "2,5". */
    static String num(double v) {
        java.text.DecimalFormat f = new java.text.DecimalFormat("#,##0.#",
                java.text.DecimalFormatSymbols.getInstance(java.util.Locale.forLanguageTag("id-ID")));
        return f.format(v);
    }

    /** Tick game (40 = 1 detik) -> "8 dtk". */
    static String sec(int ticks) { return num(ticks / 40.0) + " dtk"; }
}

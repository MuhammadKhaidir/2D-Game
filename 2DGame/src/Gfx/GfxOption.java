package Gfx;

import Main.GameSettings;

/** Daftar efek grafik. Efek baru: tambah satu baris di sini, centangnya muncul sendiri di tab GRAPHICS. */
public enum GfxOption {
    //    key          label                        berat  preset minimal
    FOG       ("photonFog",  "Photon: atmospheric fog",  false, 9),
    MOODY     ("photonTone", "Photon: moody green tone", false, 9),
    VIGNETTE  ("vignette",   "Vignette",                 false, 1),
    SUN_RAYS  ("sunRays",    "Sun rays (dawn / dusk)",   false, 2),
    BLOOM     ("bloom",      "Bloom",                    true,  3),
    REFLECTION("reflection", "Water reflections",        true,  3),
    BLUR      ("blur",       "Depth blur",               true,  3);

    public final String label;
    public final boolean heavy;
    private final String key;
    private final int preset;
    private Boolean value;   // cache: dibaca tiap frame

    GfxOption(String key, String label, boolean heavy, int preset) {
        this.key = "gfx." + key;
        this.label = label;
        this.heavy = heavy;
        this.preset = preset;
    }

    public boolean on(int quality) {
        if (value == null) value = GameSettings.loadBoolean(key, quality >= preset);
        return value;
    }

    public void set(boolean v) {
        value = v;
        GameSettings.saveBoolean(key, v);
    }

    public static void applyPreset(int quality) {
        for (GfxOption o : values()) if (o.preset <= 3) o.set(quality >= o.preset);   // 9 = pilihan sendiri, preset tidak mengubahnya
    }
}

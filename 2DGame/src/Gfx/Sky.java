package Gfx;

/** Warna cahaya lingkungan, arah matahari / bulan, dan "seberapa malam" berdasarkan jam game. */
final class Sky {

    float r = 1, g = 1, b = 1;   // cahaya lingkungan (1 = warna asli)
    float night = 0;             // 0 siang .. 1 gelap (menentukan kekuatan lampu)
    float sun = 1;               // 0..1 porsi matahari (sisanya bulan)
    float golden = 0;            // fajar / senja: sinar miring
    float shadowKx = 0.3f;       // arah bayangan: geser X per 1 piksel tinggi benda
    float shadowKy = 0.34f;      // positif = bayangan jatuh ke depan (arah bawah layar)
    float shadowAlpha = 0.4f;

    // jam, r, g, b
    private static final float[][] KEYS = {
        { 0.0f, 0.28f, 0.35f, 0.60f},
        { 4.5f, 0.29f, 0.36f, 0.61f},
        { 6.0f, 0.82f, 0.66f, 0.68f},
        { 7.5f, 1.08f, 0.95f, 0.80f},
        {10.0f, 1.08f, 1.05f, 0.99f},
        {14.0f, 1.10f, 1.05f, 0.96f},
        {16.5f, 1.16f, 0.93f, 0.70f},
        {17.8f, 0.98f, 0.64f, 0.54f},
        {19.0f, 0.46f, 0.40f, 0.64f},
        {21.0f, 0.31f, 0.37f, 0.62f},
        {24.0f, 0.28f, 0.35f, 0.60f},
    };

    void set(float hour) {
        float t = ((hour % 24f) + 24f) % 24f;
        int i = 0;
        while (i < KEYS.length - 2 && t > KEYS[i + 1][0]) i++;
        float[] p = KEYS[i], q = KEYS[i + 1];
        float k = smooth((t - p[0]) / (q[0] - p[0]));
        r = p[1] + (q[1] - p[1]) * k;
        g = p[2] + (q[2] - p[2]) * k;
        b = p[3] + (q[3] - p[3]) * k;

        sun = smooth((t - 5.2f) / 1.6f) * (1f - smooth((t - 17.4f) / 1.6f));
        night = clamp01((0.92f - (r * 0.3f + g * 0.55f + b * 0.15f)) / 0.55f);
        golden = Math.max(bump(t, 7.0f, 1.8f), bump(t, 17.0f, 1.9f));

        float day = clamp01((t - 6f) / 12f);
        float sunKx = -1.15f + 2.3f * day;            // pagi ke barat, sore ke timur
        float moonKx = 0.6f;
        shadowKx = moonKx + (sunKx - moonKx) * sun;
        shadowKy = 0.30f + 0.14f * Math.abs(2f * day - 1f) * sun;
        shadowAlpha = 0.24f + 0.22f * sun;
    }

    void indoor(float cr, float cg, float cb, float darkness) {
        r = cr; g = cg; b = cb;
        night = darkness;
        sun = 0; golden = 0;
        shadowKx = 0.35f; shadowKy = 0.28f; shadowAlpha = 0.26f;
    }

    private static float bump(float t, float center, float width) {
        float d = Math.abs(t - center) / width;
        return d >= 1 ? 0 : smooth(1 - d);
    }

    static float clamp01(float v) { return v < 0 ? 0 : (v > 1 ? 1 : v); }

    static float smooth(float v) {
        v = clamp01(v);
        return v * v * (3 - 2 * v);
    }
}

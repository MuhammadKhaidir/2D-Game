package SFX;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * Musik latar yang disintesis lewat kode (tanpa file wav), jadi patch tetap berupa teks dan tidak menambah ukuran repo.
 * Tiap lagu dirender sekali ke PCM 16-bit stereo yang bisa di-loop mulus oleh {@link MusicManager}: semua ekor suara
 * (gema, pad) "melingkar" ke awal lagu, jadi tidak ada klik atau jeda di sambungan loop.
 *
 *  - {@link #DESERT}: biome gurun, tangga nada Phrygian dominan (D), oud + seruling ney + gendang darbuka, 92 BPM
 *  - {@link #CURSED}: biome terkutuk, drone dissonan, detak jantung rendah, lonceng jarang, angin, 60 BPM
 *  - {@link #TEMPLE}: interior kuil gurun, harpa arpeggio + pad lebar + gema gua, 72 BPM
 *
 * Dataran, laut, dan es tetap memakai lagu wav yang sudah ada.
 * Id lagu diawali {@link #PREFIX}; {@link MusicManager#play(String)} mengenalinya dan memutar lagu hasil sintesis.
 */
public final class BiomeMusic {

    private BiomeMusic() {}

    public static final String PREFIX = "gen:";
    public static final String DESERT = PREFIX + "desert";
    public static final String CURSED = PREFIX + "cursed";
    public static final String TEMPLE = PREFIX + "temple";

    public static final int RATE = 32000;

    private static final Map<String, byte[]> cache = new HashMap<>();
    private static boolean warming = false;

    /** Render semua lagu di thread latar (dipanggil sekali waktu game mulai), supaya pergantian area tidak tersendat. */
    public static synchronized void preload() {
        if (warming) return;
        warming = true;
        Thread t = new Thread(() -> {
            try {
                get(DESERT);
                get(CURSED);
                get(TEMPLE);
            } catch (Throwable e) {
                e.printStackTrace();
            }
        }, "biome-music-render");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    /** PCM stereo 16-bit little-endian, {@link #RATE} Hz. Kalau belum selesai dirender, ditunggu / dirender sekarang. */
    public static synchronized byte[] get(String id) {
        byte[] b = cache.get(id);
        if (b == null) {
            if (DESERT.equals(id)) b = desert();
            else if (CURSED.equals(id)) b = cursed();
            else if (TEMPLE.equals(id)) b = temple();
            else return null;
            cache.put(id, b);
        }
        return b;
    }

    // ================================================================== komposisi

    private static final double[] PHRYGIAN_DOM = {0, 1, 4, 5, 7, 8, 10};

    /** Gurun: D phrygian dominan, 16 birama 4/4, 92 BPM (sekitar 42 detik). */
    private static byte[] desert() {
        final double beat = 60.0 / 92.0, eighth = beat / 2, bar = beat * 4;
        Mix m = new Mix(16 * bar);
        Random rnd = new Random(11);

        // pad: D (+ A) dan Eb (+ Bb) di birama 9-12
        int[] roots = {38, 38, 39, 38};
        for (int s = 0; s < 4; s++) {
            m.add(s * 4 * bar, pad(freq(roots[s]), 4 * bar, 1.3, 1.8), 0.20f, -0.25f);
            m.add(s * 4 * bar, pad(freq(roots[s] + 7), 4 * bar, 1.6, 1.8), 0.13f, 0.25f);
        }

        // ritme darbuka (maqsum): D . T T D . T .
        float[] doum = doum(0.45, 52, 120, 26, 7), tek = noiseHit(0.10, 55, 0.0f), tak = noiseHit(0.07, 90, 0.4f);
        float[] zill = zill(0.35);
        for (int b = 0; b < 16; b++) {
            boolean fill = b % 4 == 3;
            int[] d = fill ? new int[] {0, 4, 6} : new int[] {0, 4};
            int[] t = fill ? new int[] {2, 3, 5, 7} : new int[] {2, 3, 6};
            for (int i : d) m.add(b * bar + i * eighth, doum, 0.60f, 0f);
            for (int i : t) m.add(b * bar + i * eighth + (i % 2 == 0 ? 0 : 0.004), (i % 3 == 0) ? tak : tek, 0.30f, i % 2 == 0 ? -0.2f : 0.2f);
            if (b >= 8) { m.add(b * bar + 1 * eighth, zill, 0.07f, 0.5f); m.add(b * bar + 5 * eighth, zill, 0.07f, -0.5f); }
        }

        // bass (oud rendah)
        for (int b = 0; b < 16; b++) {
            int root = roots[b / 4] - 12 + 24;           // D2 / Eb2 naik satu oktaf ke register oud bass
            m.add(b * bar, pluck(freq(root), 1.6, 0.55, 1.2), 0.34f, -0.05f);
            m.add(b * bar + 3 * eighth, pluck(freq(root), 1.0, 0.5, 1.3), 0.20f, -0.05f);
            m.add(b * bar + 6 * eighth, pluck(freq(root + 7), 1.0, 0.5, 1.3), 0.20f, -0.05f);
        }

        // melodi (midi, lama dalam hitungan 1/8); 0 = diam. Dua frasa 4 birama, diulang dengan variasi.
        int[][] phrase = {
            // birama 1-4 (frasa A)
            {69, 2}, {70, 1}, {69, 1}, {67, 2}, {66, 2},
            {63, 2}, {66, 2}, {67, 1}, {66, 1}, {63, 2},
            {62, 3}, {63, 1}, {66, 2}, {67, 2},
            {66, 1}, {63, 1}, {62, 6},
            // birama 5-8 (frasa B, lebih tinggi)
            {74, 2}, {72, 1}, {70, 1}, {69, 2}, {70, 2},
            {72, 2}, {70, 1}, {69, 1}, {67, 2}, {66, 2},
            {67, 1}, {69, 1}, {70, 2}, {69, 2}, {67, 1}, {66, 1},
            {63, 2}, {66, 2}, {62, 4},
        };
        for (int pass = 0; pass < 2; pass++) {
            double t0 = pass * 8 * bar;
            double pos = 0;
            for (int[] n : phrase) {
                double at = t0 + pos * eighth;
                if (n[0] > 0) {
                    double dur = Math.min(2.4, n[1] * eighth * 1.7 + 0.5);
                    if (pass == 1 && n[1] >= 2) m.add(at - 0.22 * eighth, pluck(freq(n[0] + 1), 0.4, 0.6, 2.2), 0.15f, -0.1f);   // hiasan
                    m.add(at, pluck(freq(n[0]), dur, 0.64, 1.0), pass == 0 ? 0.46f : 0.38f, -0.12f);
                    if (pass == 1) m.add(at, reed(freq(n[0] + 12), Math.max(0.3, n[1] * eighth * 1.05), rnd), 0.20f, 0.28f);
                }
                pos += n[1];
            }
        }

        m.reverb(0.72f, 0.26f, new int[] {1411, 1693, 1993, 2287}, new int[] {1471, 1777, 2063, 2371});
        return m.toPcm();
    }

    /** Terkutuk: drone dissonan, detak jantung, lonceng jarang, 12 birama, 60 BPM (48 detik). */
    private static byte[] cursed() {
        final double beat = 1.0, bar = 4.0;
        Mix m = new Mix(12 * bar);
        Random rnd = new Random(23);

        // drone: D2 + Eb2 (sekon kecil, berdenyut pelan) + sub D1
        m.add(0, drone(freq(38), 12 * bar, 0.11), 0.26f, -0.3f);
        m.add(0, drone(freq(39) * 1.003, 12 * bar, 0.07), 0.22f, 0.3f);
        m.add(0, drone(freq(26), 12 * bar, 0.05), 0.30f, 0f);

        // swell akor: D dim, Ebm, C dim (tiap 4 birama), bangkit lambat lalu padam
        int[][] chords = { {50, 53, 56}, {51, 54, 58}, {48, 51, 54} };
        for (int s = 0; s < 3; s++) {
            for (int k = 0; k < chords[s].length; k++) {
                m.add(s * 4 * bar, pad(freq(chords[s][k]), 4 * bar - 2.2, 2.4, 2.4), 0.11f, (k - 1) * 0.5f);
            }
        }

        // detak jantung (lub-dub) tiap 2 ketukan
        float[] lub = doum(0.38, 42, 60, 30, 10), dub = doum(0.30, 48, 50, 32, 12);
        for (int i = 0; i < 24; i++) {
            m.add(i * 2 * beat, lub, 0.50f, 0f);
            m.add(i * 2 * beat + 0.30, dub, 0.34f, 0f);
        }

        // lonceng (waktu dalam ketukan sejak awal, midi, ayunan panning): nada jarang dan dissonan
        double[][] bells = {
            {1.0, 69, -0.5}, {5.5, 70, 0.4}, {9.0, 64, -0.3}, {13.5, 69, 0.5},
            {17.0, 66, 0.2}, {21.5, 67, -0.4}, {25.0, 72, 0.3}, {29.5, 70, -0.5},
            {33.0, 63, 0.4}, {37.5, 69, -0.2}, {41.0, 75, 0.5}, {45.0, 70, -0.1},
        };
        for (double[] b : bells) m.add(b[0] * beat, bell(freq((int) b[1]), 3.4, 3.0), 0.20f, (float) b[2]);
        // nada rendah yang menggantung (seperti paduan suara sunyi)
        double[][] lows = { {4.0, 50, 7.0}, {16.0, 51, 7.0}, {28.0, 48, 7.0}, {40.0, 49, 7.5} };
        for (double[] l : lows) m.add(l[0], reed(freq((int) l[1]), l[2], rnd), 0.13f, 0f);

        // angin
        m.add(0, wind(12 * bar, 5, 0.9f), 0.35f, -0.8f);
        m.add(0, wind(12 * bar, 6, 1.1f), 0.35f, 0.8f);

        m.reverb(0.82f, 0.36f, new int[] {1553, 1949, 2243, 2579}, new int[] {1607, 2011, 2309, 2663});
        return m.toPcm();
    }

    /** Interior kuil: pad lebar, arpeggio harpa, gema gua, 16 birama, 72 BPM (sekitar 53 detik). */
    private static byte[] temple() {
        final double beat = 60.0 / 72.0, eighth = beat / 2, bar = beat * 4;
        Mix m = new Mix(16 * bar);
        Random rnd = new Random(37);

        // akor per 4 birama: D, Bb, Eb, D  -> {akar, terts, kuint, oktaf} untuk arpeggio, pad memakai akar + kuint
        int[][] chords = {
            {62, 66, 69, 74}, {58, 62, 65, 70}, {63, 67, 70, 75}, {62, 66, 69, 74},
        };
        for (int s = 0; s < 4; s++) {
            int[] c = chords[s];
            m.add(s * 4 * bar, pad(freq(c[0] - 12), 4 * bar, 1.8, 2.2), 0.24f, -0.3f);
            m.add(s * 4 * bar, pad(freq(c[2] - 12), 4 * bar, 2.0, 2.2), 0.16f, 0.3f);
        }

        // arpeggio harpa: akar, terts, kuint, oktaf, kuint, terts, kuint, terts (delapanan)
        int[] order = {0, 1, 2, 3, 2, 1, 2, 1};
        for (int b = 0; b < 16; b++) {
            int[] c = chords[b / 4];
            for (int i = 0; i < 8; i++) {
                boolean accent = i == 0;
                float pan = (float) Math.sin((b * 8 + i) * 0.45) * 0.55f;
                m.add(b * bar + i * eighth, pluck(freq(c[order[i]]), 2.4, 0.50, 0.75), accent ? 0.30f : 0.20f, pan);
            }
        }

        // bass lembut + gendang bingkai pelan
        float[] frame = doum(0.55, 60, 70, 20, 5), rim = noiseHit(0.08, 70, 0.3f);
        for (int b = 0; b < 16; b++) {
            m.add(b * bar, pluck(freq(chords[b / 4][0] - 24), 2.6, 0.45, 0.9), 0.32f, 0f);
            m.add(b * bar, frame, 0.30f, 0f);
            if (b % 2 == 1) m.add(b * bar + 3.5 * beat, rim, 0.12f, 0.2f);
        }

        // melodi ney yang lambat, hanya di paruh kedua tiap 8 birama (birama 5-8 dan 13-16)
        double[][] mel = {
            // {mulai (ketukan di dalam 4 birama), midi, lama (ketukan)}
            {0, 69, 2.5}, {3, 70, 1}, {4, 69, 2}, {6, 66, 2}, {8, 67, 3}, {11, 66, 1}, {12, 63, 3.5},
        };
        int[] startBars = {4, 12};
        for (int sb : startBars) {
            for (double[] n : mel) m.add(sb * bar + n[0] * beat, reed(freq((int) n[1]), n[2] * beat, rnd), 0.26f, 0.15f);
        }

        m.reverb(0.86f, 0.40f, new int[] {1637, 2003, 2339, 2711}, new int[] {1699, 2069, 2399, 2777});
        return m.toPcm();
    }

    // ================================================================== mixer

    private static final class Mix {
        final int n;
        final float[] l, r;

        Mix(double seconds) {
            n = (int) Math.round(seconds * RATE);
            l = new float[n];
            r = new float[n];
        }

        /** Campur suara mono mulai detik `at`; kalau lewat akhir lagu, sisanya melingkar ke awal (loop mulus). pan -1..1. */
        void add(double at, float[] x, float gain, float pan) {
            int s0 = (int) Math.round(at * RATE) % n;
            if (s0 < 0) s0 += n;
            double ang = (pan + 1.0) * Math.PI / 4.0;
            float gl = gain * (float) Math.cos(ang), gr = gain * (float) Math.sin(ang);
            int k = s0;
            for (int i = 0; i < x.length; i++) {
                l[k] += x[i] * gl;
                r[k] += x[i] * gr;
                if (++k == n) k = 0;
            }
        }

        /** Gema ala reverb (beberapa comb filter melingkar) dengan jeda berbeda di kiri dan kanan agar lebar. */
        void reverb(float feedback, float wet, int[] delaysL, int[] delaysR) {
            float[] wl = combs(l, delaysL, feedback), wr = combs(r, delaysR, feedback);
            for (int i = 0; i < n; i++) {
                float a = l[i], b = r[i];
                l[i] = a + wet * (wl[i] - a) + 0.35f * wet * (wr[i] - b);
                r[i] = b + wet * (wr[i] - b) + 0.35f * wet * (wl[i] - a);
            }
        }

        private float[] combs(float[] x, int[] delays, float g) {
            float[] sum = new float[n];
            for (int d : delays) {
                float[] z = x.clone();
                for (int pass = 0; pass < 4; pass++) {           // beberapa putaran supaya ekor dari ujung ikut masuk ke awal
                    for (int i = 0; i < n; i++) {
                        int j = i - d;
                        if (j < 0) j += n;
                        z[i] = x[i] + g * z[j];
                    }
                }
                float k = 1f / (delays.length * (1f + g));
                for (int i = 0; i < n; i++) sum[i] += z[i] * k;
            }
            return sum;
        }

        byte[] toPcm() {
            float peak = 1e-6f;
            for (int i = 0; i < n; i++) peak = Math.max(peak, Math.max(Math.abs(l[i]), Math.abs(r[i])));
            float g = 0.86f / peak;
            byte[] out = new byte[n * 4];
            for (int i = 0; i < n; i++) {
                put(out, i * 4, softClip(l[i] * g));
                put(out, i * 4 + 2, softClip(r[i] * g));
            }
            return out;
        }

        private static float softClip(float v) {
            return (float) Math.tanh(v * 1.1) / 1.1f;
        }

        private static void put(byte[] b, int at, float v) {
            int s = Math.round(Math.max(-1f, Math.min(1f, v)) * 32767f);
            b[at] = (byte) (s & 0xFF);
            b[at + 1] = (byte) ((s >> 8) & 0xFF);
        }
    }

    // ================================================================== instrumen

    private static double freq(int midi) {
        return 440.0 * Math.pow(2.0, (midi - 69) / 12.0);
    }

    /** Petikan senar (oud / harpa): jumlah harmonik yang meluruh, harmonik atas lebih cepat hilang. bright 0..1, ring = kecepatan luruh. */
    private static float[] pluck(double f, double dur, double bright, double ring) {
        int len = (int) (dur * RATE);
        float[] out = new float[len];
        for (int h = 1; h <= 8; h++) {
            double fh = f * h * (1 + 0.0004 * h * h);
            if (fh > 9000) break;
            double a = Math.pow(bright, h - 1) / h;
            double dec = Math.exp(-(1.6 + 1.9 * h) * ring / RATE);
            double w = 2 * Math.PI * fh / RATE, c = Math.cos(w), s = Math.sin(w);
            double sn = 0, cs = 1, env = a;
            for (int i = 0; i < len; i++) {
                out[i] += (float) (sn * env);
                double ns = sn * c + cs * s;
                cs = cs * c - sn * s;
                sn = ns;
                env *= dec;
            }
        }
        fade(out, (int) (0.003 * RATE), (int) (0.03 * RATE));
        return out;
    }

    /** Pad lembut: dua suara agak sumbang (chorus) dengan harmonik 1-4, naik dan turun pelan. */
    private static float[] pad(double f, double dur, double atk, double rel) {
        int len = (int) ((dur + rel) * RATE);
        float[] out = new float[len];
        double[] amps = {1.0, 0.42, 0.26, 0.12};
        double[] detune = {1.0, 1.0035};
        for (double dt : detune) {
            for (int h = 0; h < amps.length; h++) {
                double w = 2 * Math.PI * f * dt * (h + 1) / RATE;
                if (f * (h + 1) > 9000) break;
                double c = Math.cos(w), s = Math.sin(w), sn = 0, cs = 1;
                for (int i = 0; i < len; i++) {
                    out[i] += (float) (sn * amps[h] * 0.5);
                    double ns = sn * c + cs * s;
                    cs = cs * c - sn * s;
                    sn = ns;
                }
            }
        }
        for (int i = 0; i < len; i++) {
            double t = (double) i / RATE;
            double e = Math.min(1.0, t / atk);
            if (t > dur) e *= Math.max(0.0, 1.0 - (t - dur) / rel);
            out[i] *= (float) (e * e * (3 - 2 * e));
        }
        return out;
    }

    /** Seruling ney: harmonik 1-3 dengan vibrato halus dan sedikit desah napas. */
    private static float[] reed(double f, double dur, Random rnd) {
        double atk = Math.min(0.09, dur * 0.4), rel = Math.min(0.25, dur * 0.5);
        int len = (int) ((dur + rel) * RATE);
        float[] out = new float[len];
        double ph = 0, breath = 0, vibPh = rnd.nextDouble() * 6;
        for (int i = 0; i < len; i++) {
            double t = (double) i / RATE;
            double vib = 1 + 0.005 * Math.min(1.0, t / 0.4) * Math.sin(2 * Math.PI * 5.2 * t + vibPh);
            ph += 2 * Math.PI * f * vib / RATE;
            double v = Math.sin(ph) + 0.34 * Math.sin(2 * ph) + 0.16 * Math.sin(3 * ph);
            breath += 0.18 * ((rnd.nextDouble() * 2 - 1) - breath);
            v += 0.10 * breath;
            double e = Math.min(1.0, t / atk);
            if (t > dur) e *= Math.max(0.0, 1.0 - (t - dur) / rel);
            out[i] = (float) (v * 0.5 * e);
        }
        return out;
    }

    /** Lonceng FM: nada logam yang meluruh panjang. */
    private static float[] bell(double f, double dur, double decay) {
        int len = (int) (dur * RATE);
        float[] out = new float[len];
        for (int i = 0; i < len; i++) {
            double t = (double) i / RATE;
            double env = Math.exp(-t * decay * 0.8);
            double mod = Math.sin(2 * Math.PI * f * 2.76 * t) * 2.2 * Math.exp(-t * decay * 1.6);
            out[i] = (float) (Math.sin(2 * Math.PI * f * t + mod) * env);
        }
        fade(out, (int) (0.002 * RATE), (int) (0.05 * RATE));
        return out;
    }

    /** Doum / detak: sinus yang nadanya meluncur turun cepat. */
    private static float[] doum(double dur, double fBase, double fSweep, double sweepRate, double decay) {
        int len = (int) (dur * RATE);
        float[] out = new float[len];
        double ph = 0;
        for (int i = 0; i < len; i++) {
            double t = (double) i / RATE;
            ph += 2 * Math.PI * (fBase + fSweep * Math.exp(-t * sweepRate)) / RATE;
            out[i] = (float) (Math.sin(ph) * Math.exp(-t * decay));
        }
        fade(out, (int) (0.001 * RATE), (int) (0.02 * RATE));
        return out;
    }

    /** Tek / tak: derau yang disaring jadi tajam dan meluruh cepat. tone > 0 menambah nada pada derau. */
    private static float[] noiseHit(double dur, double decay, float tone) {
        int len = (int) (dur * RATE);
        float[] out = new float[len];
        Random r = new Random(Double.doubleToLongBits(decay) ^ len);
        double prev = 0;
        for (int i = 0; i < len; i++) {
            double t = (double) i / RATE;
            double x = r.nextDouble() * 2 - 1;
            double hp = x - 0.85 * prev;
            prev = x;
            out[i] = (float) ((hp * 0.6 + tone * Math.sin(2 * Math.PI * 1700 * t)) * Math.exp(-t * decay));
        }
        return out;
    }

    /** Zill (simbal jari): desis logam tinggi. */
    private static float[] zill(double dur) {
        int len = (int) (dur * RATE);
        float[] out = new float[len];
        Random r = new Random(77);
        for (int i = 0; i < len; i++) {
            double t = (double) i / RATE;
            double v = (Math.sin(2 * Math.PI * 5230 * t) + 0.8 * Math.sin(2 * Math.PI * 6870 * t) + 0.5 * Math.sin(2 * Math.PI * 7790 * t)) * 0.3
                     + (r.nextDouble() * 2 - 1) * 0.25;
            out[i] = (float) (v * Math.exp(-t * 14));
        }
        fade(out, (int) (0.001 * RATE), (int) (0.02 * RATE));
        return out;
    }

    /** Drone panjang yang berdenyut pelan. lfo = kedalaman denyut. */
    private static float[] drone(double f, double dur, double lfo) {
        int len = (int) (dur * RATE);
        float[] out = new float[len];
        // frekuensi LFO dipilih supaya genap sepanjang lagu -> amplitudo kembali sama di akhir (loop mulus)
        double cycles = Math.max(1, Math.round(dur / 6.0));
        f = Math.round(f * len / (double) RATE) * (double) RATE / len;   // jumlah putaran gelombang bulat -> fasa awal = fasa akhir (tanpa klik)
        for (int i = 0; i < len; i++) {
            double t = (double) i / len;
            double a = 1 + lfo * 8 * Math.sin(2 * Math.PI * cycles * t);
            double ph = 2 * Math.PI * f * i / RATE;
            out[i] = (float) ((Math.sin(ph) + 0.4 * Math.sin(2 * ph) + 0.18 * Math.sin(3 * ph)) * a * 0.5);
        }
        return out;
    }

    /** Angin: derau berfrekuensi rendah yang nada dan kerasnya naik-turun pelan. Panjang diatur supaya melingkar mulus. */
    private static float[] wind(double dur, int seed, float rate) {
        int len = (int) (dur * RATE);
        float[] out = new float[len];
        Random r = new Random(seed);
        double y = 0;
        double c1 = Math.max(1, Math.round(dur / 9.0 * rate)), c2 = Math.max(1, Math.round(dur / 5.0 * rate));
        for (int i = 0; i < len; i++) {
            double t = (double) i / len;
            double a = 0.012 + 0.010 * (0.5 + 0.5 * Math.sin(2 * Math.PI * c1 * t));
            y += a * ((r.nextDouble() * 2 - 1) - y);
            double amp = 0.45 + 0.55 * (0.5 + 0.5 * Math.sin(2 * Math.PI * c2 * t + 1.3));
            out[i] = (float) (y * amp * 9.0);
        }
        // sambungan akhir-awal derau tidak identik: lembutkan di ujung supaya tidak ada klik
        int x = (int) (0.4 * RATE);
        for (int i = 0; i < x && i < len; i++) {
            float k = (float) i / x;
            out[i] *= k;
            out[len - 1 - i] *= k;
        }
        return out;
    }

    private static void fade(float[] x, int in, int out) {
        for (int i = 0; i < in && i < x.length; i++) x[i] *= (float) i / in;
        for (int i = 0; i < out && i < x.length; i++) x[x.length - 1 - i] *= (float) i / out;
    }
}

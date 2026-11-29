package Gfx;

/** Satu sumber cahaya dalam koordinat DUNIA. */
final class Light {
    final float x, y, radius, power, r, g, b, halo;
    final boolean casts;   // ikut menentukan arah bayangan
    final boolean fire;    // memercikkan bara

    Light(float x, float y, float radius, float power, int rgb, float halo, boolean casts, boolean fire) {
        this.x = x;
        this.y = y;
        this.radius = radius;
        this.power = power;
        this.r = ((rgb >> 16) & 255) / 255f;
        this.g = ((rgb >> 8) & 255) / 255f;
        this.b = (rgb & 255) / 255f;
        this.halo = halo;
        this.casts = casts;
        this.fire = fire;
    }
}

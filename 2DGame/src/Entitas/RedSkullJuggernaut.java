package Entitas;

import Main.GamePanel;

/** Skull Juggernaut mata merah: monster end game di biome terkutuk. Gerak & serangan sama, stat jauh lebih ganas. */
public class RedSkullJuggernaut extends SkullJuggernaut {

    public RedSkullJuggernaut(GamePanel gp) {
        super(gp, "red skull juggernaut", "SkullJuggernautRed");
        maxLife = life = 100_000;
    }

    @Override
    protected int damage() { return 400; }
}

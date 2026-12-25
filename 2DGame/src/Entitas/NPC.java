package Entitas;

import java.io.IOException;
import java.util.Random;

import javax.imageio.ImageIO;

import Main.GamePanel;
import pathfinding.Pathfinder;

public class NPC extends Entity{
	
	public NPC (GamePanel gp, String dialogId) {
		super(gp);
		 this.dialogId = dialogId;
		  	direction = "down";
	speed = 1;
	
	getImage();
	}
	public void die() {
	    isDead = true;
	    respawnTimer = 0;

	    // MATIKAN SEMUA
	    collisionOn = false;
	    isAngry = false;
	}

	@Override
	public void onDeath() {
	    npcState = NPCState.STAY;
	    collisionOn = true;
	}

	public void getImage() {
	    try {
	        front1     = ImageIO.read(getClass().getResourceAsStream("/Aset/Front-1.png"));
	        front2     = ImageIO.read(getClass().getResourceAsStream("/Aset/Front-2.png"));
	        stand      = ImageIO.read(getClass().getResourceAsStream("/Aset/Stand.png"));
	        stand2     = ImageIO.read(getClass().getResourceAsStream("/Aset/Stand2.png"));
	        back1      = ImageIO.read(getClass().getResourceAsStream("/Aset/Back2.png"));
	        back2      = ImageIO.read(getClass().getResourceAsStream("/Aset/Back1.png"));
	        standback  = ImageIO.read(getClass().getResourceAsStream("/Aset/Stand-Back.png"));
	        standback2 = ImageIO.read(getClass().getResourceAsStream("/Aset/Stand-Back2.png"));
	        left1      = ImageIO.read(getClass().getResourceAsStream("/Aset/left1.png"));
	        left2      = ImageIO.read(getClass().getResourceAsStream("/Aset/left2.png"));
	        standleft  = ImageIO.read(getClass().getResourceAsStream("/Aset/leftstand.png"));
	        standleft2 = ImageIO.read(getClass().getResourceAsStream("/Aset/leftstand2.png"));
	        right1     = ImageIO.read(getClass().getResourceAsStream("/Aset/right2.png"));
	        right2     = ImageIO.read(getClass().getResourceAsStream("/Aset/right1.png"));
	        standright = ImageIO.read(getClass().getResourceAsStream("/Aset/rightstand.png"));
	        standright2= ImageIO.read(getClass().getResourceAsStream("/Aset/rightstand2.png"));
	        hi         = ImageIO.read(getClass().getResourceAsStream("/Aset/Hi!!.png")); // ← yang udah ada

	        // ← TAMBAHIN DI SINI, tepat dibawah baris hi
	        punchUp    = ImageIO.read(getClass().getResourceAsStream("/Aset/rightpunch1.png"));
	        punchDown  = ImageIO.read(getClass().getResourceAsStream("/Aset/Punch1.png"));
	        punchLeft  = ImageIO.read(getClass().getResourceAsStream("/Aset/leftpunch1.png"));
	        punchRight = ImageIO.read(getClass().getResourceAsStream("/Aset/rightpunch1.png"));
	        punchDown2 = ImageIO.read(getClass().getResourceAsStream("/Aset/punch2.png"));
	        punchLeft2 = ImageIO.read(getClass().getResourceAsStream("/Aset/leftpunch2.png"));
	        punchRight2= ImageIO.read(getClass().getResourceAsStream("/Aset/rigtpunch2.png"));

	    } catch (IOException e) {
	        e.printStackTrace();
	    }
	}



private int lastX, lastY, walked, still = 99;

/** Gambar pakai sprite player; baju dipilih dari dialogId. */
@Override
public void draw(java.awt.Graphics2D g2) {
    if (isDead) return;
    int screenX = x - gp.player.x + gp.player.screenX;
    int screenY = y - gp.player.y + gp.player.screenY;
    int step = Math.abs(x - lastX) + Math.abs(y - lastY);
    lastX = x;
    lastY = y;
    if (step > 0) { walked += Math.min(step, 8); still = 0; } else still++;

    PlayerLook look = "guard".equals(dialogId) ? PlayerLook.GUARD
            : "mystic".equals(dialogId) ? PlayerLook.MYSTIC : PlayerLook.KID;
    String dir = direction.replace("2", "");
    drawShadow(g2);
    if (npcState == NPCState.ATTACK) look.draw(g2, gp, screenX, screenY, "punch", dir, Math.min(3, attackCooldown / 5));
    else if (still < 6)              look.draw(g2, gp, screenX, screenY, "walk", dir, (walked / 8) % 6);
    else                             look.draw(g2, gp, screenX, screenY, "idle", dir, 0);

    if (maxLife > 0 && Main.GameSettings.showEnemyHealthBars()) {
        g2.setColor(java.awt.Color.RED);
        g2.fillRect(screenX, screenY - 6, gp.tileSize, 4);
        g2.setColor(java.awt.Color.GREEN);
        g2.fillRect(screenX, screenY - 6, (int) ((double) life / maxLife * gp.tileSize), 4);
    }
}

public void setAction() {

    actionLockCounter++;

    if (actionLockCounter >= 120) { // ganti arah tiap 2 detik
        Random random = new Random();
        int i = random.nextInt(100) + 1;

        if (i <= 25) direction = "up";
        else if (i <= 50) direction = "down";
        else if (i <= 75) direction = "right";
        else if (i <= 100) direction = "left";

        actionLockCounter = 0;
    }
}



	
}


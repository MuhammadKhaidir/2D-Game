package Entitas;

import java.awt.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import java.io.IOException;
import Main.GamePanel;
import Tamed.MinionTargeting;

public class MonsterBatu extends Entity {

    public enum MonsterState {
        IDLE,
        CHASE,
        ATTACK,
        HIT,
        DEAD
    }

    MonsterState state = MonsterState.IDLE;


    int attackDamage = 15;

    int aggroRadius = 200;
    int attackRadius = 40;

    BufferedImage idle;
    BufferedImage hit;

    public MonsterBatu(GamePanel gp) {
        super(gp);
        maxLife = 200;
        life = maxLife;
        x = gp.tileSize * 10;  // ← set di sini
        y = gp.tileSize * 15;
        // wanderArea otomatis bener karena spawnX/spawnY assign setelah x y bener
    }
    
    public void loadImages() {
        try {

            idle = ImageIO.read(getClass().getResourceAsStream("/Aset/Sticklooter_carrot_idle3.png"));
            hit = ImageIO.read(getClass().getResourceAsStream("/Aset/Sticklooter_carrot_idle3.png"));

        } catch(IOException e){
            e.printStackTrace();
        }
    }

    // =========================
    // DAMAGE SYSTEM MONSTER
    // =========================
    public void takeDamage(int dmg, Entity attacker){

        if(state == MonsterState.DEAD) return;

        life -= dmg;

        state = MonsterState.HIT;

        if(life <= 0){
            life = 0;
            die();
        }
    }

    public void die(){

        state = MonsterState.DEAD;
        isDead = true;
        if (gp.player.earnsReward(this)) gp.player.givePotionReward(this); // small 50% / medium 20%
        gp.player.clearKillCredit(this);

        Main.Log.d("Monster Batu Mati");
    }

    // =========================
    // AI UPDATE
    // =========================
    public void update(){

        if(state == MonsterState.DEAD) return;

        Entity target = MinionTargeting.findNearestTarget(gp, this, aggroRadius);
        if (target == null) return;
        double targetDist = MinionTargeting.distance(this, target);

        switch(state){

            case IDLE:

                if(targetDist < aggroRadius){
                    state = MonsterState.CHASE;
                }

                break;

            case CHASE:

                chasePlayer(target);

                if(targetDist < attackRadius){
                    state = MonsterState.ATTACK;
                }

                if(targetDist > aggroRadius){
                    state = MonsterState.IDLE;
                }

                break;

            case ATTACK:

                attackPlayer(target);
                state = MonsterState.CHASE;

                break;

            case HIT:

                // setelah kena pukul balik ngejar
                state = MonsterState.CHASE;
                break;

            case DEAD:
                break;
        }
    }

    public void chasePlayer(Entity target){
        int nx = x, ny = y;
        if(target.x < x) nx -= speed;
        if(target.x > x) nx += speed;
        if(target.y < y) ny -= speed;
        if(target.y > y) ny += speed;
        if (!gp.colision.blockedByGuardian(this, nx, ny)) {   // Guardian solid, nggak bisa ditembus
            x = nx;
            y = ny;
        }
    }

    public void attackPlayer(Entity target){
        MinionTargeting.applyDamage(gp, target, attackDamage, this);
    }

    @Override
    public void takeDamageFromGuardian(int dmg, Guardian attacker) {
        takeDamage(dmg, (Entity) attacker);
    }

    // =========================
    // DRAW
    // =========================
    public void draw(Graphics2D g2){

        if(state == MonsterState.DEAD) return;

        BufferedImage image = idle;

        if(state == MonsterState.HIT){
            image = hit;
        }

        int screenX = x - gp.player.x + gp.player.screenX;
        int screenY = y - gp.player.y + gp.player.screenY;

        g2.drawImage(image, screenX, screenY, gp.tileSize, gp.tileSize, null);

        drawHPBar(g2, screenX, screenY);
    }

    public void drawHPBar(Graphics2D g2, int x, int y){
        if (!Main.GameSettings.showEnemyHealthBars()) return;

        int width = 40;

        g2.setColor(Color.black);
        g2.fillRect(x, y - 10, width, 5);

        g2.setColor(Color.red);

        int hpWidth = (int)((double)life / maxLife * width);

        g2.fillRect(x, y - 10, hpWidth, 5);
    }
}
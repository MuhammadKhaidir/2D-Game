package Main;

import java.awt.Rectangle;

import Entitas.Entity;
import Entitas.Guardian;

public class Collision {

    GamePanel gp;

    public Collision(GamePanel gp) {
        this.gp = gp;
    }
    public void checkTile(Entity entity) {
        // logic collision tile
    }
    public void checkObject(Entity entity) {
        // collision doang, tanpa return index
    }

    public boolean checkMonster(Entity a, Entity b, int dx, int dy) {
    	
    	
    	
		return false;
    	
    }
    
 // Taruh kode ini di dalam class Collision kamu
    public void checkPlayer(Entity entity) {
        // Dapatkan area solid dari entity yang mengecek (misal: Skeleton)
        entity.solidArea.x = entity.x + entity.solidArea.x;
        entity.solidArea.y = entity.y + entity.solidArea.y;

        // Dapatkan area solid dari Player
        gp.player.solidArea.x = gp.player.x + gp.player.solidArea.x;
        gp.player.solidArea.y = gp.player.y + gp.player.solidArea.y;

        // Cek arah pergerakan entity untuk memprediksi tabrakan
        switch(entity.direction) {
            case "up":
                entity.solidArea.y -= entity.speed;
                if(entity.solidArea.intersects(gp.player.solidArea)) {
                    entity.collisionOn = true;
                }
                break;
            case "down":
                entity.solidArea.y += entity.speed;
                if(entity.solidArea.intersects(gp.player.solidArea)) {
                    entity.collisionOn = true;
                }
                break;
            case "left":
                entity.solidArea.x -= entity.speed;
                if(entity.solidArea.intersects(gp.player.solidArea)) {
                    entity.collisionOn = true;
                }
                break;
            case "right":
                entity.solidArea.x += entity.speed;
                if(entity.solidArea.intersects(gp.player.solidArea)) {
                    entity.collisionOn = true;
                }
                break;
        }

        // Reset kembali ke posisi default area solid masing-masing
        entity.solidArea.x = entity.solidAreaDefaultX;
        entity.solidArea.y = entity.solidAreaDefaultY;
        gp.player.solidArea.x = gp.player.solidAreaDefaultX;
        gp.player.solidArea.y = gp.player.solidAreaDefaultY;
    }
    
    //collision biar player sm npc dak tabrakan
    public boolean checkEntity(Entity a, Entity b, int dx, int dy) {

        Rectangle aBox = new Rectangle(
            a.x + a.solidArea.x + dx,
            a.y + a.solidArea.y + dy,
            a.solidArea.width,
            a.solidArea.height
        );

        Rectangle bBox = new Rectangle(
            b.x + b.solidArea.x,
            b.y + b.solidArea.y,
            b.solidArea.width,
            b.solidArea.height
        );

        if (blockedByHellflame(a, a.x + dx, a.y + dy)) {
            a.collisionOn = true;
            return true;
        }

        if (aBox.intersects(bBox)) {
            a.collisionOn = true;
            return true;
        }

        return false;
    }


    /**
     * True kalau hitbox entity, andai berdiri di (worldX, worldY), nabrak collision DUNIA
     * (object di luar / tembok rumah / tembok domain, sesuai gameState saat ini).
     * Aturannya sama kayak cek jalan biasa di player.update(). Entity (monster/NPC) sengaja
     * gak ikut dicek di sini. Dipakai buat skill gerak cepat kayak dash Z.
     */
    public boolean isBlockedByWorld(Entity e, int worldX, int worldY) {
        if (blockedByGuardian(e, worldX, worldY) || blockedByRoyalWizard(e, worldX, worldY)) return true;   // Guardian itu solid: dash / lompat / knockback juga berhenti di badannya
        if (e == gp.player && gp.gameState != GamePanel.GameState.INSIDE && gp.gameState != GamePanel.GameState.DOMAIN) {
            // player bisa berenang: tile air tidak menghalangi
            Rectangle box = new Rectangle(worldX + e.solidArea.x, worldY + e.solidArea.y, e.solidArea.width, e.solidArea.height);
            for (Rectangle obj : gp.objCol.objects.near(box)) {
                if (box.intersects(obj) && !gp.player.swim.passes(obj)) return true;
            }
            return false;
        }
        return isBlockedByWorld(e.solidArea, worldX, worldY);
    }

    /**
     * Sama kayak isBlockedByWorld(Entity, ...) tapi cuma butuh hitbox (relatif ke worldX, worldY), jadi spot bisa
     * dicek SEBELUM entity-nya dibikin. Dipakai Death Totem buat ngecek spot spawn pion.
     */
    public boolean isBlockedByWorld(Rectangle solid, int worldX, int worldY) {
        Rectangle box = new Rectangle(
            worldX + solid.x,
            worldY + solid.y,
            solid.width,
            solid.height
        );

        switch (gp.gameState) {
            case INSIDE:
                return gp.houseManager != null && gp.houseManager.checkCollision(box);
            case DOMAIN:
                return gp.domainManager != null && gp.domainManager.checkCollision(box);
            default: // OUTSIDE (dan DIALOG)
                for (Rectangle obj : gp.objCol.objects.near(box)) {
                    if (box.intersects(obj)) return true;
                }
                return false;
        }
    }

    /**
     * True kalau entity `e`, andai berdiri di (nx, ny), bakal nabrak badan Guardian yang masih hidup. Dipakai player dan semua
     * monster (lewat checkObject / isBlockedByWorld, atau dipanggil langsung oleh monster yang punya sistem gerak sendiri).
     * Guardian sendiri nggak pernah kena cek ini, jadi sesama Guardian saling tembus.
     * Kalau `e` sudah terlanjur numpuk dengan Guardian (spawn / knockback / dash), dia tetap boleh gerak asal menjauh,
     * jadi nggak pernah nyangkut selamanya.
     */
    public boolean blockedByGuardian(Entity e, int nx, int ny) {
        if (blockedByJuggernaut(e, nx, ny)) return true;
        if (blockedByNyx(e, nx, ny)) return true;
        if (blockedByHellflame(e, nx, ny)) return true;
        if (blockedByPendekar(e, nx, ny)) return true;
        if (e == null || e instanceof Guardian || e.solidArea == null) return false;
        if (gp.guardians == null || gp.guardians.isEmpty() || !gp.inOutsideWorld()) return false;
        Rectangle cur = new Rectangle(e.x + e.solidArea.x, e.y + e.solidArea.y, e.solidArea.width, e.solidArea.height);
        Rectangle next = new Rectangle(nx + e.solidArea.x, ny + e.solidArea.y, e.solidArea.width, e.solidArea.height);
        for (Guardian g : gp.guardians) {
            if (g == null || g.isDead) continue;
            Rectangle body = g.getBodyBox();
            if (!next.intersects(body)) continue;
            if (!cur.intersects(body)) return true;                       // mau masuk ke badan Guardian
            if (centerDistance(next, body) < centerDistance(cur, body)) return true;   // sudah numpuk: cuma boleh menjauh
        }
        return false;
    }

    /**
     * True kalau entity `e`, andai berdiri di (nx, ny), bakal nabrak badan Royal Wizard (penyihir baik patroli istana).
     * Aturannya sama kayak blockedByGuardian: kalau sudah terlanjur numpuk, `e` tetap boleh gerak asal menjauh.
     */
    public boolean blockedByRoyalWizard(Entity e, int nx, int ny) {
        if (e == null || e instanceof Entitas.RoyalWizard || e.solidArea == null) return false;
        if (gp.royalWizard == null || !gp.royalWizard.isAlive() || !gp.inOutsideWorld()) return false;
        Rectangle body = gp.royalWizard.getBodyBox();
        Rectangle cur = new Rectangle(e.x + e.solidArea.x, e.y + e.solidArea.y, e.solidArea.width, e.solidArea.height);
        Rectangle next = new Rectangle(nx + e.solidArea.x, ny + e.solidArea.y, e.solidArea.width, e.solidArea.height);
        if (!next.intersects(body)) return false;
        if (!cur.intersects(body)) return true;                           // mau masuk ke badan Royal Wizard
        return centerDistance(next, body) < centerDistance(cur, body);    // sudah numpuk: cuma boleh menjauh
    }

    /** Badan Juggernaut padat. Sama aturannya dengan Guardian: kalau sudah numpuk, `e` boleh gerak asal menjauh. */
    public boolean blockedByJuggernaut(Entity e, int nx, int ny) {
        if (e == null || e instanceof Entitas.Juggernaut || e.solidArea == null) return false;
        if (gp.juggernaut == null || gp.juggernaut.isDead || gp.juggernaut.life <= 0
                || gp.juggernaut.isAirborne() || !gp.inOutsideWorld()) return false;
        Rectangle body = gp.juggernaut.getBodyBox();
        Rectangle cur = new Rectangle(e.x + e.solidArea.x, e.y + e.solidArea.y, e.solidArea.width, e.solidArea.height);
        Rectangle next = new Rectangle(nx + e.solidArea.x, ny + e.solidArea.y, e.solidArea.width, e.solidArea.height);
        if (!next.intersects(body)) return false;
        if (!cur.intersects(body)) return true;
        return centerDistance(next, body) < centerDistance(cur, body);
    }

    /** Badan Nyx juga padat supaya player dan monster tidak menembus hero assassin. */
    public boolean blockedByNyx(Entity e, int nx, int ny) {
        if (e == null || e instanceof Entitas.Nyx || e.solidArea == null) return false;
        if (gp.nyx == null || !gp.nyx.isAlive() || !gp.inOutsideWorld()) return false;
        Rectangle body = gp.nyx.getBodyBox();
        Rectangle cur = new Rectangle(e.x + e.solidArea.x, e.y + e.solidArea.y, e.solidArea.width, e.solidArea.height);
        Rectangle next = new Rectangle(nx + e.solidArea.x, ny + e.solidArea.y, e.solidArea.width, e.solidArea.height);
        if (!next.intersects(body)) return false;
        if (!cur.intersects(body)) return true;
        return centerDistance(next, body) < centerDistance(cur, body);
    }

    /** Badan Hellflame padat untuk player, monster, dan NPC; overlap tetap boleh bergerak menjauh. */
    public boolean blockedByHellflame(Entity e, int nx, int ny) {
        if (e == null || e instanceof Entitas.Hellflame || e.solidArea == null) return false;
        if (gp.hellflame == null || !gp.hellflame.isAlive() || !gp.inOutsideWorld()) return false;
        Rectangle body = gp.hellflame.getBodyBox();
        Rectangle cur = new Rectangle(e.x + e.solidArea.x, e.y + e.solidArea.y, e.solidArea.width, e.solidArea.height);
        Rectangle next = new Rectangle(nx + e.solidArea.x, ny + e.solidArea.y, e.solidArea.width, e.solidArea.height);
        if (!next.intersects(body)) return false;
        if (!cur.intersects(body)) return true;
        return centerDistance(next, body) < centerDistance(cur, body);
    }

    /** Badan Pendekar (penjaga Rumah Penyihir) juga padat. */
    public boolean blockedByPendekar(Entity e, int nx, int ny) {
        if (e == null || e instanceof Entitas.Pendekar || e.solidArea == null) return false;
        if (gp.pendekar == null || !gp.pendekar.isAlive() || !gp.inOutsideWorld()) return false;
        Rectangle body = gp.pendekar.getBodyBox();
        Rectangle cur = new Rectangle(e.x + e.solidArea.x, e.y + e.solidArea.y, e.solidArea.width, e.solidArea.height);
        Rectangle next = new Rectangle(nx + e.solidArea.x, ny + e.solidArea.y, e.solidArea.width, e.solidArea.height);
        if (!next.intersects(body)) return false;
        if (!cur.intersects(body)) return true;
        return centerDistance(next, body) < centerDistance(cur, body);
    }

    private static double centerDistance(Rectangle a, Rectangle b) {
        return Math.hypot(a.getCenterX() - b.getCenterX(), a.getCenterY() - b.getCenterY());
    }

    public void checkObject(Entity e, int dx, int dy) {

        if (blockedByGuardian(e, e.x + dx, e.y + dy) || blockedByRoyalWizard(e, e.x + dx, e.y + dy)) {
            e.collisionOn = true;
            return;
        }

        Rectangle futureArea = new Rectangle(
            e.x + dx + e.solidArea.x,
            e.y + dy + e.solidArea.y,
            e.solidArea.width,
            e.solidArea.height
        );

        for (Rectangle obj : gp.objCol.objects.near(futureArea)) {
            if (futureArea.intersects(obj) && !(e == gp.player && gp.player.swim.passes(obj))) {
                e.collisionOn = true;
                return;
            }
        }
    }
    /*
    public int checkObj2(Entity entity, boolean player) {
    	
    	int index = 999;
    	
    	for (int i = 0; i < gp.obj.length; i++) {
    		if(gp.obj[i] != null) {
    			entity.solidArea.x = entity.x + entity.solidArea.x;
    			entity.solidArea.y = entity.y + entity.solidArea.y;
    			
    			gp.obj[i].solidArea.x = gp.obj[i].worldX + gp.obj[i].solidArea.x;
    			gp.obj[i].solidArea.y = gp.obj[i].worldY + gp.obj[i].solidArea.y;
    			
    			switch(entity.direction) {
    			case "up":
    				entity.solidArea.y -= entity.speed;
    				if(entity.solidArea.intersects(gp.obj[i].solidArea)) {
    					
    				}
    				break;
    			case "down":
    				entity.solidArea.y += entity.speed;
    				break;
    			case "left":
    				entity.solidArea.x -= entity.speed;
    				break;
    			case "right":
    				entity.solidArea.x += entity.speed;
    				break;
    			}
    		}
    	}
    	return index;
    }
*/
}

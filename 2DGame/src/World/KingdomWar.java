package World;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import Entitas.Guardian;
import Main.GamePanel;

/** Perang dunia nyata antara pasukan kerajaan biru dan pasukan merah. */
public final class KingdomWar {
    private enum State { OFF, MENU, WAIT_ORDER, BATTLE, RESULT }
    private enum Mode { DEFEND, ASSAULT }

    private final GamePanel gp;
    private State state = State.OFF;
    private Mode mode;
    private String resultText = "";
    private int oldPlayerX, oldPlayerY;
    private String oldPlayerDirection;
    private int oldJugX, oldJugY, oldNyxX, oldNyxY, oldWizardX, oldWizardY, oldHfX, oldHfY;
    private boolean temporaryJug, temporaryNyx, temporaryWizard, temporaryHf;
    private Entitas.Juggernaut replacedJuggernaut;
    private Entitas.Nyx replacedNyx;
    private Entitas.RoyalWizard replacedWizard;
    private Entitas.Hellflame replacedHellflame;
    private boolean jugWasFollowing, nyxWasFollowing, hfWasFollowing;

    private static final Color PANEL = new Color(24, 27, 30, 245);
    private static final Color BORDER = new Color(190, 160, 105);
    private static final Color GOLD = new Color(235, 205, 135);
    private static final Color TEXT = new Color(235, 231, 218);
    private static final int MENU_W = 500, MENU_H = 286;

    public KingdomWar(GamePanel gp) { this.gp = gp; }

    public boolean isBlockingWorld() { return state == State.MENU || state == State.RESULT; }
    public boolean isWaitingForOrder() { return state == State.WAIT_ORDER; }
    public boolean isBattleActive() { return state == State.WAIT_ORDER || state == State.BATTLE; }

    public void openMenu() {
        if (state != State.OFF || !gp.inOutsideWorld()) return;
        state = State.MENU;
        clearInput();
    }

    public void reset() {
        if (isBattleActive()) restoreArmy();
        Entitas.GiantSlash.clear();
        state = State.OFF;
        clearInput();
    }

    public void update() {
        if (state == State.OFF) return;
        boolean esc = gp.KeyH.escPressed;
        boolean enter = gp.KeyH.enterPressed;
        boolean k = gp.KeyH.warPressed;
        gp.KeyH.escPressed = false;
        gp.KeyH.enterPressed = false;

        if (state == State.MENU) {
            gp.KeyH.warPressed = false;
            if (esc) state = State.OFF;
            return;
        }
        if (state == State.WAIT_ORDER) {
            if (k) {
                gp.KeyH.warPressed = false;
                releaseAssault();
            } else if (esc) {
                finish("Serangan dibatalkan.");
            }
            return;
        }
        if (state == State.BATTLE) {
            gp.KeyH.warPressed = false;
            if (esc) {
                finish("Perang dihentikan.");
                return;
            }
            int good = alive(false), evil = alive(true);
            if (evil == 0) finish(mode == Mode.DEFEND ? "PERTAHANAN BERHASIL" : "MARKAS MUSUH DIREBUT");
            else if (good == 0) finish("PASUKAN KERAJAAN TUMBANG");
            return;
        }
        if (state == State.RESULT && (enter || esc || k)) {
            state = State.OFF;
            gp.KeyH.warPressed = false;
        }
    }

    public boolean handleMousePressed(MouseEvent e) {
        if (state != State.MENU && state != State.RESULT) return false;
        if (e.getButton() != MouseEvent.BUTTON1) return true;
        if (state == State.RESULT) {
            state = State.OFF;
            return true;
        }
        Rectangle[] buttons = menuButtons();
        if (buttons[0].contains(e.getX(), e.getY())) begin(Mode.DEFEND);
        else if (buttons[1].contains(e.getX(), e.getY())) begin(Mode.ASSAULT);
        return true;
    }

    private void begin(Mode selected) {
        if (state != State.MENU) return;
        mode = selected;
        Entitas.GiantSlash.clear(); // jangan biarkan tebasan sebelum perang ikut mengenai formasi yang baru dibentuk
        oldPlayerX = gp.player.x;
        oldPlayerY = gp.player.y;
        oldPlayerDirection = gp.player.direction;
        prepareHeroes();

        int ts = gp.tileSize;
        int centerX;
        int friendlyFrontY;
        int enemyFrontY;
        int friendlyDir;
        int enemyDir;
        if (selected == Mode.DEFEND) {
            centerX = ((bahan.RoyalCastle.X0 + bahan.RoyalCastle.X1) / 2) * ts;
            friendlyFrontY = (bahan.RoyalCastle.Y1 + 17) * ts;
            enemyFrontY = (bahan.RoyalCastle.Y1 + 23) * ts;
            friendlyDir = 0; // biru menghadap selatan
            enemyDir = 1;    // merah datang dari selatan
        } else {
            centerX = (bahan.EnemyCastle.X0 + bahan.EnemyCastle.SIZE / 2) * ts;
            enemyFrontY = (bahan.EnemyCastle.Y0 + bahan.EnemyCastle.SIZE + 5) * ts;
            friendlyFrontY = (bahan.EnemyCastle.Y0 + bahan.EnemyCastle.SIZE + 24) * ts;
            friendlyDir = 1; // biru menghadap utara, ke gerbang musuh
            enemyDir = 0;    // merah menjaga gerbang
        }

        List<Guardian> good = team(false), evil = team(true);
        placeTeam(good, centerX, friendlyFrontY, friendlyDir, false, selected == Mode.DEFEND);
        placeTeam(evil, centerX, enemyFrontY, enemyDir, true, selected == Mode.DEFEND);

        // Player berada di belakang barisan; tiga pahlawan menjadi ujung tombak.
        gp.player.x = centerX;
        gp.player.y = friendlyFrontY + (friendlyDir == 0 ? -5 : 5) * ts;
        gp.player.direction = friendlyDir == 0 ? "down" : "up";
        gp.player.isMoving = false;
        int heroWorldY = gp.player.y + (friendlyDir == 0 ? 6 : -6) * ts;
        placeHeroes(centerX, heroWorldY + ts / 2);

        if (selected == Mode.ASSAULT) {
            state = State.WAIT_ORDER;
            for (Guardian g : good) g.setKingdomWarOrder(false);
            for (Guardian g : evil) g.setKingdomWarOrder(false);
        } else {
            state = State.BATTLE;
            for (Guardian g : good) g.setKingdomWarOrder(true);
            for (Guardian g : evil) g.setKingdomWarOrder(true);
        }
        clearInput();
    }

    private void prepareHeroes() {
        temporaryJug = gp.juggernaut == null || !gp.juggernaut.isAlive();
        temporaryNyx = gp.nyx == null || !gp.nyx.isAlive();
        temporaryWizard = gp.royalWizard == null || !gp.royalWizard.isAlive();
        temporaryHf = gp.hellflame == null || !gp.hellflame.isAlive();
        if (temporaryJug) {
            replacedJuggernaut = gp.juggernaut;
            gp.juggernaut = Entitas.Juggernaut.spawn(gp);
        }
        if (temporaryNyx) {
            replacedNyx = gp.nyx;
            gp.nyx = Entitas.Nyx.spawn(gp);
        }
        if (temporaryWizard) {
            replacedWizard = gp.royalWizard;
            gp.royalWizard = Entitas.RoyalWizard.spawn(gp);
        }
        if (temporaryHf) {
            replacedHellflame = gp.hellflame;
            gp.hellflame = Entitas.Hellflame.spawn(gp);
        }

        oldJugX = gp.juggernaut.x; oldJugY = gp.juggernaut.y;
        oldNyxX = gp.nyx.x; oldNyxY = gp.nyx.y;
        oldWizardX = gp.royalWizard.x; oldWizardY = gp.royalWizard.y;
        oldHfX = gp.hellflame.x; oldHfY = gp.hellflame.y;
        jugWasFollowing = gp.juggernaut.isFollowing();
        nyxWasFollowing = gp.nyx.isFollowing();
        if (!jugWasFollowing) gp.juggernaut.toggleCall();
        if (!nyxWasFollowing) gp.nyx.toggleCall();
        hfWasFollowing = gp.hellflame.isFollowing();
        if (!hfWasFollowing) gp.hellflame.callForWar();
        gp.royalWizard.setKingdomWarEscort(true);
    }

    private void placeHeroes(int centerX, int y) {
        int ts = gp.tileSize;
        gp.juggernaut.x = centerX - ts;
        gp.juggernaut.y = y - ts / 2;
        gp.nyx.x = centerX;
        gp.nyx.y = y - ts / 2;
        gp.royalWizard.x = centerX + ts;
        gp.royalWizard.y = y - ts / 2;
        gp.hellflame.setPosition(centerX - 2 * ts, y - ts / 2);
    }

    private void placeTeam(List<Guardian> units, int centerX, int frontY, int direction,
                           boolean hostile, boolean released) {
        final int columns = 8;
        final int colGap = 48;
        final int rowGap = 48;
        int behind = direction == 0 ? -1 : 1;
        for (int i = 0; i < units.size(); i++) {
            Guardian g = units.get(i);
            boolean commander = hostile && "Panglima Merah".equals(g.name);
            if (commander) {
                g.prepareKingdomWar(centerX, frontY, direction, released);
                continue;
            }
            int index = hostile && i > 0 ? i - 1 : i;
            int row = index / columns;
            int col = index % columns;
            int x = centerX + (int) Math.round((col - (columns - 1) / 2.0) * colGap);
            int y = frontY + behind * row * rowGap;
            g.prepareKingdomWar(x, y, direction, released);
        }
    }

    private List<Guardian> team(boolean hostile) {
        List<Guardian> out = new ArrayList<>();
        if (gp.guardians != null) {
            for (Guardian g : gp.guardians) {
                if (g != null && g.isHostile() == hostile && !g.isPatrol() && !g.isDead && g.life > 0) out.add(g);
            }
        }
        if (hostile) Collections.sort(out, new Comparator<Guardian>() {
            @Override public int compare(Guardian a, Guardian b) {
                boolean ac = "Panglima Merah".equals(a.name), bc = "Panglima Merah".equals(b.name);
                return Boolean.compare(bc, ac); // Panglima Merah selalu di barisan paling depan
            }
        });
        return out;
    }

    private void releaseAssault() {
        if (gp.guardians != null) for (Guardian g : gp.guardians) if (g != null) g.setKingdomWarOrder(true);
        state = State.BATTLE;
        clearInput();
    }

    private int alive(boolean hostile) {
        int count = 0;
        if (gp.guardians != null) for (Guardian g : gp.guardians)
            if (g != null && g.isHostile() == hostile && !g.isPatrol() && !g.isDead && g.life > 0) count++;
        if (!hostile) {
            if (gp.player != null && !gp.player.isDead && gp.player.life > 0) count++;
            if (gp.juggernaut != null && gp.juggernaut.isAlive()) count++;
            if (gp.nyx != null && gp.nyx.isAlive()) count++;
            if (gp.royalWizard != null && gp.royalWizard.isAlive()) count++;
            if (gp.hellflame != null && gp.hellflame.isAlive()) count++;
        }
        return count;
    }

    private void finish(String message) {
        Entitas.GiantSlash.clear();
        restoreArmy();
        resultText = message;
        state = State.RESULT;
        clearInput();
    }

    private void restoreArmy() {
        if (gp.guardians != null) for (Guardian g : gp.guardians) if (g != null) g.endKingdomWar();
        gp.player.x = oldPlayerX;
        gp.player.y = oldPlayerY;
        gp.player.direction = oldPlayerDirection;
        if (temporaryJug) gp.juggernaut = replacedJuggernaut;
        else if (gp.juggernaut != null) {
            if (!jugWasFollowing && gp.juggernaut.isFollowing()) gp.juggernaut.toggleCall();
            gp.juggernaut.x = oldJugX; gp.juggernaut.y = oldJugY;
        }
        if (temporaryNyx) gp.nyx = replacedNyx;
        else if (gp.nyx != null) {
            if (!nyxWasFollowing && gp.nyx.isFollowing()) gp.nyx.toggleCall();
            gp.nyx.x = oldNyxX; gp.nyx.y = oldNyxY;
        }
        if (temporaryHf) gp.hellflame = replacedHellflame;
        else if (gp.hellflame != null) {
            if (!hfWasFollowing && gp.hellflame.isFollowing()) gp.hellflame.toggleCall();
            gp.hellflame.setPosition(oldHfX, oldHfY);
        }
        if (gp.royalWizard != null) gp.royalWizard.setKingdomWarEscort(false);
        if (temporaryWizard) gp.royalWizard = replacedWizard;
        else if (gp.royalWizard != null) {
            gp.royalWizard.x = oldWizardX; gp.royalWizard.y = oldWizardY;
        }
        replacedJuggernaut = null;
        replacedNyx = null;
        replacedWizard = null;
        replacedHellflame = null;
        temporaryJug = temporaryNyx = temporaryWizard = temporaryHf = false;
    }

    private void clearInput() {
        gp.KeyH.warPressed = false;
        gp.KeyH.enterPressed = false;
        gp.KeyH.escPressed = false;
        gp.KeyH.onePressed = false;
        gp.KeyH.twoPressed = false;
    }

    private Rectangle menuPanel() {
        return new Rectangle((gp.screenWidth - MENU_W) / 2, (gp.screenHeight - MENU_H) / 2, MENU_W, MENU_H);
    }

    private Rectangle[] menuButtons() {
        Rectangle p = menuPanel();
        int x = p.x + 42, w = p.width - 84, h = 48;
        return new Rectangle[] { new Rectangle(x, p.y + 112, w, h), new Rectangle(x, p.y + 174, w, h) };
    }

    public void draw(Graphics2D g2) {
        if (state == State.OFF) return;
        Object oldAA = g2.getRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING);
        g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        if (state == State.MENU) {
            g2.setColor(new Color(0, 0, 0, 175));
            g2.fillRect(0, 0, gp.screenWidth, gp.screenHeight);
            Rectangle p = menuPanel();
            g2.setColor(PANEL); g2.fillRoundRect(p.x, p.y, p.width, p.height, 18, 18);
            g2.setColor(BORDER); g2.setStroke(new BasicStroke(2f)); g2.drawRoundRect(p.x, p.y, p.width, p.height, 18, 18);
            centered(g2, "PERINTAH KERAJAAN", p.x + p.width / 2, p.y + 42, new Font("Monospaced", Font.BOLD, 23), GOLD);
            centered(g2, "Pilih strategi perang", p.x + p.width / 2, p.y + 75, new Font("Monospaced", Font.PLAIN, 13), TEXT);
            Rectangle[] b = menuButtons();
            drawButton(g2, b[0], "JAGA BASE", "Panglima Merah memimpin invasi.", new Color(85, 120, 95));
            drawButton(g2, b[1], "SERANG MARKAS MUSUH", "Bawa pasukan ke benteng merah.", new Color(140, 80, 68));
            centered(g2, "Klik pilihan  |  ESC: batal", p.x + p.width / 2, p.y + p.height - 15,
                    new Font("Monospaced", Font.PLAIN, 11), TEXT);
        } else if (state == State.WAIT_ORDER) {
            drawBanner(g2, "PASUKAN SIAP - TEKAN K UNTUK PERINTAH SERBU", GOLD);
        } else if (state == State.BATTLE) {
            String title = mode == Mode.DEFEND ? "PERTAHANKAN ISTANA" : "SERBU MARKAS MUSUH";
            drawBanner(g2, title + "   |   ESC: akhiri perang", TEXT);
        } else if (state == State.RESULT) {
            g2.setColor(new Color(0, 0, 0, 175)); g2.fillRect(0, 0, gp.screenWidth, gp.screenHeight);
            Rectangle p = new Rectangle((gp.screenWidth - 460) / 2, (gp.screenHeight - 170) / 2, 460, 170);
            g2.setColor(PANEL); g2.fillRoundRect(p.x, p.y, p.width, p.height, 16, 16);
            g2.setColor(BORDER); g2.setStroke(new BasicStroke(2f)); g2.drawRoundRect(p.x, p.y, p.width, p.height, 16, 16);
            centered(g2, resultText, p.x + p.width / 2, p.y + 65, new Font("Monospaced", Font.BOLD, 22), GOLD);
            centered(g2, "Pasukan telah kembali ke pos masing-masing.", p.x + p.width / 2, p.y + 100,
                    new Font("Monospaced", Font.PLAIN, 12), TEXT);
            centered(g2, "ENTER / ESC untuk lanjut", p.x + p.width / 2, p.y + 140,
                    new Font("Monospaced", Font.PLAIN, 12), TEXT);
        }
        if (oldAA != null) g2.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, oldAA);
    }

    private void drawBanner(Graphics2D g2, String text, Color color) {
        int w = Math.min(gp.screenWidth - 40, 680), h = 36, x = (gp.screenWidth - w) / 2, y = gp.screenHeight - 58;
        g2.setColor(new Color(15, 18, 20, 210)); g2.fillRoundRect(x, y, w, h, 10, 10);
        g2.setColor(BORDER); g2.drawRoundRect(x, y, w, h, 10, 10);
        centered(g2, text, gp.screenWidth / 2, y + 23, new Font("Monospaced", Font.BOLD, 12), color);
    }

    private void drawButton(Graphics2D g2, Rectangle r, String title, String detail, Color fill) {
        g2.setColor(fill); g2.fillRoundRect(r.x, r.y, r.width, r.height, 10, 10);
        g2.setColor(BORDER); g2.drawRoundRect(r.x, r.y, r.width, r.height, 10, 10);
        g2.setFont(new Font("Monospaced", Font.BOLD, 15));
        FontMetrics fm = g2.getFontMetrics();
        g2.setColor(Color.WHITE); g2.drawString(title, r.x + 18, r.y + 20);
        g2.setFont(new Font("Monospaced", Font.PLAIN, 10));
        g2.setColor(new Color(245, 235, 220)); g2.drawString(detail, r.x + 18, r.y + 36);
    }

    private static void centered(Graphics2D g2, String s, int x, int y, Font font, Color color) {
        g2.setFont(font); g2.setColor(color);
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(s, x - fm.stringWidth(s) / 2, y);
    }
}

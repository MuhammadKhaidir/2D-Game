package Skill;

import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.List;
import Entitas.player;
import Main.GamePanel;

public class SkillManager {

    private GamePanel gp;
    private player owner;

    /** Role player (dipilih di backpack, halaman ROLE). Skill role lain gak bisa dipakai. */
    public enum Role { FIGHTER, MAGIC }
    public Role role = Role.FIGHTER;

    // ===== DAFTAR SKILL =====
    public List<Skill> skills = new ArrayList<>();

    // Shortcut langsung ke skill spesifik
    public SkillZ skillZ;
    public SkillX skillX;
    public SkillC skillC;
    public SkillV skillV;
    public SkillMaw skillMaw; // Maw of the Forgotten (Leviathan Fang)
    public SkillFire skillFire;           // sihir Fireball (F)
    public SkillLightning skillLightning; // sihir Thunder Strike (G)

    public SkillManager(GamePanel gp, player owner) {
        this.gp = gp;
        this.owner = owner;

        skillZ = new SkillZ(gp, owner);
        skillX = new SkillX(gp, owner);
        skillC = new SkillC(gp, owner);
        skillV = new SkillV(gp, owner);
        skillMaw = new SkillMaw(gp, owner);
        skillFire = new SkillFire(gp, owner);
        skillLightning = new SkillLightning(gp, owner);

        skills.add(skillZ);
        skills.add(skillX);
        skills.add(skillC);
        skills.add(skillV);
        skills.add(skillMaw);
        skills.add(skillFire);
        skills.add(skillLightning);
    }

    // ===== UPDATE SEMUA SKILL =====
    public void update() {
        skillZ.update();
        skillX.update();
        skillC.update(); // SkillC punya update sendiri (toggle logic)
        skillV.update();
        skillMaw.update();
        skillFire.update();
        skillLightning.update();
    }

    // ===== DRAW SEMUA SKILL =====
    public void draw(Graphics2D g2) {
        for (Skill s : skills) {
            s.draw(g2);
        }
    }

    // ===== OVERLAY LAYAR PENUH (dipanggil GamePanel.paintComponent, dekat drawDarkOverlay) =====
    public void drawOverlay(Graphics2D g2) {
        skillV.drawOverlay(g2);
    }

    // SkillV lagi jalan? (input & interaksi dikunci)
    public boolean isSkillVActive() { return skillV.isActive; }

    // SkillV lagi nge-freeze dunia? (monster, NPC, minion berhenti)
    public boolean isWorldFrozen()  { return skillV.isWorldFrozen(); }

    public void activateZ() { skillZ.activate(); }
    public void activateX() { skillX.activate(); }
    public void toggleC()   { skillC.toggle(); }
    public void activateV() { if (role == Role.FIGHTER) skillV.activate(); }
    public void activateMaw() { skillMaw.activate(); } // cuma jalan kalau Leviathan Fang dipegang

    // ===== SIHIR (F / G) =====
    public void activateF() { if (role == Role.MAGIC && !isSpellCasting()) skillFire.activate(); }
    public void activateG() { if (role == Role.MAGIC && !isSpellCasting()) skillLightning.activate(); }

    /** Batalin sihir yang lagi dikecas tapi belum dilepas (player mati / mulai cutscene portal). */
    public void cancelSpells() { skillFire.cancelCharge(); }

    /** Lagi pose cast sihir? (player.update ngunci gerak & serang sebentar) */
    public boolean isSpellCasting() { return skillFire.isCastLocked() || skillLightning.isCastLocked(); }

    /** Frame pukulan (0-3) buat pose cast sihir yang lagi jalan, -1 kalau nggak ada. player.draw() yang menggambarnya. */
    public int getCastPoseFrame() {
        int f = skillFire.getCastPoseFrame();
        return f >= 0 ? f : skillLightning.getCastPoseFrame();
    }
}
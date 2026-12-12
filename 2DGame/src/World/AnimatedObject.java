package World;

import javax.swing.ImageIcon;
import java.awt.Graphics2D;

public class AnimatedObject {

    public ImageIcon[] frames;   // array 8 frame
    public int worldX, worldY;
    public int width, height;    // ukuran beda per objek

    private int currentFrame = 0;
    private int frameTimer   = 0;
    public int frameDelay    = 6; // makin kecil = makin cepet animasinya

    public AnimatedObject(String[] framePaths, int worldX, int worldY,
                          int width, int height, int frameDelay, Class<?> loader) {
        this.worldX     = worldX;
        this.worldY     = worldY;
        this.width      = width;
        this.height     = height;
        this.frameDelay = frameDelay;

        frames = new ImageIcon[framePaths.length];
        for (int i = 0; i < framePaths.length; i++) {
            var url = loader.getResource(framePaths[i]);
            if (url != null) {
                frames[i] = new ImageIcon(url);
            }
        }
    }

    public void update() {
        frameTimer++;
        if (frameTimer >= frameDelay) {
            frameTimer = 0;
            currentFrame = (currentFrame + 1) % frames.length;
        }
    }

    private java.awt.image.BufferedImage[] buffered;   // frame sebagai BufferedImage, supaya bisa di-cache

    public void draw(Graphics2D g2, int screenX, int screenY) {
        ImageIcon icon = frames[currentFrame];
        if (icon == null) return;
        String path = icon.getDescription();
        int w = icon.getIconWidth(), h = icon.getIconHeight();
        if (w <= 0 || h <= 0 || (path != null && path.toLowerCase().endsWith(".gif"))) {   // GIF bergerak sendiri
            g2.drawImage(icon.getImage(), screenX, screenY, width, height, null);
            return;
        }
        if (buffered == null) buffered = new java.awt.image.BufferedImage[frames.length];
        if (buffered[currentFrame] == null) {
            java.awt.image.BufferedImage img = new java.awt.image.BufferedImage(w, h, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            Graphics2D g = img.createGraphics();
            g.drawImage(icon.getImage(), 0, 0, null);
            g.dispose();
            buffered[currentFrame] = img;
        }
        Gfx.Scaled.draw(g2, buffered[currentFrame], screenX, screenY, width, height);
    }
}
package Main;

import java.awt.Dimension;
import java.awt.KeyboardFocusManager;
import java.awt.Rectangle;
import java.awt.event.KeyEvent;
import java.io.IOException;

import javax.sound.sampled.LineUnavailableException;
import javax.swing.JFrame;

public class Main {
    private static JFrame frame;
    private static GamePanel game;
    private static boolean fullscreen = false;
    private static Rectangle windowedBounds;

    public static void main(String[] args) throws LineUnavailableException, IOException {

        frame = new JFrame();
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setTitle("K for Khaidir");
        frame.setResizable(true);                       // window bisa diperbesar / diperkecil / di-maximize

        game = new GamePanel();
        frame.add(game);
        frame.pack();
        frame.setMinimumSize(new Dimension(480, 360));  // jangan terlalu kecil sampai UI tidak terbaca
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
        if (GameSettings.loadBoolean("display.fullscreen", false)) toggleFullscreen();
        game.requestFocusInWindow();

        // F11 atau Alt+Enter = full screen (tanpa border), tekan lagi untuk kembali ke window
        KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(e -> {
            if (e.getID() == KeyEvent.KEY_PRESSED
                    && (e.getKeyCode() == KeyEvent.VK_F11 || (e.getKeyCode() == KeyEvent.VK_ENTER && e.isAltDown()))) {
                toggleFullscreen();
                return true;
            }
            return false;
        });

        game.setupGame();
        game.startThread();
    }

    public static boolean isFullscreen() { return fullscreen; }

    public static void setFullscreen(boolean enabled) {
        if (fullscreen != enabled) toggleFullscreen();
        GameSettings.saveBoolean("display.fullscreen", fullscreen);
    }

    private static void toggleFullscreen() {
        if (frame == null) return;
        if (!fullscreen) {
            windowedBounds = frame.getBounds();
            Rectangle screen = frame.getGraphicsConfiguration().getBounds();
            frame.dispose();
            frame.setUndecorated(true);
            frame.setBounds(screen);
        } else {
            frame.dispose();
            frame.setUndecorated(false);
            if (windowedBounds != null) frame.setBounds(windowedBounds);
        }
        fullscreen = !fullscreen;
        GameSettings.saveBoolean("display.fullscreen", fullscreen);
        frame.setVisible(true);
        game.requestFocusInWindow();
    }
}

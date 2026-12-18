package Main;

import java.awt.event.KeyEvent;
import java.util.LinkedHashMap;
import java.util.Map;

/** Key binding untuk kontrol utama. Key yang sama tidak boleh dipakai dua aksi. */
public final class KeyBindings {
    private static final String[][] ACTIONS = {
        {"move_up", "Move Up", "W"},
        {"move_down", "Move Down", "S"},
        {"move_left", "Move Left", "A"},
        {"move_right", "Move Right", "D"},
        {"run", "Run", "SHIFT"},
        {"interact", "Interact", "E"},
        {"inventory", "Inventory", "Y"},
        {"map", "World Map", "M"},
        {"skill_z", "Skill Z", "Z"},
        {"skill_x", "Skill X", "X"},
        {"skill_c", "Skill C", "C"},
        {"skill_v", "Skill V", "V"}
    };

    private final Map<String, Integer> values = new LinkedHashMap<>();

    public KeyBindings() {
        for (String[] a : ACTIONS) {
            int fallback = KeyEvent.getExtendedKeyCodeForChar(a[2].charAt(0));
            if ("SHIFT".equals(a[2])) fallback = KeyEvent.VK_SHIFT;
            values.put(a[0], GameSettings.loadInt("key." + a[0], fallback));
        }
    }

    public int code(String action) {
        Integer value = values.get(action);
        return value == null ? KeyEvent.VK_UNDEFINED : value;
    }

    public boolean set(String action, int keyCode) {
        if (!values.containsKey(action) || keyCode == KeyEvent.VK_UNDEFINED
                || keyCode == KeyEvent.VK_ESCAPE || keyCode == KeyEvent.VK_ENTER
                || keyCode == KeyEvent.VK_SHIFT && "run".equals(action) == false) return false;
        for (Map.Entry<String, Integer> e : values.entrySet()) {
            if (!e.getKey().equals(action) && e.getValue() == keyCode) return false;
        }
        values.put(action, keyCode);
        GameSettings.saveInt("key." + action, keyCode);
        return true;
    }

    public void reset() {
        for (String[] a : ACTIONS) {
            int key = "SHIFT".equals(a[2]) ? KeyEvent.VK_SHIFT
                    : KeyEvent.getExtendedKeyCodeForChar(a[2].charAt(0));
            values.put(a[0], key);
            GameSettings.saveInt("key." + a[0], key);
        }
    }

    public int size() { return ACTIONS.length; }
    public String idAt(int index) { return ACTIONS[index][0]; }
    public String labelAt(int index) { return ACTIONS[index][1]; }
    public String keyText(String action) { return KeyEvent.getKeyText(code(action)); }
}

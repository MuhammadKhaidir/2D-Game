package Main;

import java.awt.Rectangle;
import java.util.ArrayList;

public class WorldObject {

    public final CollisionList objects = new CollisionList();

    public void add(int x, int y, int w, int h) {
        objects.add(new Rectangle(x, y, w, h));
    }

    // 🔥 TAMBAHIN INI
    public ArrayList<Rectangle> getList() {
        return objects;
    }
}

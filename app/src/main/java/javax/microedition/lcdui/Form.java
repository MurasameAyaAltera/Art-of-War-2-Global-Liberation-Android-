package javax.microedition.lcdui;

import java.util.ArrayList;

public class Form extends Displayable {
    private final ArrayList<Item> items = new ArrayList<Item>();
    public Form(String title) { }
    public int append(Item item) { items.add(item); return items.size() - 1; }
    public int size() { return items.size(); }
}

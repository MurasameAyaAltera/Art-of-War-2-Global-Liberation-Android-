package javax.microedition.lcdui;

import java.util.ArrayList;

public class ChoiceGroup extends Item implements Choice {
    private final ArrayList<String> items = new ArrayList<String>();
    private final ArrayList<Boolean> sel = new ArrayList<Boolean>();
    public ChoiceGroup(String label, int type) { super(label); }
    public int size() { return items.size(); }
    public boolean isSelected(int i) { return sel.get(i); }
    public void setSelectedIndex(int i, boolean s) { sel.set(i, s); }
    public int append(String s, Image img) { items.add(s); sel.add(Boolean.FALSE); return items.size() - 1; }
}

package javax.microedition.lcdui;

public interface Choice {
    int EXCLUSIVE = 1, MULTIPLE = 2, IMPLICIT = 3, POPUP = 4;
    int size();
    boolean isSelected(int i);
    void setSelectedIndex(int i, boolean sel);
    int append(String s, Image img);
}

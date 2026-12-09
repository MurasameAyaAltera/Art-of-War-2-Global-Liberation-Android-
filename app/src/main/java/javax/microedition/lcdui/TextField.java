package javax.microedition.lcdui;

public class TextField extends Item {
    private String text;
    public TextField(String label, String text, int maxSize, int constraints) { super(label); this.text = text; }
    public String getString() { return text; }
    public void setString(String s) { text = s; }
}

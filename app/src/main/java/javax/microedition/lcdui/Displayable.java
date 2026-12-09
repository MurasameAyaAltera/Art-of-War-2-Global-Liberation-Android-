package javax.microedition.lcdui;

import java.util.ArrayList;

public abstract class Displayable {
    private final ArrayList<Command> commands = new ArrayList<Command>();
    private CommandListener listener;

    public void addCommand(Command cmd) { if (cmd != null && !commands.contains(cmd)) commands.add(cmd); }
    public void removeCommand(Command cmd) { commands.remove(cmd); }
    public void setCommandListener(CommandListener l) { listener = l; }
    CommandListener getCommandListener() { return listener; }
    public boolean isShown() { return Display.cur == this; }
    public int getWidth() { return Display.W; }
    public int getHeight() { return Display.H; }
    protected void sizeChanged(int w, int h) { }
}

package javax.wireless.messaging;

import java.io.IOException;
import javax.microedition.io.Connection;

/** SMS is not available in this port; the game only used it for optional online extras. */
public interface MessageConnection extends Connection {
    String TEXT_MESSAGE = "text";
    Message newMessage(String type);
    Message newMessage(String type, String address);
    void send(Message msg) throws IOException;
}

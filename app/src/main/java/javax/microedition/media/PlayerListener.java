package javax.microedition.media;

public interface PlayerListener {
    String STARTED = "started", STOPPED = "stopped", END_OF_MEDIA = "endOfMedia", ERROR = "error",
            CLOSED = "closed", DEVICE_UNAVAILABLE = "deviceUnavailable", DEVICE_AVAILABLE = "deviceAvailable",
            VOLUME_CHANGED = "volumeChanged";
    void playerUpdate(Player player, String event, Object eventData);
}

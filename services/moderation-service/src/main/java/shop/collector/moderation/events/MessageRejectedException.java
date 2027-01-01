package shop.collector.moderation.events;

/** Message que les essais ne répareront pas : il part tout de suite dans la file des échecs. */
public class MessageRejectedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public MessageRejectedException(String message) {
        super(message);
    }
}

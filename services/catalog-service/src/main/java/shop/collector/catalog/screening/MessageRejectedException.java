package shop.collector.catalog.screening;

/** Un message qu'un nouvel essai ne réparera pas. */
class MessageRejectedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    MessageRejectedException(String reason) {
        super(reason);
    }
}

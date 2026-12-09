package cl.duoc.pedidos360.common;

import java.time.Instant;
import java.util.List;

/** Evento de negocio publicado en Kafka (orders.events / audit.timeline). from es null en OrderCreated.
 *  items solo lo usa report (más vendidos); se repite igual en cada evento del mismo pedido. */
public record OrderEvent(String eventId, String type, String orderId, String customerId, String actor,
                         Instant timestamp, long total, String from, String to, List<Item> items) {
    public record Item(String productId, String productName, int qty, long price) {}
}

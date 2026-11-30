package cl.duoc.pedidos360.common;

import java.time.Instant;
import java.util.List;

/** Comando RabbitMQ (q.cmd.invoice): generar el PDF de la factura de un pedido (automático al ACEPTADO o a pedido de un Admin). */
public record InvoiceCommand(String type, String eventId, Instant timestamp, String orderId,
                             String customerId, String customerName, long total, List<Item> items) {
    public record Item(String productName, int qty, long price) {}
}
package cl.duoc.pedidos360.report;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;

/** Una fila por línea de pedido, construida solo con el OrderCreated de orders.events (no cambia después). */
@Entity
public class OrderItemFact {
    @Id
    public String id; // orderId + "#" + productId
    public String orderId;
    public String productId;
    public String productName;
    public int qty;
    public long price;
}

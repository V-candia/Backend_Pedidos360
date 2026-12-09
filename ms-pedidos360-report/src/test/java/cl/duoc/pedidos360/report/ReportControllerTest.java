package cl.duoc.pedidos360.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;

class ReportControllerTest {
    private final OrderFactRepository facts = mock(OrderFactRepository.class);
    private final OrderItemFactRepository items = mock(OrderItemFactRepository.class);
    private final ReportController controller = new ReportController(facts, items);

    private static OrderFact fact(String id, String status) {
        var f = new OrderFact();
        f.id = id;
        f.status = status;
        return f;
    }

    private static OrderItemFact item(String orderId, String productId, String name, int qty, long price) {
        var i = new OrderItemFact();
        i.id = orderId + "#" + productId;
        i.orderId = orderId;
        i.productId = productId;
        i.productName = name;
        i.qty = qty;
        i.price = price;
        return i;
    }

    @Test
    void masVendidosExcluyePedidosCanceladosYOrdenaPorCantidad() {
        when(facts.findAll()).thenReturn(List.of(
                fact("o1", "ENTREGADO"),
                fact("o2", "CANCELADO")));
        when(items.findAll()).thenReturn(List.of(
                item("o1", "p1", "Pizza", 3, 1000),
                item("o1", "p2", "Bebida", 1, 500),
                item("o2", "p1", "Pizza", 99, 1000))); // pedido cancelado: no debe contar

        var kpis = controller.kpis();

        assertEquals(2, kpis.bestSellers().size());
        assertEquals("p1", kpis.bestSellers().get(0).productId());
        assertEquals(3, kpis.bestSellers().get(0).qty());
        assertEquals(3000, kpis.bestSellers().get(0).revenue());
        assertEquals("p2", kpis.bestSellers().get(1).productId());
    }
}

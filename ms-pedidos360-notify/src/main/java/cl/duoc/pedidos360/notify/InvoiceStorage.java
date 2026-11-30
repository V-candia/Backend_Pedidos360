package cl.duoc.pedidos360.notify;

import java.io.File;

/** Facturas en disco: INVOICES_DIR (por defecto /data/invoices, un volumen en compose). Junto al PDF va el dueño (customerId). */
final class InvoiceStorage {
    private static final File DIR = new File(System.getenv().getOrDefault("INVOICES_DIR", "/data/invoices"));

    private InvoiceStorage() {}

    static File file(String orderId) {
        DIR.mkdirs();
        return new File(DIR, safe(orderId) + ".pdf");
    }

    /** customerId del pedido, para que un Cliente solo descargue las suyas. */
    static File ownerFile(String orderId) {
        DIR.mkdirs();
        return new File(DIR, safe(orderId) + ".owner");
    }

    // el id viene de la URL: nada de rutas
    private static String safe(String id) {
        return id.replaceAll("[^A-Za-z0-9_-]", "_");
    }
}
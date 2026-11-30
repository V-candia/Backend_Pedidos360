package cl.duoc.pedidos360.notify;

import java.awt.Color;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.text.NumberFormat;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import cl.duoc.pedidos360.common.InvoiceCommand;
import cl.duoc.pedidos360.common.MqNames;

/**
 * Genera el PDF de la factura de un pedido, con el formato de la factura electrónica chilena (SII).
 * Documento académico: emisor y timbre son simulados. Una factura ya emitida no se sobrescribe.
 */
@Component
class InvoiceListener {
    private static final Logger log = LoggerFactory.getLogger(InvoiceListener.class);
    private static final PDType1Font F = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    private static final PDType1Font FB = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
    private static final PDType1Font FI = new PDType1Font(Standard14Fonts.FontName.HELVETICA_OBLIQUE);

    // Emisor inventado (no es una empresa real)
    private static final String EMISOR = "Pedidos360 SpA";
    private static final String EMISOR_GIRO = "Venta y despacho de pedidos en linea";
    private static final String EMISOR_DIR = "Av. Libertador B. O'Higgins 1234, Of. 56";
    private static final String EMISOR_CIUDAD = "Santiago - Chile";
    private static final String EMISOR_RUT = "76.123.456-7";

    private static final Color RED = new Color(0xC8, 0x10, 0x10);
    private static final Color BLUE = new Color(0x1F, 0x3A, 0x8A);
    private static final float W = PDRectangle.A4.getWidth();   // 595
    private static final float H = PDRectangle.A4.getHeight();  // 842
    private static final float L = 30, R = W - 30;               // márgenes
    private static final float ROW_H = 14;
    private static final float TABLE_TOP = 232, TABLE_BOTTOM = 580;
    // columnas de la tabla
    private static final float X_COD = L + 4, X_DESC = 110, X_QTY_R = 372, X_PRICE_R = 430, X_DISC_R = 478, X_VAL_R = R - 6;

    private static final NumberFormat CLP = NumberFormat.getIntegerInstance(Locale.of("es", "CL"));
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd 'de' MMMM 'del' yyyy", Locale.of("es", "CL"));

    /** Factura con total negativo o sin items: no recuperable, directo a q.cmd.invoice.dlq. Lo demás reintenta. */
    @RabbitListener(queues = MqNames.QUEUE_INVOICE)
    void onInvoice(InvoiceCommand c) throws IOException {
        if (c.total() < 0 || c.items() == null || c.items().isEmpty()) {
            throw new AmqpRejectAndDontRequeueException("Factura inválida (total o items): " + c.eventId());
        }
        var file = InvoiceStorage.file(c.orderId());
        if (file.exists()) { // una vez emitida se conserva tal cual
            log.info("[factura] pedido={} ya existe, no se sobrescribe", c.orderId());
            return;
        }
        var tmp = new File(file.getParentFile(), file.getName() + ".tmp");
        render(c, tmp);
        if (c.customerId() != null) {
            Files.writeString(InvoiceStorage.ownerFile(c.orderId()).toPath(), c.customerId(), StandardCharsets.UTF_8);
        }
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE);
        log.info("[factura] pedido={} cliente={} total={} -> {}", c.orderId(), c.customerName(), c.total(), file.getAbsolutePath());
    }

    /** Dibuja el PDF (todas las hojas) en {@code out}. Visible al paquete para la prueba de diseño. */
    static void render(InvoiceCommand c, File out) throws IOException {
        long folio = folio(c.orderId());
        long neto = Math.round(c.total() / 1.19);   // los precios incluyen IVA
        long iva = c.total() - neto;
        var items = c.items();
        int perPage = (int) ((TABLE_BOTTOM - TABLE_TOP - ROW_H) / ROW_H);
        int pages = Math.max(1, (items.size() + perPage - 1) / perPage);

        try (PDDocument doc = new PDDocument()) {
            for (int p = 0; p < pages; p++) {
                var page = new PDPage(PDRectangle.A4);
                doc.addPage(page);
                try (var cs = new PDPageContentStream(doc, page)) {
                    header(cs, c, folio, p + 1, pages);
                    table(cs, items.subList(p * perPage, Math.min(items.size(), (p + 1) * perPage)));
                    if (p == pages - 1) footer(cs, c, neto, iva);
                    else text(cs, FI, 8, L + 4, TABLE_BOTTOM + 14, "continúa en la página siguiente...", Color.GRAY);
                    text(cs, FI, 7, L, 812, "Documento académico sin validez tributaria. Emisor y timbre electrónico simulados.", Color.GRAY);
                }
            }
            doc.save(out);
        }
    }

    private static void header(PDPageContentStream cs, InvoiceCommand c, long folio, int page, int pages) throws IOException {
        // logo
        fillRect(cs, L, 30, 60, 50, new Color(0xB8, 0xCB, 0xE8));
        textC(cs, FB, 14, L + 30, 52, "LOGO", BLUE);
        textC(cs, FB, 7, L + 30, 70, "EMPRESA", BLUE);
        // emisor
        text(cs, FB, 15, 100, 46, EMISOR, RED);
        text(cs, F, 8.5f, 100, 59, "Giro: " + EMISOR_GIRO, BLUE);
        text(cs, F, 8.5f, 100, 70, EMISOR_DIR, BLUE);
        text(cs, F, 8.5f, 100, 81, EMISOR_CIUDAD, BLUE);
        // recuadro rojo R.U.T. / folio
        strokeRect(cs, 380, 30, R - 380, 78, RED, 2.5f);
        textC(cs, FB, 11, (380 + R) / 2, 52, "R.U.T.: " + EMISOR_RUT, RED);
        textC(cs, FB, 11, (380 + R) / 2, 73, "FACTURA ELECTRONICA", RED);
        textC(cs, FB, 12, (380 + R) / 2, 94, "N° " + folio, RED);
        textC(cs, FB, 8, (380 + R) / 2, 122, "S.I.I. - SANTIAGO CENTRO", RED);

        // fecha
        var fecha = DATE.format(c.timestamp().atZone(ZoneId.of("America/Santiago")));
        text(cs, F, 8.5f, 380, 148, "Fecha Emisión: " + fecha, Color.BLACK);
        text(cs, F, 8.5f, 380, 160, "Pedido: " + c.orderId().substring(0, Math.min(8, c.orderId().length())), Color.BLACK);
        if (pages > 1) text(cs, F, 8, 380, 172, "Hoja " + page + " de " + pages, Color.BLACK);

        // caja del cliente
        strokeRect(cs, L, 128, 330, 75, Color.BLACK, 0.8f);
        String[][] rows = {{"SEÑOR(ES):", c.customerName()}, {"R.U.T.:", "No informado"}, {"GIRO:", "Cliente final"},
                {"DIRECCION:", "No informada"}, {"CONTACTO:", c.customerId() == null ? "-" : c.customerId()}};
        float y = 140;
        for (var r : rows) {
            text(cs, F, 7.5f, L + 5, y, r[0], BLUE);
            text(cs, F, 9, L + 62, y, fit(F, 9, r[1], 255), Color.BLACK);
            y += 12;
        }
    }

    private static void table(PDPageContentStream cs, List<InvoiceCommand.Item> items) throws IOException {
        strokeRect(cs, L, TABLE_TOP - 14, R - L, TABLE_BOTTOM - TABLE_TOP + 14, Color.BLACK, 0.8f);
        line(cs, L, TABLE_TOP, R, TABLE_TOP);
        float h = TABLE_TOP - 4;
        text(cs, F, 7, X_COD, h, "CODIGO", BLUE);
        textC(cs, F, 7, 240, h, "DESCRIPCION", BLUE);
        textR(cs, F, 7, X_QTY_R, h, "CANTIDAD", BLUE);
        textR(cs, F, 7, X_PRICE_R, h, "PRECIO", BLUE);
        textR(cs, F, 7, X_DISC_R, h, "%DESC", BLUE);
        textR(cs, F, 7, X_VAL_R, h, "VALOR", BLUE);
        float y = TABLE_TOP + 16;
        for (var i : items) {
            text(cs, F, 8.5f, X_COD, y, "-", Color.BLACK);
            text(cs, FB, 8.5f, X_DESC, y, fit(FB, 8.5f, i.productName(), X_QTY_R - 52 - X_DESC), Color.BLACK);
            textR(cs, F, 8.5f, X_QTY_R, y, String.valueOf(i.qty()), Color.BLACK);
            textR(cs, F, 8.5f, X_PRICE_R, y, CLP.format(i.price()), Color.BLACK);
            textR(cs, F, 8.5f, X_VAL_R, y, CLP.format(i.qty() * i.price()), Color.BLACK);
            y += ROW_H;
        }
    }

    private static void footer(PDPageContentStream cs, InvoiceCommand c, long neto, long iva) throws IOException {
        // totales
        float tx = 380, ty = 600;
        strokeRect(cs, tx, ty, R - tx, 52, Color.BLACK, 1.5f);
        String[][] tot = {{"MONTO NETO", "$", CLP.format(neto)}, {"I.V.A. 19%", "$", CLP.format(iva)}, {"TOTAL", "$", CLP.format(c.total())}};
        float y = ty + 14;
        for (var t : tot) {
            var font = t[0].equals("TOTAL") ? FB : F;
            text(cs, font, 8, tx + 8, y, t[0], BLUE);
            text(cs, font, 8, tx + 82, y, t[1], Color.BLACK);
            textR(cs, font, 9, R - 8, y, t[2], Color.BLACK);
            y += 15;
        }
        text(cs, FI, 7, tx, ty + 64, "Precios con IVA incluido.", Color.GRAY);

        // timbre simulado (patrón pseudoaleatorio fijo por pedido)
        float bx = L + 2, by = 600, bw = 170, bh = 60;
        var rnd = new java.util.Random(c.orderId().hashCode());
        cs.setNonStrokingColor(Color.BLACK);
        for (float x = bx; x < bx + bw; ) {
            float w = 1 + rnd.nextInt(3);
            if (rnd.nextInt(5) != 0) for (float yy = by; yy < by + bh; yy += 3) {
                if (rnd.nextInt(4) != 0) cs.addRect(x, H - yy - 3, w, 3);
            }
            x += w + 1;
        }
        cs.fill();
        text(cs, F, 7, bx + 20, by + bh + 10, "Timbre Electrónico SII (SIMULADO)", Color.BLACK);
        text(cs, F, 7, bx + 10, by + bh + 19, "Res.0 de 2005 Verifique documento:", Color.BLACK);
        text(cs, F, 7, bx + 40, by + bh + 28, "www.sii.cl", Color.BLACK);

        // acuse de recibo
        float ay = 702;
        strokeRect(cs, L, ay, R - L, 62, Color.BLACK, 0.8f);
        text(cs, F, 7.5f, L + 4, ay + 12, "NOMBRE: ______________________________   R.U.T.: _______________   FECHA: ____________   RECINTO: _______________", Color.BLACK);
        text(cs, F, 7.5f, L + 4, ay + 24, "FIRMA: _______________________", Color.BLACK);
        text(cs, FI, 6.5f, L + 4, ay + 38, "\"El acuse de recibo que se declara en este acto, de acuerdo a lo dispuesto en la letra b) del Art. 4°, y la letra c) del Art. 5° de la Ley 19.983,", Color.BLACK);
        text(cs, FI, 6.5f, L + 4, ay + 47, "acredita que la entrega de mercaderías o servicio(s) prestado(s) ha(n) sido recibido(s)\"", Color.BLACK);
        textR(cs, FB, 8, R, ay + 76, "CEDIBLE", RED);
    }

    /** Folio estable derivado del id del pedido (simulado). */
    static long folio(String orderId) {
        return 1000 + Math.floorMod(orderId.hashCode(), 900_000);
    }

    // ---- helpers de dibujo: y se mide desde el borde superior de la página ----

    private static String clean(String s) {
        var b = new StringBuilder();
        for (char ch : (s == null ? "" : s).toCharArray()) b.append(ch >= 32 && ch < 256 ? ch : '?');
        return b.toString();
    }

    private static float width(PDType1Font f, float size, String s) throws IOException {
        return f.getStringWidth(s) / 1000 * size;
    }

    private static String fit(PDType1Font f, float size, String s, float max) throws IOException {
        s = clean(s);
        if (width(f, size, s) <= max) return s;
        while (s.length() > 1 && width(f, size, s + "...") > max) s = s.substring(0, s.length() - 1);
        return s + "...";
    }

    private static void text(PDPageContentStream cs, PDType1Font f, float size, float x, float y, String s, Color color) throws IOException {
        cs.beginText();
        cs.setNonStrokingColor(color);
        cs.setFont(f, size);
        cs.newLineAtOffset(x, H - y);
        cs.showText(clean(s));
        cs.endText();
    }

    private static void textR(PDPageContentStream cs, PDType1Font f, float size, float xRight, float y, String s, Color color) throws IOException {
        text(cs, f, size, xRight - width(f, size, clean(s)), y, s, color);
    }

    private static void textC(PDPageContentStream cs, PDType1Font f, float size, float xCenter, float y, String s, Color color) throws IOException {
        text(cs, f, size, xCenter - width(f, size, clean(s)) / 2, y, s, color);
    }

    private static void strokeRect(PDPageContentStream cs, float x, float top, float w, float h, Color color, float lw) throws IOException {
        cs.setStrokingColor(color);
        cs.setLineWidth(lw);
        cs.addRect(x, H - top - h, w, h);
        cs.stroke();
    }

    private static void fillRect(PDPageContentStream cs, float x, float top, float w, float h, Color color) throws IOException {
        cs.setNonStrokingColor(color);
        cs.addRect(x, H - top - h, w, h);
        cs.fill();
    }

    private static void line(PDPageContentStream cs, float x1, float y1, float x2, float y2) throws IOException {
        cs.setStrokingColor(Color.BLACK);
        cs.setLineWidth(0.8f);
        cs.moveTo(x1, H - y1);
        cs.lineTo(x2, H - y2);
        cs.stroke();
    }
}
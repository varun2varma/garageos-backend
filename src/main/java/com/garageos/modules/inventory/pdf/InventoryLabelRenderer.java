package com.garageos.modules.inventory.pdf;

import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.Image;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.Barcode;
import com.lowagie.text.pdf.Barcode128;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

/**
 * Code 128 rendering for inventory labels. A label carries the barcode, its human-readable value, the item name,
 * part number, unit and the garage code - never a price or a quantity. Pure functions (no Spring, no AWT toolkit,
 * no system fonts), so they work on a headless server.
 */
public final class InventoryLabelRenderer {

    /** A4 sheet: 3 columns x 8 rows (about 70 x 37 mm labels). */
    public static final int COLUMNS = 3;
    public static final int ROWS = 8;

    private static final float MARGIN_X = 14f;
    private static final float MARGIN_Y = 20f;

    private InventoryLabelRenderer() {
    }

    /** One printable label. */
    public record Label(String barcodeValue, String itemName, String partNumber, String unit, String garageCode) {
    }

    /** PNG of the bars only (the app shows the value as text below it). */
    public static byte[] barcodePng(String value) {

        byte[] bars = Barcode128.getBarsCode128Raw(Barcode128.getRawText(value, false));

        int moduleWidth = 3;
        int quiet = 10 * moduleWidth;
        int height = 120;

        int modules = 0;
        for (byte b : bars) {
            modules += b;
        }

        int width = quiet * 2 + modules * moduleWidth;

        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_BYTE_BINARY);
        Graphics2D g = image.createGraphics();

        try {
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, width, height);
            g.setColor(Color.BLACK);

            int x = quiet;
            for (int i = 0; i < bars.length; i++) {
                int w = bars[i] * moduleWidth;
                if (i % 2 == 0) {
                    g.fillRect(x, 0, w, height);
                }
                x += w;
            }
        } finally {
            g.dispose();
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();

        try {
            ImageIO.write(image, "png", out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }

        return out.toByteArray();
    }

    /** A4 label sheet; each label is repeated {@code copies} times, in order. */
    public static byte[] labelsPdf(List<Label> labels, int copies) {

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, MARGIN_X, MARGIN_X, MARGIN_Y, MARGIN_Y);

        try {
            PdfWriter writer = PdfWriter.getInstance(document, out);
            document.addTitle("GarageST inventory labels");
            document.open();

            PdfContentByte cb = writer.getDirectContent();

            float cellHeight = (PageSize.A4.getHeight() - 2 * MARGIN_Y) / ROWS;

            PdfPTable table = new PdfPTable(COLUMNS);
            table.setWidthPercentage(100);

            Font nameFont = new Font(Font.HELVETICA, 8, Font.BOLD);
            Font metaFont = new Font(Font.HELVETICA, 6.5f, Font.NORMAL);

            int count = 0;

            for (Label label : labels) {
                for (int c = 0; c < copies; c++) {
                    table.addCell(labelCell(cb, label, cellHeight, nameFont, metaFont));
                    count++;
                }
            }

            int remainder = count % COLUMNS;

            if (remainder != 0) {
                for (int i = remainder; i < COLUMNS; i++) {
                    PdfPCell empty = new PdfPCell(new Phrase(""));
                    empty.setBorder(Rectangle.NO_BORDER);
                    empty.setFixedHeight(cellHeight);
                    table.addCell(empty);
                }
            }

            document.add(table);
            document.close();

        } catch (Exception e) {
            throw new IllegalStateException("Could not render inventory labels.", e);
        }

        return out.toByteArray();
    }

    private static PdfPCell labelCell(
            PdfContentByte cb, Label label, float height, Font nameFont, Font metaFont) {

        Barcode128 code = new Barcode128();
        code.setCodeType(Barcode.CODE128);
        code.setCode(label.barcodeValue());
        code.setBarHeight(30f);
        code.setX(0.9f);
        code.setSize(7f);

        Image barcode = code.createImageWithBarcode(cb, Color.BLACK, Color.BLACK);
        barcode.setAlignment(Element.ALIGN_CENTER);

        PdfPCell cell = new PdfPCell();
        cell.setFixedHeight(height);
        cell.setPadding(5f);
        cell.setBorderColor(new Color(0xDD, 0xDD, 0xDD));
        cell.setBorderWidth(0.3f);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);

        Paragraph name = new Paragraph(truncate(label.itemName(), 38), nameFont);
        name.setAlignment(Element.ALIGN_CENTER);
        cell.addElement(name);

        cell.addElement(barcode);

        StringBuilder meta = new StringBuilder();
        if (label.partNumber() != null && !label.partNumber().isBlank()) {
            meta.append("PN ").append(truncate(label.partNumber(), 24));
        }
        if (label.unit() != null && !label.unit().isBlank()) {
            if (!meta.isEmpty()) {
                meta.append("  ·  ");
            }
            meta.append(label.unit());
        }
        if (label.garageCode() != null && !label.garageCode().isBlank()) {
            if (!meta.isEmpty()) {
                meta.append("  ·  ");
            }
            meta.append(label.garageCode());
        }

        Paragraph metaLine = new Paragraph(meta.toString(), metaFont);
        metaLine.setAlignment(Element.ALIGN_CENTER);
        cell.addElement(metaLine);

        return cell;
    }

    private static String truncate(String value, int max) {

        if (value == null) {
            return "";
        }

        return value.length() <= max ? value : value.substring(0, max - 1) + "…";
    }
}

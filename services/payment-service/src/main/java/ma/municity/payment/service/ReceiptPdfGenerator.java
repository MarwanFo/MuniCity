package ma.municity.payment.service;

import com.lowagie.text.Document;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import ma.municity.payment.model.PaymentTransaction;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public final class ReceiptPdfGenerator {

    private static final ZoneId CASABLANCA = ZoneId.of("Africa/Casablanca");
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private ReceiptPdfGenerator() {
    }

    public static byte[] generate(PaymentTransaction tx) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 48, 48, 48, 48);
            PdfWriter.getInstance(doc, out);
            doc.open();

            Font brandFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, new Color(7, 91, 78));
            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 14, new Color(24, 61, 55));
            Font labelFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, new Color(83, 107, 102));
            Font valueFont = FontFactory.getFont(FontFactory.HELVETICA, 11, new Color(24, 61, 55));

            doc.add(new Paragraph("MuniCity · Régie municipale", brandFont));
            doc.add(new Paragraph("Quittance officielle de paiement", titleFont));
            doc.add(new Paragraph(" "));

            PdfPTable table = new PdfPTable(2);
            table.setWidthPercentage(100);
            addRow(table, "Numéro de quittance", tx.getReceiptNumber(), labelFont, valueFont);
            addRow(table, "Identifiant de paiement", tx.getPaymentId(), labelFont, valueFont);
            addRow(table, "Référence dossier / avis", tx.getReferenceId(), labelFont, valueFont);
            addRow(table, "Identifiant citoyen", tx.getCitizenId(), labelFont, valueFont);
            addRow(table, "Montant réglé", tx.getAmountMad().toPlainString() + " " + tx.getCurrency(), labelFont, valueFont);
            addRow(table, "Mode de paiement", tx.getMethod().name(), labelFont, valueFont);
            addRow(table, "Statut", tx.getStatus().name(), labelFont, valueFont);
            String paidDate = tx.getPaidAt() != null
                    ? DT_FMT.format(tx.getPaidAt().atZoneSameInstant(CASABLANCA)) + " (Maroc)"
                    : "-";
            addRow(table, "Date d'encaissement", paidDate, labelFont, valueFont);

            doc.add(table);
            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Erreur de génération de la quittance PDF", ex);
        }
    }

    private static void addRow(PdfPTable table, String label, String value, Font labelFont, Font valueFont) {
        PdfPCell c1 = new PdfPCell(new Phrase(label, labelFont));
        c1.setPadding(8);
        PdfPCell c2 = new PdfPCell(new Phrase(value != null ? value : "-", valueFont));
        c2.setPadding(8);
        table.addCell(c1);
        table.addCell(c2);
    }
}


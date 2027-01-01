package ma.municity.service;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class FormatPieceTest {
    static byte[] image(String format) throws IOException {
        var sortie = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(new BufferedImage(20, 10, BufferedImage.TYPE_INT_RGB), format, sortie));
        return sortie.toByteArray();
    }

    @Test
    void litDesDocumentsValides() throws Exception {
        var pdf = new ByteArrayOutputStream();
        try (var document = new PDDocument()) {
            document.addPage(new PDPage());
            document.save(pdf);
        }
        assertEquals(FormatPiece.PDF, FormatPiece.verifier("extrait.PDF", "application/pdf", pdf.toByteArray()));
        assertEquals(FormatPiece.JPG, FormatPiece.verifier("photo.jpeg", "image/jpeg", image("jpg")));
        assertEquals(FormatPiece.PNG, FormatPiece.verifier("image.png", "image/png", image("png")));
    }

    @Test
    void refuseImitationsEtExtensionsIncoherentes() throws Exception {
        byte[] png = image("png");
        for (byte[] faux : new byte[][]{"%PDF-1.7\nnon valide\n%%EOF".getBytes(), png, new byte[0]}) {
            PieceRefusee refus = assertThrows(PieceRefusee.class,
                    () -> FormatPiece.verifier("faux.pdf", "application/pdf", faux));
            assertEquals(415, refus.statut());
        }
        assertThrows(PieceRefusee.class, () -> FormatPiece.verifier("a.png", "image/jpeg", png));
        assertThrows(PieceRefusee.class, () -> FormatPiece.verifier("a.jpg", "image/jpeg", png));
        assertThrows(PieceRefusee.class, () -> FormatPiece.verifier("a.png.exe", "image/png", png));
        assertThrows(PieceRefusee.class, () -> FormatPiece.verifier("a.png", "image/png",
                Arrays.copyOf(png, png.length - 1)));
    }
}

package ma.municity.service;

import org.apache.pdfbox.io.RandomAccessReadBuffer;
import org.apache.pdfbox.pdfparser.PDFParser;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;

enum FormatPiece {
    PDF("application/pdf", "pdf"), JPG("image/jpeg", "jpg"), PNG("image/png", "png");

    final String mime;
    final String extension;

    FormatPiece(String mime, String extension) {
        this.mime = mime;
        this.extension = extension;
    }

    static FormatPiece stocke(String mime) {
        for (FormatPiece format : values()) {
            if (format.mime.equals(mime)) return format;
        }
        throw PieceRefusee.indisponible();
    }

    static FormatPiece verifier(String nom, String mime, byte[] donnees) {
        if (nom == null || nom.isBlank() || mime == null || donnees.length == 0) throw invalide();
        String fichier = nom.toLowerCase(Locale.ROOT);
        FormatPiece format;
        if (fichier.endsWith(".pdf")) format = PDF;
        else if (fichier.endsWith(".jpg") || fichier.endsWith(".jpeg")) format = JPG;
        else if (fichier.endsWith(".png")) format = PNG;
        else throw invalide();

        if (!format.mime.equalsIgnoreCase(mime)) throw invalide();
        try {
            if (format == PDF ? pdfValide(donnees) : format.imageValide(donnees)) return format;
        } catch (IOException | RuntimeException e) {
            throw invalide();
        }
        throw invalide();
    }

    private static boolean pdfValide(byte[] donnees) throws IOException {
        if (donnees.length < 10 || !new String(donnees, 0, 5, StandardCharsets.US_ASCII).equals("%PDF-")) {
            return false;
        }
        int fin = donnees.length;
        while (fin > 5 && Character.isWhitespace(donnees[fin - 1])) fin--;
        if (!new String(donnees, fin - 5, 5, StandardCharsets.US_ASCII).equals("%%EOF")) return false;
        try (var source = new RandomAccessReadBuffer(donnees);
             var document = new PDFParser(source).parse(false)) {
            return !document.isEncrypted() && document.getNumberOfPages() > 0
                    && document.getPage(0) != null;
        }
    }

    private boolean imageValide(byte[] donnees) throws IOException {
        byte[] fin = this == PNG ? new byte[]{0, 0, 0, 0, 'I', 'E', 'N', 'D', -82, 66, 96, -126}
                : new byte[]{-1, -39};
        if (donnees.length < fin.length || !Arrays.equals(donnees, donnees.length - fin.length,
                donnees.length, fin, 0, fin.length)) return false;

        try (var flux = new MemoryCacheImageInputStream(new ByteArrayInputStream(donnees))) {
            var lecteurs = ImageIO.getImageReaders(flux);
            if (!lecteurs.hasNext()) return false;
            var lecteur = lecteurs.next();
            try {
                if (!lecteur.getFormatName().equalsIgnoreCase(this == PNG ? "PNG" : "JPEG")) return false;
                lecteur.setInput(flux, true, true);
                int largeur = lecteur.getWidth(0);
                int hauteur = lecteur.getHeight(0);
                if (largeur <= 0 || hauteur <= 0 || (long) largeur * hauteur > 100_000_000L) return false;
                // Lire le flux sans allouer toute la photo en mémoire.
                int pas = 1 + Math.max(largeur, hauteur) / 2048;
                var options = lecteur.getDefaultReadParam();
                options.setSourceSubsampling(pas, pas, 0, 0);
                return lecteur.read(0, options) != null;
            } finally {
                lecteur.dispose();
            }
        }
    }

    private static PieceRefusee invalide() {
        return new PieceRefusee(415, "Le contenu, le format et le type annoncé doivent correspondre (PDF, JPG ou PNG).");
    }
}

package ma.municity.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.qrcode.QRCodeWriter;
import org.apache.pdfbox.pdmodel.*;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

final class DocumentPdf {
    record Donnees(String numero, String emission, String annexe, String titulaire, String demarche,
                   String dossier, String signataire, String signature, String verification) {}

    private static final Color VERT = new Color(8,98,84);
    private static final Color ENCRE = new Color(24,61,55);
    private final PDPageContentStream page;
    private final PDType0Font police;

    private DocumentPdf(PDPageContentStream page, PDType0Font police) {
        this.page=page;
        this.police=police;
    }

    static byte[] produire(Donnees d) {
        try (var pdf=new PDDocument();
             var source=DocumentPdf.class.getResourceAsStream("/org/apache/pdfbox/resources/ttf/LiberationSans-Regular.ttf");
             var sortie=new ByteArrayOutputStream()) {
            var feuille=new PDPage(PDRectangle.A4);
            pdf.addPage(feuille);
            pdf.getDocumentInformation().setTitle("MuniCity · "+d.numero());
            var font=PDType0Font.load(pdf,source);
            try (var flux=new PDPageContentStream(pdf,feuille)) {
                new DocumentPdf(flux,font).dessiner(d);
            }
            pdf.save(sortie);
            return sortie.toByteArray();
        } catch (IOException | com.google.zxing.WriterException | IllegalArgumentException e) {
            throw new PieceRefusee(503,"Génération du PDF indisponible.");
        }
    }

    private void texte(String valeur,float x,float y,float taille,Color couleur) throws IOException {
        page.setNonStrokingColor(couleur);
        page.beginText();
        page.setFont(police,taille);
        page.newLineAtOffset(x,y);
        page.showText(valeur);
        page.endText();
    }

    private void champ(String titre,String valeur,int y) throws IOException {
        texte(titre,48,y,10,VERT);
        String suite=valeur.strip().replaceAll("\\s+"," ");
        float taille=13;
        while (taille>9 && police.getStringWidth(suite)*taille/1000>960) taille--;
        while (!suite.isEmpty()) {
            int fin=suite.length();
            while (fin>0 && police.getStringWidth(suite.substring(0,fin))*taille/1000>495) fin--;
            if (fin==0) throw new IOException("Valeur non imprimable");
            if (fin<suite.length() && suite.lastIndexOf(' ',fin)>fin*0.8) fin=suite.lastIndexOf(' ',fin);
            y-=17;
            texte(suite.substring(0,fin),48,y,taille,ENCRE);
            suite=suite.substring(fin).stripLeading();
        }
    }

    private void dessiner(Donnees d) throws IOException,com.google.zxing.WriterException {
        page.setNonStrokingColor(VERT);
        page.addRect(0,746,596,96);
        page.fill();
        texte("MuniCity",48,788,27,Color.WHITE);
        texte("N° "+d.numero(),353,789,14,Color.WHITE);
        texte("Document municipal",48,690,28,ENCRE);
        texte("Délivré le "+d.emission()+"   /   Dossier "+d.dossier(),48,663,10,VERT);
        champ("DÉMARCHE",d.demarche(),617);
        champ("TITULAIRE",d.titulaire(),529);
        champ("ANNEXE",d.annexe(),441);
        champ("SIGNATAIRE DE LA DÉCISION",d.signataire(),353);
        texte("Accord signé le "+d.signature(),48,269,12,ENCRE);
        page.setNonStrokingColor(new Color(232,245,240));
        page.addRect(40,55,515,168);
        page.fill();
        texte("Vérifier le document",60,168,18,VERT);
        texte("Scannez le code et comparez le numéro",60,139,12,ENCRE);
        texte("et la date avec le registre municipal.",60,121,12,ENCRE);
        texte("Les données personnelles restent privées.",60,87,10,ENCRE);
        var qr=new QRCodeWriter().encode(d.verification(),BarcodeFormat.QR_CODE,1,1);
        float unite=144f/qr.getWidth();
        page.setNonStrokingColor(Color.WHITE);
        page.addRect(397,67,144,144);
        page.fill();
        page.setNonStrokingColor(Color.BLACK);
        for (int y=0;y<qr.getHeight();y++) {
            for (int x=0;x<qr.getWidth();x++) {
                if (qr.get(x,y)) page.addRect(397+x*unite,211-(y+1)*unite,unite,unite);
            }
        }
        page.fill();
    }
}

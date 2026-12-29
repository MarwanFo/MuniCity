package ma.municity.service;

import ma.municity.dto.Justificatifs.Telechargement;
import ma.municity.service.ParcoursService.Fichier;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DocumentTelechargeTest {
    @Test
    void leFichierConserveSaValeurApresModificationDesTableauxExternes() {
        byte[] original = {10, 20};
        var fichier = new Fichier("MC-1", original);
        original[0] = 0;
        fichier.contenu()[1] = 0;
        var copie = new Fichier("MC-1", new byte[]{10, 20});
        assertEquals(copie, fichier);
        assertEquals(copie.hashCode(), fichier.hashCode());
        assertNotEquals(new Fichier("MC-2", copie.contenu()), fichier);
        assertNotEquals(new Fichier("MC-1", new byte[]{10}), fichier);
        assertTrue(fichier.toString().contains("2 octets"));
    }

    @Test
    void leTelechargementCompareLeFormatEtLeContenuSansExposerLesOctets() {
        byte[] original = {10, 20};
        var document = new Telechargement("image/png", "png", original);
        original[0] = 0;
        document.contenu()[1] = 0;
        var copie = new Telechargement("image/png", "png", new byte[]{10, 20});
        assertEquals(copie, document);
        assertEquals(copie.hashCode(), document.hashCode());
        assertNotEquals(new Telechargement("image/jpeg", "png", copie.contenu()), document);
        assertNotEquals(new Telechargement("image/png", "jpg", copie.contenu()), document);
        assertNotEquals(new Telechargement("image/png", "png", new byte[]{10}), document);
        assertTrue(document.toString().contains("2 octets"));
    }
}

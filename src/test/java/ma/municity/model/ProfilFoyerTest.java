package ma.municity.model;

import ma.municity.dto.ProfilCitoyen;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ProfilFoyerTest {
    @Test
    void rattacherEtArchiverUnProfilNormalise() {
        var citoyen = new Citoyen("test", "test@example.invalid");
        var profil = new ProfilCitoyen(" Amal ", "Test", "ab123", "Rue A", "Rabat", "10000", "1", "2");
        assertTrue(profil.erreurs().isEmpty());
        citoyen.modifier(profil);
        assertEquals(profil, citoyen.profil());
        assertEquals("AB123", citoyen.profil().cin());
        assertFalse(citoyen.estArchive());
        citoyen.archiver();
        assertTrue(citoyen.estArchive());
    }

    @Test
    void refuserLesProfilsIncompletsOuSansMembre() {
        var profil = new ProfilCitoyen(null, "", "-", "Rue A", "Rabat", "1000", "0", "0");
        assertTrue(profil.erreurs().keySet().containsAll(
                java.util.Set.of("prenom", "nom", "cin", "codePostal", "adultes")));
    }
}

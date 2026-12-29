package ma.municity.dto;

import java.math.BigDecimal;
import java.util.List;

// Les accesseurs JavaBeans rendent le DTO lisible par l'EL des JSP Jakarta EE 10.
public record FicheDemarche(String code, String libelle, String codeService, String service,
                            int delaiJours, BigDecimal fraisMad,
                            List<String> obligatoires, List<String> facultatives) {

    public FicheDemarche {
        obligatoires = List.copyOf(obligatoires);
        facultatives = List.copyOf(facultatives);
    }

    public String getCode() { return code; }
    public String getLibelle() { return libelle; }
    public String getCodeService() { return codeService; }
    public String getService() { return service; }
    public int getDelaiJours() { return delaiJours; }
    public BigDecimal getFraisMad() { return fraisMad; }
    public boolean isGratuite() { return fraisMad.signum() == 0; }
    public List<String> getObligatoires() { return obligatoires; }
    public List<String> getFacultatives() { return facultatives; }
}

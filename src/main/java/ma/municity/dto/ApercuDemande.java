package ma.municity.dto;

import java.math.BigDecimal;

// Aucune entité, donnée de foyer ou pièce jointe ne sort de l'EJB.
public record ApercuDemande(String numero, String demarche, String statut, BigDecimal frais) {}

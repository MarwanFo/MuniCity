package ma.municity.dto;

import java.util.Map;

public record TableauBord(Map<String, Long> demandesParStatut, long agentsActifs,
                          long interventions, long pieces, long derogationsEnAttente,
                          long evenementsNonPublies) {
    public TableauBord {
        demandesParStatut = Map.copyOf(demandesParStatut);
    }
}

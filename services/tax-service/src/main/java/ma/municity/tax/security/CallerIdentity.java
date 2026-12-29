package ma.municity.tax.security;

import jakarta.servlet.http.HttpServletRequest;
import ma.municity.tax.service.TaxServiceException;
import org.springframework.http.HttpStatus;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Représente l'identité vérifiée propagée par la Gateway (B08).
 */
public record CallerIdentity(String sub, String citizenId, Set<String> roles) {

    private static final Set<String> STAFF_ROLES = Set.of(
            "ADMIN", "INSTRUCTEUR", "RESPONSABLE_SERVICE", "REGISSEUR", "SERVICE_INTERNE");

    public static CallerIdentity fromRequest(HttpServletRequest request) {
        String rolesHeader = request.getHeader("X-Auth-Roles");
        if (rolesHeader == null || rolesHeader.isBlank()) {
            throw new TaxServiceException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                    "Authentification requise.");
        }
        Set<String> roles = Arrays.stream(rolesHeader.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toSet());
        if (roles.isEmpty()) {
            throw new TaxServiceException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                    "Authentification requise.");
        }
        return new CallerIdentity(
                request.getHeader("X-Auth-Sub"),
                request.getHeader("X-Auth-Citizen-Id"),
                roles
        );
    }

    public boolean isStaff() {
        return roles.stream().anyMatch(STAFF_ROLES::contains);
    }

    public boolean canManageTaxes() {
        return roles.contains("ADMIN") || roles.contains("SERVICE_INTERNE");
    }

    public void requireCanReadCitizen(String targetCitizenId) {
        if (isStaff()) {
            return;
        }
        if (roles.contains("CITOYEN") && citizenId != null && citizenId.equals(targetCitizenId)) {
            return;
        }
        throw new TaxServiceException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                "Accès interdit aux données fiscales d'un autre foyer.");
    }
}


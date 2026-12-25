package ma.municity.payment.security;

import jakarta.servlet.http.HttpServletRequest;
import ma.municity.payment.service.PaymentServiceException;
import org.springframework.http.HttpStatus;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

public record CallerIdentity(String sub, String citizenId, Set<String> roles) {

    public static CallerIdentity fromRequest(HttpServletRequest request) {
        String rolesHeader = request.getHeader("X-Auth-Roles");
        if (rolesHeader == null || rolesHeader.isBlank()) {
            throw new PaymentServiceException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                    "Authentification requise.");
        }
        Set<String> roles = Arrays.stream(rolesHeader.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toSet());
        if (roles.isEmpty()) {
            throw new PaymentServiceException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                    "Authentification requise.");
        }
        return new CallerIdentity(
                request.getHeader("X-Auth-Sub"),
                request.getHeader("X-Auth-Citizen-Id"),
                roles
        );
    }

    public boolean canReadPaymentsOf(String owner) {
        return isRegisseurOrStaff() || (roles.contains("CITOYEN") && owner != null
                && !owner.isBlank() && owner.equals(citizenId));
    }

    public boolean isRegisseurOrStaff() {
        return roles.contains("REGISSEUR") || roles.contains("ADMIN") || roles.contains("SERVICE_INTERNE");
    }
}


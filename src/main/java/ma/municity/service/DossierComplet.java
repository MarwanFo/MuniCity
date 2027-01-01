package ma.municity.service;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.Retention;
import java.lang.annotation.Target;
import java.time.LocalDate;
import java.util.List;

import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

@Target(TYPE)
@Retention(RUNTIME)
@Constraint(validatedBy = DossierComplet.Validation.class)
public @interface DossierComplet {
    String message() default "Une pièce obligatoire manque ou une pièce est périmée.";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};

    record Piece(String libelle, boolean obligatoire, boolean fournie, LocalDate expiration) {
        public String etat(LocalDate jour) {
            if (!fournie) return obligatoire ? "absente" : "facultative";
            return expiration != null && expiration.isBefore(jour) ? "expiree" : "valide";
        }
    }

    @DossierComplet
    record Controle(LocalDate jour, List<Piece> pieces) {}

    class Validation implements ConstraintValidator<DossierComplet, Controle> {
        @Override
        public boolean isValid(Controle controle, ConstraintValidatorContext contexte) {
            return controle.pieces().stream().noneMatch(p -> switch (p.etat(controle.jour())) {
                case "absente", "expiree" -> true;
                default -> false;
            });
        }
    }
}

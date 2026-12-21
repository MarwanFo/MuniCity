package ma.municity.model;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

@Embeddable
public class ExigencePiece {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "type_piece_id")
    private TypePiece typePiece;

    @Column(nullable = false)
    private boolean obligatoire;

    public String getLibelle() {
        return typePiece.getLibelle();
    }

    public boolean isObligatoire() {
        return obligatoire;
    }
}

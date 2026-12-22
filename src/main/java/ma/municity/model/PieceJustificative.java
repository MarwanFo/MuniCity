package ma.municity.model;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "piece_justificative")
public class PieceJustificative {
    @Id private UUID id;
    @ManyToOne(fetch = FetchType.LAZY) private Demande demande;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "type_piece_id") private TypePiece typePiece;
    @Column(name = "taille_octets") private int tailleOctets;
    private String mime;
}

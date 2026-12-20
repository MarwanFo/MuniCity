-- Une ligne par fait métier. L'identifiant et le contenu restent stables lors d'un rejeu.
CREATE TABLE evenement_sortant (
    id uuid PRIMARY KEY,
    type varchar(80) NOT NULL,
    contenu_json jsonb NOT NULL,
    cree_le timestamptz NOT NULL DEFAULT now(),
    publie_le timestamptz,
    tentatives integer NOT NULL DEFAULT 0 CHECK (tentatives >= 0),
    prochaine_tentative timestamptz NOT NULL DEFAULT now(),
    CHECK (contenu_json ->> 'eventId' = id::text AND contenu_json ->> 'type' = type)
);

CREATE UNIQUE INDEX uq_reservation_publiee
    ON evenement_sortant ((contenu_json ->> 'appointmentId'))
    WHERE type = 'AppointmentBooked';

CREATE INDEX ix_evenement_a_publier
    ON evenement_sortant (prochaine_tentative, cree_le, id)
    WHERE publie_le IS NULL;

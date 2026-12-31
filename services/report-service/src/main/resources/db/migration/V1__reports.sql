CREATE TABLE report (
    id uuid PRIMARY KEY,
    citizen_id varchar(128) NOT NULL,
    category varchar(16) NOT NULL CHECK (category IN ('VOIRIE','ECLAIRAGE','PROPRETE')),
    description varchar(2000) NOT NULL,
    latitude numeric(9,6) NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude numeric(9,6) NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    priority varchar(16) NOT NULL CHECK (priority IN ('NORMALE','URGENTE')),
    status varchar(16) NOT NULL CHECK (status IN ('SIGNALE','QUALIFIE','AFFECTE','RESOLU','CLOTURE')),
    assigned_to varchar(128),
    photo_type varchar(32),
    photo_path varchar(255),
    created_at timestamp with time zone NOT NULL DEFAULT now(),
    updated_at timestamp with time zone NOT NULL DEFAULT now()
);
CREATE INDEX report_citizen_created ON report(citizen_id,created_at DESC);
CREATE INDEX report_assignee_status ON report(assigned_to,status);
CREATE INDEX report_location_created ON report(latitude,longitude,created_at);
CREATE TABLE report_event (
    id bigserial PRIMARY KEY,
    report_id uuid NOT NULL REFERENCES report(id),
    actor varchar(128) NOT NULL,
    from_status varchar(16),
    to_status varchar(16) NOT NULL,
    created_at timestamp with time zone NOT NULL DEFAULT now()
);
CREATE TABLE report_outbox (
    report_id uuid PRIMARY KEY REFERENCES report(id),
    created_at timestamp with time zone NOT NULL DEFAULT now(),
    sent_at timestamp with time zone
);
CREATE TABLE report_alert (
    report_id uuid PRIMARY KEY REFERENCES report(id),
    created_at timestamp with time zone NOT NULL DEFAULT now(),
    sent_at timestamp with time zone
);

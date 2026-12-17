-- Módulo 8: rede pública de saúde (com localização PostGIS).
CREATE TABLE health_units (
    id            UUID             PRIMARY KEY DEFAULT gen_random_uuid(),
    cnes          VARCHAR(7)       UNIQUE,
    name          VARCHAR(160)     NOT NULL,
    unit_type     VARCHAR(20)      NOT NULL CHECK (unit_type IN ('UBS', 'CAPS', 'CAPS_AD', 'CAPS_IJ', 'UPA', 'HOSPITAL')),
    municipality  VARCHAR(120)     NOT NULL,
    state         VARCHAR(2)       NOT NULL,
    address       VARCHAR(255)     NOT NULL,
    phone         VARCHAR(30),
    opening_hours VARCHAR(120),
    latitude      DOUBLE PRECISION NOT NULL CHECK (latitude BETWEEN -90 AND 90),
    longitude     DOUBLE PRECISION NOT NULL CHECK (longitude BETWEEN -180 AND 180),
    -- Mantida pelo gatilho abaixo a partir de latitude/longitude; a aplicação não escreve nela.
    location      GEOGRAPHY(Point, 4326) NOT NULL,
    active        BOOLEAN          NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ      NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ      NOT NULL DEFAULT now()
);

CREATE TABLE health_unit_services (
    health_unit_id UUID         NOT NULL REFERENCES health_units (id) ON DELETE CASCADE,
    service        VARCHAR(120) NOT NULL,
    PRIMARY KEY (health_unit_id, service)
);

CREATE INDEX ix_health_units_location ON health_units USING GIST (location);
CREATE INDEX ix_health_units_municipality_type ON health_units (municipality, unit_type);

CREATE FUNCTION health_units_set_location() RETURNS trigger
    LANGUAGE plpgsql AS
$$
BEGIN
    NEW.location := ST_SetSRID(ST_MakePoint(NEW.longitude, NEW.latitude), 4326)::geography;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_health_units_location
    BEFORE INSERT OR UPDATE OF latitude, longitude ON health_units
    FOR EACH ROW EXECUTE FUNCTION health_units_set_location();

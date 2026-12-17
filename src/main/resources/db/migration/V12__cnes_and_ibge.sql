-- Rede SUS com dados oficiais: estabelecimentos do CNES (Ministério da Saúde) e malhas do IBGE.
-- Os dados chegam sob demanda, por município, e ficam em cache local com data de atualização.

-- Origem de cada unidade. As já existentes (seed local) são fictícias.
ALTER TABLE health_units
    ADD COLUMN source            VARCHAR(20) NOT NULL DEFAULT 'DEMONSTRACAO' CHECK (source IN ('CNES', 'DEMONSTRACAO')),
    ADD COLUMN municipality_code INTEGER,
    ADD COLUMN cnes_type_code    SMALLINT,
    ADD COLUMN source_updated_on DATE,
    -- O CNES às vezes grava várias unidades de bairros diferentes num mesmo ponto genérico.
    -- Essas ficam fora da busca por proximidade e do mapa, mas aparecem na lista do município com aviso.
    ADD COLUMN location_approximate BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX ix_health_units_source_municipality ON health_units (source, municipality_code);

-- Limites dos estados (IBGE), para saber em que estado está um ponto.
CREATE TABLE geo_states (
    code      SMALLINT    PRIMARY KEY,
    uf        CHAR(2)     NOT NULL UNIQUE,
    boundary  GEOMETRY(MultiPolygon, 4326) NOT NULL,
    loaded_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_geo_states_boundary ON geo_states USING GIST (boundary);

-- Limites e nomes dos municípios (IBGE). Código de 7 dígitos; o CNES usa os 6 primeiros.
CREATE TABLE geo_municipalities (
    code       INTEGER     PRIMARY KEY,
    name       VARCHAR(120) NOT NULL,
    state_code SMALLINT    NOT NULL,
    uf         CHAR(2)     NOT NULL,
    boundary   GEOMETRY(MultiPolygon, 4326) NOT NULL,
    loaded_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_geo_municipalities_boundary ON geo_municipalities USING GIST (boundary);
CREATE INDEX ix_geo_municipalities_uf_name ON geo_municipalities (uf, name);

-- Última sincronização de cada município com o CNES.
CREATE TABLE cnes_municipality_sync (
    municipality_code INTEGER     PRIMARY KEY,
    synced_at         TIMESTAMPTZ NOT NULL,
    units             INTEGER     NOT NULL,
    skipped           INTEGER     NOT NULL
);

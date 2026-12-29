-- ============================================================================
-- Lareira do Ninho - V2: Coleção Pokémon (schema sem seeds)
-- Inclui suporte a variantes (STANDARD / PARALLEL), imagem_url e
-- tabela de itens colecionáveis (Mini Tins, Figuras, Produtos Selados).
-- ============================================================================

CREATE TABLE IF NOT EXISTS colecoes_pokemon (
    id            BIGSERIAL    PRIMARY KEY,
    agregado_id   BIGINT       NOT NULL REFERENCES agregados(id),
    nome          VARCHAR(140) NOT NULL,
    codigo        VARCHAR(30),
    ano           INTEGER,
    total_cartas  INTEGER      NOT NULL DEFAULT 0,
    imagem_url    TEXT,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_colecao_total_cartas CHECK (total_cartas >= 0),
    CONSTRAINT uq_colecao_agregado_nome UNIQUE (agregado_id, nome)
);

CREATE TABLE IF NOT EXISTS cartas_pokemon (
    id                      BIGSERIAL     PRIMARY KEY,
    colecao_id              BIGINT        NOT NULL REFERENCES colecoes_pokemon(id) ON DELETE CASCADE,
    agregado_id             BIGINT        NOT NULL REFERENCES agregados(id),
    numero_carta            VARCHAR(30),
    nome                    VARCHAR(160)  NOT NULL,
    raridade                VARCHAR(60),
    idioma                  VARCHAR(20)   NOT NULL DEFAULT 'EN',
    estado                  VARCHAR(30)   NOT NULL DEFAULT 'NM',
    variante                VARCHAR(20)   NOT NULL DEFAULT 'STANDARD',
    quantidade              INTEGER       NOT NULL DEFAULT 0,
    preco_medio             NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    data_atualizacao_preco  TIMESTAMPTZ,
    imagem_url              TEXT,
    notas                   TEXT,
    created_at              TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_carta_quantidade CHECK (quantidade >= 0),
    CONSTRAINT chk_carta_preco_medio CHECK (preco_medio >= 0.00),
    CONSTRAINT chk_carta_variante CHECK (variante IN ('STANDARD', 'PARALLEL')),
    CONSTRAINT uq_carta_colecao_numero_variante UNIQUE (colecao_id, numero_carta, variante)
);

CREATE TABLE IF NOT EXISTS itens_colecao_pokemon (
    id            BIGSERIAL     PRIMARY KEY,
    agregado_id   BIGINT        NOT NULL REFERENCES agregados(id),
    tipo          VARCHAR(30)   NOT NULL, -- 'MINI_TIN', 'FIGURA', 'PRODUTO_SELADO'
    nome          VARCHAR(160)  NOT NULL,
    colecao_ref   VARCHAR(60),           -- ex.: '30TH EN', 'PBL EN', 'DLR EN', 'POR EN'
    idioma        VARCHAR(20)   NOT NULL DEFAULT 'EN',
    estado        VARCHAR(30)   NOT NULL DEFAULT 'SEALED', -- 'SEALED', 'OPENED', 'NM'
    quantidade    INTEGER       NOT NULL DEFAULT 1,
    preco_medio   NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    imagem_url    TEXT,
    notas         TEXT,
    created_at    TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_item_pokemon_qtd CHECK (quantidade >= 0),
    CONSTRAINT chk_item_pokemon_preco CHECK (preco_medio >= 0.00),
    CONSTRAINT chk_item_pokemon_tipo CHECK (tipo IN ('MINI_TIN', 'FIGURA', 'PRODUTO_SELADO'))
);

CREATE INDEX IF NOT EXISTS idx_colecoes_pokemon_agregado ON colecoes_pokemon(agregado_id);
CREATE INDEX IF NOT EXISTS idx_cartas_pokemon_agregado ON cartas_pokemon(agregado_id);
CREATE INDEX IF NOT EXISTS idx_cartas_pokemon_colecao ON cartas_pokemon(colecao_id);
CREATE INDEX IF NOT EXISTS idx_itens_pokemon_agregado ON itens_colecao_pokemon(agregado_id);
-- ============================================================================
-- Lareira do Ninho - V1: Schema Inicial (Agregado, Login, Contas, Poupança e Casa)
-- ============================================================================

-- 1. Agregado familiar (unidade central do casal)
CREATE TABLE agregados (
    id              BIGSERIAL PRIMARY KEY,
    nome            VARCHAR(120) NOT NULL DEFAULT 'Lareira do Ninho',
    regra_divisao   VARCHAR(20)  NOT NULL DEFAULT 'METADE', -- 'METADE' ou 'PROPORCIONAL'
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_agregado_divisao CHECK (regra_divisao IN ('METADE', 'PROPORCIONAL'))
);

-- 2. Utilizadores (autenticação gerida pelo servidor)
CREATE TABLE utilizadores (
    id                    BIGSERIAL PRIMARY KEY,
    agregado_id           BIGINT        NOT NULL REFERENCES agregados(id),
    nome                  VARCHAR(120)  NOT NULL,
    email                 VARCHAR(255)  NOT NULL UNIQUE,
    password_hash         VARCHAR(255)  NOT NULL,
    salario_base          NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    subsidio_alimentacao  NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    seguro_capitalizacao  NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    ativo                 BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at            TIMESTAMPTZ   NOT NULL DEFAULT NOW()
);

-- 3. Contas bancárias e ativos manuais (CGD, Revolut, Moey, Certificados de Aforro)
CREATE TABLE contas (
    id                 BIGSERIAL PRIMARY KEY,
    agregado_id        BIGINT        NOT NULL REFERENCES agregados(id),
    dono_id            BIGINT        REFERENCES utilizadores(id), -- NULL quando conjunta
    nome               VARCHAR(120)  NOT NULL,
    banco              VARCHAR(30)   NOT NULL DEFAULT 'OUTRO',      -- 'CGD', 'REVOLUT', 'MOEY', 'AFORRO', 'OUTRO'
    tipo               VARCHAR(30)   NOT NULL DEFAULT 'CORRENTE',   -- 'CORRENTE', 'POUPANCA', 'INVESTIMENTO', 'DINHEIRO'
    origem             VARCHAR(20)   NOT NULL DEFAULT 'IMPORTADA',  -- 'IMPORTADA', 'MANUAL'
    e_conjunta         BOOLEAN       NOT NULL DEFAULT FALSE,
    saldo_atual        NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    data_saldo_manual  TIMESTAMPTZ,
    visibilidade       VARCHAR(20)   NOT NULL DEFAULT 'PARTILHADO', -- 'PARTILHADO', 'SO_SALDO', 'OCULTO', 'OCULTO_ATE'
    visivel_apos       DATE,
    ativa              BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at         TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_conta_origem CHECK (origem IN ('IMPORTADA', 'MANUAL')),
    CONSTRAINT chk_conta_visibilidade CHECK (visibilidade IN ('PARTILHADO', 'SO_SALDO', 'OCULTO', 'OCULTO_ATE'))
);

-- 4. Categorias de receitas e despesas (com orçamento mensal e exceção para lazer/Pokémon/Roupa)
CREATE TABLE categorias (
    id                      BIGSERIAL PRIMARY KEY,
    agregado_id             BIGINT        REFERENCES agregados(id), -- NULL = categoria global padrão
    nome                    VARCHAR(100)  NOT NULL,
    tipo                    VARCHAR(20)   NOT NULL,                 -- 'DESPESA', 'RECEITA'
    orcamento_mensal        NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    excluir_alertas_desvio  BOOLEAN       NOT NULL DEFAULT FALSE,
    cor_hex                 VARCHAR(7)    NOT NULL DEFAULT '#94a3b8',
    CONSTRAINT chk_categoria_tipo CHECK (tipo IN ('DESPESA', 'RECEITA'))
);

-- 5. Transações (receitas, despesas e transferências entre contas com deduplicação)
CREATE TABLE transacoes (
    id                BIGSERIAL PRIMARY KEY,
    agregado_id       BIGINT        NOT NULL REFERENCES agregados(id),
    conta_id          BIGINT        NOT NULL REFERENCES contas(id),
    conta_destino_id  BIGINT        REFERENCES contas(id),          -- preenchido em TRANSFERENCIA
    categoria_id      BIGINT        REFERENCES categorias(id),
    pagador_id        BIGINT        REFERENCES utilizadores(id),
    tipo_movimento    VARCHAR(20)   NOT NULL,                       -- 'RECEITA', 'DESPESA', 'TRANSFERENCIA'
    valor             NUMERIC(12,2) NOT NULL,
    descricao         TEXT,
    data_transacao    TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    e_partilhado      BOOLEAN       NOT NULL DEFAULT TRUE,
    visibilidade      VARCHAR(20)   NOT NULL DEFAULT 'PARTILHADO',  -- 'PARTILHADO', 'OCULTO', 'OCULTO_ATE'
    visivel_apos      DATE,
    etiquetas         TEXT,                                         -- ex: 'paris,ferias'
    hash_importacao   VARCHAR(64)   UNIQUE,                         -- evita duplicados ao importar extratos
    created_at        TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_transacao_tipo CHECK (tipo_movimento IN ('RECEITA', 'DESPESA', 'TRANSFERENCIA')),
    CONSTRAINT chk_transacao_visibilidade CHECK (visibilidade IN ('PARTILHADO', 'OCULTO', 'OCULTO_ATE'))
);

-- 6. Despesas fixas e periódicas (para saldo real e mapa anual: IMI, seguros, etc.)
CREATE TABLE despesas_fixas (
    id                     BIGSERIAL PRIMARY KEY,
    agregado_id            BIGINT        NOT NULL REFERENCES agregados(id),
    conta_id               BIGINT        REFERENCES contas(id),
    categoria_id           BIGINT        REFERENCES categorias(id),
    descricao              VARCHAR(200)  NOT NULL,
    valor                  NUMERIC(12,2) NOT NULL,
    dia_previsto           INTEGER       NOT NULL DEFAULT 1,
    meses                  VARCHAR(50),                             -- NULL = todos os meses; ex: '5,11' para IMI
    data_ultimo_pagamento  DATE,
    ativa                  BOOLEAN       NOT NULL DEFAULT TRUE
);

-- 7. Cofres / Objetivos (pagar-se primeiro, entrada da casa, fundo de emergência, viagens)
CREATE TABLE cofres (
    id                   BIGSERIAL PRIMARY KEY,
    agregado_id          BIGINT        NOT NULL REFERENCES agregados(id),
    dono_id              BIGINT        REFERENCES utilizadores(id), -- NULL quando conjunto
    titulo               VARCHAR(120)  NOT NULL,
    tipo                 VARCHAR(30)   NOT NULL DEFAULT 'GERAL',    -- 'ENTRADA_CASA', 'EMERGENCIA', 'VIAGEM', 'GERAL'
    meta_valor           NUMERIC(12,2) NOT NULL,
    contribuicao_mensal  NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    dia_contribuicao     INTEGER       NOT NULL DEFAULT 1,
    e_conjunto           BOOLEAN       NOT NULL DEFAULT TRUE,
    icone                VARCHAR(16)   NOT NULL DEFAULT '🏠',
    created_at           TIMESTAMPTZ   NOT NULL DEFAULT NOW()
);

-- 8. Alocação de cofres por conta real (ex: parte dos Certificados de Aforro -> Entrada, parte -> Reserva)
CREATE TABLE cofre_alocacoes (
    id             BIGSERIAL PRIMARY KEY,
    cofre_id       BIGINT        NOT NULL REFERENCES cofres(id) ON DELETE CASCADE,
    conta_id       BIGINT        NOT NULL REFERENCES contas(id) ON DELETE CASCADE,
    valor_alocado  NUMERIC(12,2) NOT NULL DEFAULT 0.00,
    updated_at     TIMESTAMPTZ   NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_cofre_conta UNIQUE (cofre_id, conta_id)
);

-- 9. Meta da Casa em Braga
CREATE TABLE meta_casa (
    id                   BIGSERIAL PRIMARY KEY,
    agregado_id          BIGINT        NOT NULL UNIQUE REFERENCES agregados(id),
    cofre_id             BIGINT        REFERENCES cofres(id),
    preco_alvo           NUMERIC(12,2) NOT NULL,
    percentagem_entrada  NUMERIC(5,2)  NOT NULL DEFAULT 10.00,
    tipologia            VARCHAR(20),                               -- ex: 'T2', 'T3'
    zona                 VARCHAR(120)  NOT NULL DEFAULT 'Braga',
    data_alvo            DATE,
    updated_at           TIMESTAMPTZ   NOT NULL DEFAULT NOW()
);

-- 10. Parâmetros editáveis das regras de crédito, IMT e garantia pública (nunca fixos no código)
CREATE TABLE parametros_casa (
    id             BIGSERIAL PRIMARY KEY,
    agregado_id    BIGINT       NOT NULL REFERENCES agregados(id),
    chave          VARCHAR(80)  NOT NULL,
    valor          VARCHAR(255) NOT NULL,
    fonte          VARCHAR(255),
    verificado_em  DATE,
    notas          TEXT,
    CONSTRAINT uq_parametro_agregado_chave UNIQUE (agregado_id, chave)
);

-- ============================================================================
-- Índices para consultas frequentes (dashboard, mapa anual e importação)
-- ============================================================================
CREATE INDEX idx_utilizadores_agregado ON utilizadores(agregado_id);
CREATE INDEX idx_contas_agregado ON contas(agregado_id);
CREATE INDEX idx_transacoes_agregado_data ON transacoes(agregado_id, data_transacao DESC);
CREATE INDEX idx_transacoes_conta ON transacoes(conta_id);
CREATE INDEX idx_despesas_fixas_agregado ON despesas_fixas(agregado_id);
CREATE INDEX idx_cofres_agregado ON cofres(agregado_id);

-- ============================================================================
-- Dados iniciais: Categorias padrão (em singular + Roupa + contraste visível)
-- ============================================================================
INSERT INTO categorias (nome, tipo, cor_hex, excluir_alertas_desvio) VALUES
    ('Supermercado',    'DESPESA', '#10b981', FALSE),
    ('Compras Online',  'DESPESA', '#3b82f6', FALSE),
    ('Restaurante',     'DESPESA', '#f59e0b', FALSE),
    ('Habitação',       'DESPESA', '#2563eb', FALSE),
    ('Transporte',      'DESPESA', '#38bdf8', FALSE),
    ('Saúde',           'DESPESA', '#ef4444', FALSE),
    ('Telecomunicação', 'DESPESA', '#06b6d4', FALSE),
    ('Dívida',          'DESPESA', '#dc2626', FALSE),
    ('Roupa',           'DESPESA', '#f472b6', TRUE),
    ('Lazer',           'DESPESA', '#ec4899', TRUE),
    ('Coleção Pokémon', 'DESPESA', '#facc15', TRUE),
    ('Coleção Carro', 'DESPESA', '#d6b947', TRUE),
    ('Porquinho',       'DESPESA', '#d2b48c', FALSE),
    ('Investimento',    'DESPESA', '#8b5cf6', FALSE),
    ('Educação',        'DESPESA', '#7c3aed', FALSE),
    ('Transferência',   'DESPESA', '#38bdf8', TRUE),
    ('Outro',           'DESPESA', '#64748b', FALSE),
    ('Salário',         'RECEITA', '#22c55e', FALSE),
    ('Extra',           'RECEITA', '#16a34a', FALSE);
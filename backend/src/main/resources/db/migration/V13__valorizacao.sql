-- Valorização de preços (#23): parâmetros por temporada, editáveis pela API ADMIN (docs/REGRAS.md §5).
-- Os padrões vêm da calibração com o histórico do Cartola (docs/VALORIZACAO.md) e são uma proposta ao grupo.
--
--   variação = k × (pontos − referência), limitada a ±máxima, com preço mínimo
--   referência = limiar × preço, nas rodadas iniciais;
--                peso × média móvel do atleta + (1 − peso) × limiar × preço, depois.
ALTER TABLE config_jogo
    -- C$ por ponto acima (ou abaixo) da referência. 0 congela os preços.
    ADD COLUMN valorizacao_k                 NUMERIC(6, 4) NOT NULL DEFAULT 0.22 CHECK (valorizacao_k >= 0),
    -- Pontos que o atleta precisa fazer, por cartoleta do preço, para o preço não mudar.
    ADD COLUMN valorizacao_limiar            NUMERIC(6, 4) NOT NULL DEFAULT 0.52 CHECK (valorizacao_limiar >= 0),
    -- Até esta rodada (inclusive) a referência é só limiar × preço.
    ADD COLUMN valorizacao_rodadas_iniciais  INTEGER       NOT NULL DEFAULT 3 CHECK (valorizacao_rodadas_iniciais >= 0),
    -- Jogos do atleta na média móvel.
    ADD COLUMN valorizacao_janela_media      INTEGER       NOT NULL DEFAULT 3 CHECK (valorizacao_janela_media >= 1),
    -- Peso da média móvel na referência (0 = só limiar × preço; 1 = só a média móvel).
    ADD COLUMN valorizacao_peso_media        NUMERIC(3, 2) NOT NULL DEFAULT 0.5
        CHECK (valorizacao_peso_media BETWEEN 0 AND 1),
    ADD COLUMN valorizacao_variacao_maxima   NUMERIC(6, 2) NOT NULL DEFAULT 4.5 CHECK (valorizacao_variacao_maxima >= 0),
    ADD COLUMN valorizacao_preco_minimo      NUMERIC(6, 2) NOT NULL DEFAULT 1 CHECK (valorizacao_preco_minimo >= 0);

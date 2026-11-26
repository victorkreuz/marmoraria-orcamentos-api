-- V4__alter_item_orcamento_quantidade_type.sql
-- Converte item_orcamento.quantidade de INTEGER para NUMERIC(19,2)
-- para aceitar fração (M2/M3) além de contagem inteira (UN).
-- A constraint NOT NULL da coluna não é afetada por essa mudança.

ALTER TABLE item_orcamento
ALTER COLUMN quantidade TYPE NUMERIC(19,2);
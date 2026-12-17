alter table usuarios add column autonomia text not null default 'SMART' check (autonomia in ('MANUAL','SMART','AUTO'));
alter table usuarios add column muse_ativo boolean not null default true;
alter table email_codes add column destino text;
alter table solicitacoes add column resolvida timestamptz;
alter table solicitacoes add column automatica boolean not null default false;
alter table solicitacoes add column resultado jsonb;
alter table solicitacoes add column anterior jsonb;
alter table solicitacoes add column posterior jsonb;
alter table solicitacoes add column desfeita timestamptz;
alter table solicitacoes add column canal text not null default 'Muse';
create index solicitacoes_usuario on solicitacoes(usuario_id,id desc);
create index operacoes_usuario on operacoes(usuario_id,id desc);
create index movimentos_data on lancamentos(usuario_id,data,valor);
create table linhas_importadas (
 lote bigint not null references solicitacoes on delete cascade,
 lancamento bigint not null unique, original jsonb not null,
 primary key(lote,lancamento)
);
create table preferencias_muse (
 id bigint generated always as identity primary key, usuario_id bigint not null references usuarios on delete cascade,
 modo text not null, ativo boolean not null, instante timestamptz not null default now()
);
create table limites (
 chave char(64) primary key, janela bigint not null, usos int not null
);
alter table integration_keys drop constraint if exists integration_keys_scopes_check;
alter table integration_keys add constraint integration_keys_scopes_check check
(scopes <@ array['balance:read','accounts:read','categories:read','transactions:read','transactions:create','transactions:update','cards:read','invoices:read','goals:read','budgets:read','installments:read','summary:read','due:read','transfers:read','accounts:create','categories:create','categories:update','transactions:delete','installments:create','installments:update','transfers:create','cards:create','cards:update','invoices:pay','imports:create','goals:create','goals:update','contributions:create','budgets:update','recurrences:create']);
alter table solicitacoes add column revisao jsonb;

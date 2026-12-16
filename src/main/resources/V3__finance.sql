alter table contas_bancarias add column if not exists inicial numeric(19,2) not null default 0;
alter table contas_bancarias add column if not exists arquivada boolean not null default false;
alter table categorias add column if not exists icone varchar(32) not null default 'Tag';
alter table categorias add column if not exists arquivada boolean not null default false;
alter table categorias add column if not exists natureza varchar(10) not null default 'BOTH';
create table if not exists transferencias (
 id bigint generated always as identity primary key, usuario_id bigint not null references usuarios,
 origem bigint not null, destino bigint not null, valor numeric(19,2) not null check(valor>0),
 data date not null, check(origem<>destino),
 foreign key(usuario_id,origem) references contas_bancarias(usuario_id,id),
 foreign key(usuario_id,destino) references contas_bancarias(usuario_id,id)
);
create table if not exists series_financeiras (
 id bigint generated always as identity primary key, usuario_id bigint not null references usuarios,
 cartao_id bigint references cartoes_credito, compra date not null, primeira date not null,
 parcelas int not null, total numeric(19,2) not null, recorrente boolean not null
);
alter table lancamentos add column if not exists serie_id bigint references series_financeiras;
alter table lancamentos add column if not exists numero int;
alter table lancamentos add column if not exists origem varchar(16);
alter table lancamentos add column if not exists banco_ref varchar(160);
create unique index if not exists ref_banco on lancamentos(usuario_id,conta_id,origem,banco_ref) where banco_ref is not null;
create table if not exists metas (
 id bigint generated always as identity primary key, usuario_id bigint not null references usuarios,
 nome varchar(120) not null, alvo numeric(19,2) not null, prazo date not null
);
create table if not exists aportes (
 id bigint generated always as identity primary key, meta_id bigint not null references metas,
 valor numeric(19,2) not null, data date not null
);
create table if not exists orcamentos (
 usuario_id bigint not null references usuarios, categoria_id bigint not null references categorias,
 mes date not null, valor numeric(19,2) not null, primary key(usuario_id,categoria_id,mes)
);
create table if not exists operacoes (
 id bigint generated always as identity primary key, usuario_id bigint not null references usuarios,
 acao varchar(80) not null, instante timestamptz not null default now(), recurso bigint, canal varchar(12) not null
);
create table if not exists solicitacoes (
 id bigint generated always as identity primary key, usuario_id bigint not null references usuarios,
 acao text not null, dados jsonb not null, criada timestamptz not null default now(), decisao boolean
);
alter table usuarios add column if not exists verificado boolean not null default false;
create table if not exists email_codes (
 digest char(64) primary key,usuario_id bigint not null references usuarios on delete cascade,
 motivo varchar(10) not null, expira timestamptz not null, unique(usuario_id,motivo)
);

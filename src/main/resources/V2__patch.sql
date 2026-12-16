alter table integration_keys drop constraint if exists integration_keys_scopes_check;
alter table integration_keys add constraint integration_keys_scopes_check check
(scopes <@ array['balance:read','accounts:read','categories:read','transactions:read','transactions:create','transactions:update']);

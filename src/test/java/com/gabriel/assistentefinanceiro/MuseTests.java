package com.gabriel.assistentefinanceiro;

import com.gabriel.assistentefinanceiro.config.Access;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@EnabledIfEnvironmentVariable(named="MUSE_TEST_POSTGRES", matches="true")
@SpringBootTest(properties={
        "spring.datasource.url=jdbc:postgresql://127.0.0.1:${test.pg.port:55432}/postgres",
        "spring.datasource.username=postgres", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=update", "spring.jpa.open-in-view=false"})
class MuseTests {
    static final String BASE = "/api/integrations/v1";
    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    MockMvc mvc;
    String key = UUID.randomUUID().toString();
    String bearer;
    long owner;

    @BeforeEach
    void setup() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
        String body = """
                {"nome":"Teste","email":"%s@example.org","senha":"test-only","telefoneWhatsapp":"119%08d"}
                """.formatted(UUID.randomUUID(), ThreadLocalRandom.current().nextInt(100000000));
        var registration = mvc.perform(post("/auth/register").contentType("application/json").content(body))
                .andExpect(status().isCreated()).andReturn().getResponse();
        var data = json.readTree(registration.getContentAsString());
        owner = data.get("user").get("usuarioId").asLong();
        bearer = "Bearer " + data.get("token").asString();
        db.update("""
                insert into integration_keys(digest,usuario_id,scopes)
                values (?,?,array['balance:read','accounts:read','categories:read','transactions:read','transactions:create'])
                """, Access.digest(key),owner);
    }

    @Test
    void isolation() throws Exception {
        mvc.perform(get("/usuarios/"+owner)).andExpect(status().isUnauthorized());
        mvc.perform(get("/usuarios/"+owner).header("X-API-Key",key)).andExpect(status().isUnauthorized());
        mvc.perform(get("/usuarios/"+owner).header("Authorization",bearer)).andExpect(status().isOk());
        mvc.perform(get("/categorias?usuarioId="+(owner+1)).header("Authorization",bearer)).andExpect(status().isForbidden());
        mvc.perform(get(BASE+"/balance").header("Authorization",bearer)).andExpect(status().isUnauthorized());
        mvc.perform(post("/auth/logout").header("Authorization",bearer)).andExpect(status().isNoContent());
        mvc.perform(get("/usuarios/"+owner).header("Authorization",bearer)).andExpect(status().isUnauthorized());
        db.update("update integration_keys set scopes=array['balance:read'] where usuario_id=?",owner);
        mvc.perform(get(BASE+"/accounts").header("X-API-Key",key)).andExpect(status().isForbidden());
        mvc.perform(get(BASE+"/balance").header("X-API-Key",key)).andExpect(status().isOk());
        db.update("update integration_keys set revoked_at=now() where usuario_id=? and last_used_at is not null",owner);
        mvc.perform(get(BASE+"/balance").header("X-API-Key",key)).andExpect(status().isUnauthorized());
    }

    @Test
    void accountsAndLegacyData() throws Exception {
        String originalKey = key;
        long originalOwner = owner;
        String originalBearer = bearer;
        var account = mvc.perform(post("/contas-bancarias").header("Authorization",bearer)
                .contentType("application/json").content("{\"nome\":\"Nubank\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse();
        long accountId = json.readTree(account.getContentAsString()).get("id").asLong();
        long category = db.queryForObject("select min(id) from categorias where usuario_id=?",Long.class,owner);
        long entry = db.queryForObject("""
                insert into lancamentos(usuario_id,categoria_id,descricao,valor,data,tipo,forma_pagamento,pendente)
                values (?,?,'Legado',100,current_date,'ENTRADA','PIX',null) returning id
                """,Long.class,owner,category);
        String body = """
                {"type":"INCOME","amount":50,"description":"Extra","categoryId":%d,"accountId":%d,"status":"PAID"}
                """.formatted(category,accountId);
        send(body,UUID.randomUUID().toString(),201);
        mvc.perform(get(BASE+"/balance").header("X-API-Key",originalKey))
                .andExpect(jsonPath("$.total").value(150))
                .andExpect(jsonPath("$.accounts[0].balance").value(100))
                .andExpect(jsonPath("$.accounts[1].balance").value(50));
        key = UUID.randomUUID().toString();
        setup();
        mvc.perform(delete("/lancamentos/"+entry).header("Authorization",bearer)).andExpect(status().isForbidden());
        mvc.perform(get("/usuarios/"+owner).header("Authorization",originalBearer)).andExpect(status().isForbidden());
        mvc.perform(get(BASE+"/balance").header("X-API-Key",key)).andExpect(jsonPath("$.total").value(0));
        assertTrue(send(body,UUID.randomUUID().toString(),404).contains("ACCOUNT_NOT_FOUND"));
        assertTrue(send(body.replace(",\"accountId\":"+accountId,""),UUID.randomUUID().toString(),404)
                .contains("CATEGORY_NOT_FOUND"));
        assertNotEquals(originalOwner,owner);
    }

    @Test
    void ledger() throws Exception {
        mvc.perform(get(BASE+"/accounts").header("X-API-Key",key)).andExpect(jsonPath("$[0].name").value("Principal"));
        var response = mvc.perform(get(BASE+"/categories").header("X-API-Key",key))
                .andExpect(status().isOk()).andReturn().getResponse();
        long category = json.readTree(response.getContentAsString()).get(0).get("id").asLong();
        String body = """
                {"type":"EXPENSE","amount":84.90,"description":"Mercado","categoryId":%d,"status":"PAID","date":"2026-12-16"}
                """.formatted(category);
        String id = UUID.randomUUID().toString();
        mvc.perform(post(BASE+"/transactions").header("X-API-Key",key).contentType("application/json").content(body))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(() -> send(body,id,201));
            var second = pool.submit(() -> send(body,id,201));
            assertEquals(first.get(),second.get());
        }
        send(body.replace("PAID","PENDING"),id,409);
        send(body.replace("PAID","PENDING"),UUID.randomUUID().toString(),201);
        send(body.replace("84.90","-1"),UUID.randomUUID().toString(),400);
        mvc.perform(get(BASE+"/balance").header("X-API-Key",key)).andExpect(jsonPath("$.total").value(-84.90));
        mvc.perform(get(BASE+"/transactions?from=2026-12-16&to=2026-12-16&limit=1").header("X-API-Key",key))
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].status").value("PENDING"));
        mvc.perform(get(BASE+"/transactions").header("X-API-Key",key)).andExpect(jsonPath("$.length()").value(2));
    }

    String send(String body, String id, int statusCode) throws Exception {
        return mvc.perform(post(BASE+"/transactions").header("X-API-Key",key).header("Idempotency-Key",id)
                .contentType("application/json").content(body)).andExpect(status().is(statusCode))
                .andReturn().getResponse().getContentAsString();
    }

    @Test
    void keyLifecycle() throws Exception {
        String url = "/muse/keys";
        String body = """
                {"password":"test-only","scopes":["balance:read"]}
                """;
        mvc.perform(get(url).header("X-API-Key",key)).andExpect(status().isUnauthorized());
        mvc.perform(post(url).header("Authorization",bearer).contentType("application/json")
                .content(body.replace("test-only","wrong"))).andExpect(status().isForbidden());
        mvc.perform(post(url).header("Authorization",bearer).contentType("application/json")
                .content(body.replace("balance:read","admin"))).andExpect(status().isBadRequest());
        var response = mvc.perform(post(url).header("Authorization",bearer)
                .contentType("application/json").content(body)).andExpect(status().isCreated())
                .andExpect(header().string("Cache-Control","no-store")).andReturn().getResponse();
        var data = json.readTree(response.getContentAsString());
        String secret = data.get("key").asString();
        String id = data.get("id").asString();
        assertEquals(43,secret.length());
        assertEquals(Access.digest(secret),db.queryForObject(
                "select digest from integration_keys where public_id=?",String.class,UUID.fromString(id)));
        var list = mvc.perform(get(url).header("Authorization",bearer)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertFalse(list.contains(secret));
        assertFalse(list.contains(Access.digest(secret)));
        String original = bearer;
        key = UUID.randomUUID().toString();
        setup();
        mvc.perform(delete(url+"/"+id).header("Authorization",bearer)).andExpect(status().isNotFound());
        mvc.perform(get(BASE+"/balance").header("X-API-Key",secret)).andExpect(status().isOk());
        mvc.perform(get(BASE+"/categories").header("X-API-Key",secret)).andExpect(status().isForbidden());
        mvc.perform(delete(url+"/"+id).header("Authorization",original)).andExpect(status().isNoContent());
        mvc.perform(get(BASE+"/balance").header("X-API-Key",secret)).andExpect(status().isUnauthorized());
    }

    @Test
    void invalidCredentialsAndAccount() throws Exception {
        mvc.perform(post("/auth/login").contentType("application/json")
                .content("{\"email\":\"invalid@example.org\",\"senha\":\"wrong\"}")).andExpect(status().isUnauthorized());
        mvc.perform(get(BASE+"/balance").header("X-API-Key","wrong")).andExpect(status().isUnauthorized());
        mvc.perform(get(BASE+"/balance").header("X-API-Key",key,key)).andExpect(status().isUnauthorized());
        var foreign = db.queryForObject("select id from contas_bancarias where usuario_id=?",Long.class,owner);
        key = UUID.randomUUID().toString();
        setup();
        var category = db.queryForObject("select min(id) from categorias where usuario_id=?",Long.class,owner);
        String launch = """
                {"descricao":"Teste","valor":1,"data":"2026-01-01","tipo":"ENTRADA","formaPagamento":"PIX",
                "usuarioId":%d,"categoriaId":%d,"contaId":%d}
                """.formatted(owner,category,foreign);
        mvc.perform(post("/lancamentos").header("Authorization",bearer).contentType("application/json")
                .content(launch)).andExpect(status().isBadRequest());
        db.update("update web_sessions set expires_at=now() where usuario_id=?",owner);
        mvc.perform(get("/contas-bancarias").header("Authorization",bearer)).andExpect(status().isUnauthorized());
    }

    @Autowired com.gabriel.assistentefinanceiro.config.MuseMigration migration;
    @Autowired org.springframework.transaction.support.TransactionTemplate tx;

    @Test
    void migrateTwiceWithoutChangingHistoricalEntries() {
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            db.execute("create schema migration_test");
            db.execute("set local search_path=migration_test");
            db.execute("create table usuarios(id bigint primary key)");
            db.execute("insert into usuarios values (1),(2)");
            db.execute("create table lancamentos(usuario_id bigint,valor numeric(19,2))");
            db.execute("insert into lancamentos values(1,59.87)");
            migration.apply();
            migration.apply();
            assertEquals(2,db.queryForObject("select count(*) from contas_bancarias where padrao",Integer.class));
            assertEquals("59.87",db.queryForObject("select valor::text from lancamentos where conta_id is null",String.class));
            assertTrue(db.queryForObject("select convalidated from pg_constraint where conname='fk_conta_usuario' and conrelid='lancamentos'::regclass",Boolean.class));
        });
    }

    @Test
    void migrationRollsBackOnInvalidOwnership() {
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class, () -> tx.executeWithoutResult(status -> {
            db.execute("create schema migration_failure");
            db.execute("set local search_path=migration_failure");
            db.execute("create table usuarios(id bigint primary key)");
            db.execute("insert into usuarios values(1)");
            db.execute("create table lancamentos(usuario_id bigint,conta_id bigint)");
            db.execute("insert into lancamentos values(1,999)");
            migration.apply();
        }));
        assertTrue(db.queryForObject("select to_regnamespace('migration_failure') is null",Boolean.class));
    }
    @Test
    void patchContract() throws Exception {
        long otherAccount=db.queryForObject("select id from contas_bancarias where usuario_id=?",Long.class,owner);
        long otherCat=db.queryForObject("select min(id) from categorias where usuario_id=?",Long.class,owner);
        String otherKey=key;
        key=UUID.randomUUID().toString();
        setup();
        long cat=db.queryForObject("select min(id) from categorias where usuario_id=?",Long.class,owner);
        String jsonBody="""
                {"type":"EXPENSE","amount":363.58,"description":"Teste","categoryId":%d,"status":"PENDING","date":"2026-12-10"}
                """.formatted(cat);
        String path=BASE+"/transactions/"+json.readTree(send(jsonBody,UUID.randomUUID().toString(),201)).get("id").asLong();
        String paid="{\"status\":\"PAID\"}";
        mvc.perform(patch(path).contentType("application/json").content(paid)).andExpect(status().isUnauthorized());
        mvc.perform(patch(path).header("X-API-Key",key).contentType("application/json").content(paid)).andExpect(status().isForbidden());
        db.update("update integration_keys set scopes=array_append(scopes,'transactions:update') where digest in (?,?)",Access.digest(key),Access.digest(otherKey));
        mvc.perform(patch(path).header("X-API-Key",otherKey).contentType("application/json").content(paid))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("TRANSACTION_NOT_FOUND"));
        for(String body:java.util.List.of("{}","", "null","[]","{\"type\":\"INCOME\"}","{\"amount\":0}",
                "{\"description\":null}","{\"amount\":1.234}","{\"date\":\"2026-02-30\"}","{\"accountId\":1.2}",
                "{\"status\":\"PAID\",\"amount\":null}","{\"usuarioId\":123}","{\"description\":123}"))
            mvc.perform(patch(path).header("X-API-Key",key).contentType("application/json").content(body))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
        for(String body:java.util.List.of("{\"categoryId\":"+otherCat+"}","{\"accountId\":"+otherAccount+"}"))
            mvc.perform(patch(path).header("X-API-Key",key).contentType("application/json").content(body)).andExpect(status().isNotFound());
        long car=db.queryForObject("select max(id) from categorias where usuario_id=?",Long.class,owner);
        long account=db.queryForObject("select id from contas_bancarias where usuario_id=?",Long.class,owner);
        mvc.perform(patch(path).header("X-API-Key",key).contentType("application/json").content("{\"categoryId\":"+car+"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.categoryId").value(car))
                .andExpect(jsonPath("$.accountId").value(account)).andExpect(jsonPath("$.amount").value(363.58))
                .andExpect(jsonPath("$.date").value("2026-12-10")).andExpect(jsonPath("$.status").value("PENDING"));
        for(int i=0;i<2;i++) {
            mvc.perform(patch(path).header("X-API-Key",key).contentType("application/json").content(paid)).andExpect(status().isOk());
            mvc.perform(get(BASE+"/balance").header("X-API-Key",key)).andExpect(jsonPath("$.total").value(-363.58));
        }
        String uuid=UUID.randomUUID().toString();
        for(int i=0;i<2;i++) mvc.perform(patch(path).header("X-API-Key",key).header("Idempotency-Key",uuid)
                .contentType("application/json").content(paid)).andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("EXPENSE")).andExpect(jsonPath("$.amount").value(363.58))
                .andExpect(jsonPath("$.description").value("Teste")).andExpect(jsonPath("$.status").value("PAID"));
        mvc.perform(get(BASE+"/balance").header("X-API-Key",key)).andExpect(jsonPath("$.total").value(-363.58));
        String change="""
                {"description":"Parcela","amount":363.59,"categoryId":%d,"date":"2026-12-11","status":"PENDING"}
                """.formatted(cat);
        mvc.perform(patch(path).header("X-API-Key",key).header("Idempotency-Key",uuid).contentType("application/json").content(change))
                .andExpect(status().isConflict());
        mvc.perform(patch(path).header("X-API-Key",key).contentType("application/json").content(change))
                .andExpect(status().isOk()).andExpect(jsonPath("$.amount").value(363.59));
        mvc.perform(get(BASE+"/balance").header("X-API-Key",key)).andExpect(jsonPath("$.total").value(0));
    }

    private tools.jackson.databind.JsonNode command(String action,String payload,int expected) throws Exception {
        var r=mvc.perform(post("/finora/"+action).header("Authorization",bearer)
                .header("Idempotency-Key",UUID.randomUUID()).contentType("application/json").content(payload))
                .andExpect(status().is(expected)).andReturn().getResponse();
        return json.readTree(r.getContentAsString());
    }

    @Test
    void financeFlow() throws Exception {
        long category=db.queryForObject("select min(id) from categorias where usuario_id=?",Long.class,owner);
        long a=db.queryForObject("select id from contas_bancarias where usuario_id=?",Long.class,owner);
        long b=command("accounts","{\"name\":\"Carteira\",\"opening\":100}",200).get("id").asLong();
        command("transfers","""
                {"fromAccountId":%d,"toAccountId":%d,"date":"2026-01-10","amount":30}
                """.formatted(b,a),200);
        mvc.perform(get(BASE+"/balance").header("X-API-Key",key)).andExpect(jsonPath("$.total").value(100))
                .andExpect(jsonPath("$.accounts[0].balance").value(30));
        long card=command("cards","""
                {"name":"Teste","limit":5000,"closingDay":15,"dueDay":22}
                """,200).get("id").asLong();
        var series=command("installments","""
                {"accountId":%d,"categoryId":%d,"cardId":%d,"count":12,"description":"Teste","amount":4363,"date":"2026-08-16"}
                """.formatted(a,category,card),200);
        assertEquals("2026-09-22",series.get("firstDue").asString());
        assertEquals("4363.00",db.queryForObject("select sum(valor)::text from lancamentos where usuario_id=?",String.class,owner));
        assertEquals(4,db.queryForObject("select count(*) from lancamentos where usuario_id=? and valor=363.59",Integer.class,owner));
        String payment="""
                {"accountId":%d,"cardId":%d,"date":"2026-09-22","amount":363.59}
                """.formatted(a,card);
        command("invoice-pay",payment,200);
        command("invoice-pay",payment,409);
        mvc.perform(get(BASE+"/balance").header("X-API-Key",key)).andExpect(jsonPath("$.total").value(-263.59));
        String batch="""
                {"items":[{"source":"OFX","reference":"bank-1","type":"INCOME","categoryId":%d,"accountId":%d,
                "description":"Teste","amount":10,"date":"2026-01-02"}]}
                """.formatted(category,a);
        command("imports",batch,200);
        command("imports",batch,409);
        mvc.perform(get("/finora").header("Authorization",bearer)).andExpect(status().isOk())
                .andExpect(jsonPath("$.balance.total").value(-253.59)).andExpect(jsonPath("$.invoices.length()").value(12));
    }
    @Test
    void confirmationIsSessionOnly() throws Exception {
        String path=BASE+"/transactions/delete-request";
        long cat=db.queryForObject("select min(id) from categorias where usuario_id=?",Long.class,owner);
        long id=json.readTree(send("""
            {"type":"EXPENSE","amount":10,"categoryId":%d,"description":"Teste","status":"PAID"}
            """.formatted(cat),UUID.randomUUID().toString(),201)).get("id").asLong();
        var request=post(path).header("X-API-Key",key).header("Idempotency-Key",UUID.randomUUID())
                .contentType("application/json").content("{\"id\":"+id+"}");
        mvc.perform(request).andExpect(status().isForbidden());
        db.update("update integration_keys set scopes=array['transactions:delete'] where digest=?",Access.digest(key));
        String reply=mvc.perform(request).andExpect(status().isAccepted()).andReturn().getResponse().getContentAsString();
        mvc.perform(request).andExpect(content().json(reply));
        var body="{\"id\":"+json.readTree(reply).get("requestId").asLong()+"}";
        mvc.perform(post("/finora/approve").header("X-API-Key",key).contentType("application/json").content(body))
                .andExpect(status().isUnauthorized());
        assertEquals(1,db.queryForObject("select count(*) from lancamentos where id=?",Integer.class,id));
        command("approve",body,200);
        command("approve",body,409);
        assertEquals(0,db.queryForObject("select count(*) from lancamentos where id=?",Integer.class,id));
    }

    @Test
    void limitResets() {
        var limit=new com.gabriel.assistentefinanceiro.config.RequestLimits();
        assertTrue(limit.allow("A",1,1));
        assertFalse(limit.allow("A",1,2));
        assertTrue(limit.allow("B",1,3));
        assertTrue(limit.allow("A",1,60001));
    }
    @Test
    void passwordRecoveryConsumesOnceAndRevokes() throws Exception {
        mvc.perform(post("/security/forgot").contentType("application/json").content("{\"email\":\"a@example.org\"}"))
                .andExpect(status().isServiceUnavailable());
        String code=UUID.randomUUID().toString();
        db.update("update usuarios set verificado=true where id=?",owner);
        db.update("insert into email_codes select ?,id,'reset',now()+interval '1 minute',email from usuarios where id=?",Access.digest(code),owner);
        var reset=post("/security/reset").contentType("application/json")
                .content("{\"code\":\""+code+"\",\"password\":\""+UUID.randomUUID()+"\"}");
        mvc.perform(reset).andExpect(status().isOk());
        mvc.perform(reset).andExpect(status().isBadRequest());
        mvc.perform(get(BASE+"/balance").header("X-API-Key",key)).andExpect(status().isUnauthorized());
        mvc.perform(get("/finora").header("Authorization",bearer)).andExpect(status().isUnauthorized());
    }

    @Test
    void removeOnlyConfirmedTestAccount() throws Exception {
        var del=post("/security/remove").header("Authorization",bearer).contentType("application/json");
        mvc.perform(del.content("{\"password\":\"test-only\",\"confirmation\":\"no\"}")).andExpect(status().isBadRequest());
        mvc.perform(del.content("{\"password\":\"test-only\",\"confirmation\":\"EXCLUIR MINHA CONTA\"}")).andExpect(status().isOk());
        assertEquals(0,db.queryForObject("select count(*) from usuarios where id=?",Integer.class,owner));
    }

    @Test
    void addressAndVerificationRequireValidCodeAndOwnership() throws Exception {
        String code=UUID.randomUUID().toString();
        db.update("insert into email_codes select ?,id,'verify',now()-interval '1 minute',email from usuarios where id=?",Access.digest(code),owner);
        var verify=post("/security/verify").header("Authorization",bearer).contentType("application/json").content("{\"code\":\""+code+"\"}");
        mvc.perform(verify).andExpect(status().isBadRequest());
        db.update("update email_codes set expira=now()+interval '2 minutes' where usuario_id=?",owner);
        mvc.perform(verify).andExpect(status().isOk());
        mvc.perform(verify).andExpect(status().isBadRequest());
        assertTrue(db.queryForObject("select verificado from usuarios where id=?",Boolean.class,owner));
        String destination=UUID.randomUUID()+"@example.invalid";
        String next=UUID.randomUUID().toString();
        db.update("insert into email_codes values (?,?,'change',now()+interval '1 minute',?)",Access.digest(next),owner,destination);
        var confirm=post("/security/confirm-address").header("Authorization",bearer).contentType("application/json")
                .content("{\"code\":\""+next+"\"}");
        mvc.perform(confirm).andExpect(status().isOk());
        assertEquals(destination,db.queryForObject("select email from usuarios where id=?",String.class,owner));
        mvc.perform(confirm).andExpect(status().isUnauthorized());
        mvc.perform(get(BASE+"/balance").header("X-API-Key",key)).andExpect(status().isUnauthorized());
    }

    @Test
    void autonomyDoesNotEscalateScopesOrExposeAnotherUsersBatch() throws Exception {
        String auto="{\"mode\":\"AUTO\",\"enabled\":true,\"password\":\"test-only\",\"consent\":true}";
        mvc.perform(post("/security/muse").header("X-API-Key",key).contentType("application/json").content(auto))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/security/muse").header("Authorization",bearer).contentType("application/json").content(auto))
                .andExpect(status().isOk());
        mvc.perform(post(BASE+"/imports").header("X-API-Key",key).header("Idempotency-Key",UUID.randomUUID())
                .contentType("application/json").content("{}")).andExpect(status().isForbidden());
        long first=owner;
        long category=db.queryForObject("select min(id) from categorias where usuario_id=?",Long.class,owner);
        String payload="""
                {"items":[{"accountName":"Principal","categoryId":%d,"date":"2027-03-01","description":"Mercado",
                "type":"EXPENSE","amount":15.25,"source":"CSV"}]}
                """.formatted(category);
        long id=command("imports",payload,200).get("batchId").asLong();
        key=UUID.randomUUID().toString();
        setup();
        mvc.perform(post("/security/undo").header("Authorization",bearer).contentType("application/json")
            .content("{\"batchId\":"+id+",\"password\":\"test-only\"}")).andExpect(status().isConflict());
        mvc.perform(get("/finora/activity").header("Authorization",bearer)).andExpect(jsonPath("$.length()").value(0));
        assertEquals(1,db.queryForObject("select count(*) from lancamentos where usuario_id=?",Integer.class,first));
        assertEquals(1,command("imports",payload,200).get("inconsistent").asInt());
        mvc.perform(post("/security/muse").header("Authorization",bearer).contentType("application/json")
            .content("{\"mode\":\"MANUAL\",\"enabled\":false}")).andExpect(status().isOk());
        mvc.perform(get(BASE+"/balance").header("X-API-Key",key)).andExpect(status().isUnauthorized());
    }

    @Test
    void requestExpiryAndManualPatch() throws Exception {
        long cat=db.queryForObject("select min(id) from categorias where usuario_id=?",Long.class,owner);
        long id=json.readTree(send("""
            {"type":"EXPENSE","amount":10,"categoryId":%d,"description":"Original","status":"PAID"}
            """.formatted(cat),UUID.randomUUID().toString(),201)).get("id").asLong();
        db.update("update usuarios set autonomia='MANUAL' where id=?",owner);
        db.update("update integration_keys set scopes=array['transactions:update'] where usuario_id=?",owner);
        var response=mvc.perform(patch(BASE+"/transactions/"+id).header("X-API-Key",key).contentType("application/json")
            .content("{\"amount\":12.34}")).andExpect(status().isAccepted()).andReturn().getResponse();
        long ticket=json.readTree(response.getContentAsString()).get("requestId").asLong();
        assertEquals("10.00",db.queryForObject("select valor::text from lancamentos where id=?",String.class,id));
        db.update("update solicitacoes set criada=now()-interval '25 hours' where id=?",ticket);
        command("approve","{\"id\":"+ticket+"}",409);
        assertEquals("10.00",db.queryForObject("select valor::text from lancamentos where id=?",String.class,id));
    }
}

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
        "spring.datasource.url=jdbc:postgresql://127.0.0.1:55432/postgres",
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
}

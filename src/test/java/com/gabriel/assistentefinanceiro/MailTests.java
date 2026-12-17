package com.gabriel.assistentefinanceiro;

import com.gabriel.assistentefinanceiro.config.Access;
import java.net.http.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@EnabledIfEnvironmentVariable(named="MUSE_TEST_POSTGRES", matches="true")
@SpringBootTest(properties={
        "spring.datasource.url=jdbc:postgresql://127.0.0.1:${test.pg.port:55432}/postgres",
        "spring.datasource.username=postgres", "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=update", "FINORA_REQUIRE_VERIFIED=true",
        "FINORA_FROM=test@example.invalid","BREVO_API_KEY=mock-only"})
class MailTests {
    @Autowired WebApplicationContext context;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    @MockitoBean HttpClient transport;
    final BlockingQueue<HttpRequest> outbox=new LinkedBlockingQueue<>();
    final AtomicInteger provider=new AtomicInteger(201);
    final String email=UUID.randomUUID()+"@example.invalid";
    final String password=UUID.randomUUID().toString();
    MockMvc mvc;
    String token;
    long owner;

    private JsonNode send(String path, Map<String,String> data, int expected) throws Exception {
        var request=post(path).contentType("application/json").content(json.writeValueAsString(data));
        if(token!=null)request.header("Authorization",token);
        var response=mvc.perform(request).andExpect(status().is(expected)).andReturn().getResponse();
        assertEquals("no-store",response.getHeader("Cache-Control"));
        return json.readTree(response.getContentAsByteArray());
    }

    @BeforeEach
    void setup() throws Exception {
        mvc=MockMvcBuilders.webAppContextSetup(context).build();
        when(transport.send(any(),any())).thenAnswer(invocation -> {
            outbox.add(invocation.getArgument(0));
            var response=mock(HttpResponse.class);
            when(response.statusCode()).thenReturn(provider.get());
            return response;
        });
        var account=send("/auth/register",Map.of("nome","Teste","email",email,"senha",password,
                "telefoneWhatsapp","119%08d".formatted(ThreadLocalRandom.current().nextInt(100000000))),201);
        token="Bearer "+account.get("token").asString();
        owner=account.get("user").get("usuarioId").asLong();
    }

    private String code(String recipient,String subject) throws Exception {
        var request=outbox.poll(5,TimeUnit.SECONDS);
        assertNotNull(request);
        assertEquals("https://api.brevo.com/v3/smtp/email",request.uri().toString());
        assertEquals("POST",request.method());
        assertEquals("mock-only",request.headers().firstValue("api-key").orElseThrow());
        var body=HttpResponse.BodySubscribers.ofByteArray();
        request.bodyPublisher().orElseThrow().subscribe(
                new java.util.concurrent.Flow.Subscriber<java.nio.ByteBuffer>() {
                    public void onSubscribe(Flow.Subscription s){body.onSubscribe(s);}
                    public void onNext(java.nio.ByteBuffer bytes){body.onNext(List.of(bytes));}
                    public void onComplete(){body.onComplete();}
                    public void onError(Throwable e){body.onError(e);}
                });
        var payload=json.readTree(body.getBody().toCompletableFuture().get(2,TimeUnit.SECONDS));
        assertEquals("test@example.invalid",payload.at("/sender/email").asString());
        assertEquals(recipient,payload.at("/to/0/email").asString());
        assertEquals(1,payload.get("to").size());
        assertTrue(payload.get("subject").asString().contains(subject));
        String code=payload.get("textContent").asString().split("\n")[1];
        assertTrue(code.matches("[A-Za-z0-9_-]{43}"));
        return code;
    }

    @Test void verificationRecoveryAndRevocation() throws Exception {
        mvc.perform(get("/finora").header("Authorization",token)).andExpect(status().isForbidden());
        send("/security/verify",Map.of(),200);
        var old=code(email,"Verificar");
        send("/security/verify",Map.of(),200);
        var valid=code(email,"Verificar");
        send("/security/verify",Map.of("code",old),400);
        send("/security/verify",Map.of("code",valid),200);
        send("/security/verify",Map.of("code",valid),400);
        mvc.perform(get("/finora").header("Authorization",token)).andExpect(status().isOk());
        var response=send("/security/forgot",Map.of("email",email),200);
        var reset=code(email,"Redefinir");
        for(int i=0;i<100 && db.queryForList("select 1 from email_codes where digest=?",Access.digest(reset)).isEmpty();i++)
            Thread.sleep(20);
        assertEquals(response,send("/security/forgot",Map.of("email",UUID.randomUUID()+"@example.invalid"),200));
        String next=UUID.randomUUID().toString();
        send("/security/reset",Map.of("code",reset,"password",next),200);
        send("/security/reset",Map.of("code",reset,"password",next),400);
        mvc.perform(get("/finora").header("Authorization",token)).andExpect(status().isUnauthorized());
        send("/auth/login",Map.of("email",email,"senha",password),401);
        var logged=send("/auth/login",Map.of("email",email,"senha",next),200);
        assertEquals(owner,logged.at("/user/usuarioId").asLong());
    }

    @Test void deliveryFailureRollsBackAndCodesAreBoundToAddress() throws Exception {
        provider.set(429);
        send("/security/verify",Map.of(),503);
        assertTrue(db.queryForList("select 1 from email_codes where usuario_id=?",owner).isEmpty());
        outbox.clear();
        provider.set(201);
        send("/security/verify",Map.of(),200);
        var valid=code(email,"Verificar");
        db.update("update usuarios set email=? where id=?",UUID.randomUUID()+"@example.invalid",owner);
        send("/security/verify",Map.of("code",valid),400);
        assertFalse(db.queryForObject("select verificado from usuarios where id=?",Boolean.class,owner));
    }
}

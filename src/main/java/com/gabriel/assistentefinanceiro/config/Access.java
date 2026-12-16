package com.gabriel.assistentefinanceiro.config;

import com.gabriel.assistentefinanceiro.controller.*;
import jakarta.servlet.http.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.*;

@Component
@RequiredArgsConstructor
public class Access implements HandlerInterceptor, WebMvcConfigurer {
    private final JdbcTemplate db;
    private final RequestLimits limits;
    private static final SecureRandom RANDOM = new SecureRandom();

    @Value("${TWILIO_AUTH_TOKEN:}")
    private String twilioToken;
    @Value("${PUBLIC_API_URL:}")
    private String publicUrl;

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this);
    }

    public static String digest(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public String start(Long owner) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        db.update("delete from web_sessions where expires_at <= now()");
        db.update("insert into web_sessions values (?, ?, now() + interval '12 hours')", digest(token), owner);
        return token;
    }

    public void logout(String header) {
        db.update("delete from web_sessions where digest=?", digest(header.substring(7)));
    }

    public static void require(Long owner, Long requested) {
        if (!owner.equals(requested)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) throws Exception {
        if (!(handler instanceof HandlerMethod method)) return true;
        Class<?> controller = method.getBeanType();
        String name = method.getMethod().getName();
        res.setHeader("Cache-Control", "no-store");
        res.setHeader("X-Content-Type-Options","nosniff");
        res.setHeader("X-Frame-Options","DENY");
        res.setHeader("Referrer-Policy","no-referrer");
        boolean auth=controller==AuthController.class && Set.of("login","registrar").contains(name);
        boolean sensitive=auth || (controller==MuseKeysController.class && name.equals("issue"));
        if (!limits.allow(req.getRemoteAddr()+":"+(sensitive?name:"api"),sensitive?24:400,System.currentTimeMillis())) {
            res.setStatus(429);
            res.setHeader("Retry-After","60");
            res.setContentType("application/json");
            res.getWriter().write("{\"code\":\"RATE_LIMITED\",\"message\":\"Aguarde um minuto.\"}");
            return false;
        }
        if (auth) return true;
        if (controller == WhatsappWebhookController.class && Set.of("receberTwilioNoWebhookPrincipal", "receberTwilio").contains(name)) {
            if (validTwilio(req)) return true;
            return deny(res, 401);
        }
        List<Long> owners;
        if (controller == MuseController.class) {
            var permission = method.getMethodAnnotation(MuseController.Scope.class);
            if (permission == null) return deny(res, 403);
            String scope = permission.value();
            String key = req.getHeader("X-API-Key");
            if (key == null || key.isBlank() || Collections.list(req.getHeaders("X-API-Key")).size() != 1) return deny(res, 401);
            owners = db.queryForList("""
                    update integration_keys set last_used_at=now()
                    where digest=? and revoked_at is null and ? = any(scopes)
                    returning usuario_id
                    """, Long.class, digest(key), scope);
            if (owners.isEmpty() && Boolean.TRUE.equals(db.queryForObject(
                    "select exists(select 1 from integration_keys where digest=? and revoked_at is null)",
                    Boolean.class, digest(key)))) return deny(res, 403);
        } else {
            String header = req.getHeader("Authorization");
            if (header == null || !header.matches("Bearer [A-Za-z0-9_-]{43}")
                    || Collections.list(req.getHeaders("Authorization")).size() != 1) return deny(res, 401);
            owners = db.queryForList("select usuario_id from web_sessions where digest=? and expires_at>now()",
                    Long.class, digest(header.substring(7)));
        }
        if (owners.isEmpty()) return deny(res, 401);
        if(controller==MuseController.class || controller==MuseKeysController.class || controller==LancamentoController.class)
            db.update("insert into operacoes(usuario_id,acao,canal) values(?,?,?)", owners.getFirst(),
                    "requisição: "+name,controller==MuseController.class?"Muse":"Finora");
        req.setAttribute("owner", owners.getFirst());
        return true;
    }

    private boolean deny(HttpServletResponse res, int status) throws java.io.IOException {
        res.setStatus(status);
        res.setContentType("application/json");
        res.getWriter().write(status == 401
                ? "{\"code\":\"UNAUTHORIZED\",\"message\":\"Credencial invalida\"}"
                : "{\"code\":\"FORBIDDEN\",\"message\":\"Escopo insuficiente\"}");
        return false;
    }

    private boolean validTwilio(HttpServletRequest req) throws GeneralSecurityException {
        String signature = req.getHeader("X-Twilio-Signature");
        if (signature == null || twilioToken.isBlank() || !publicUrl.startsWith("https://")
                || req.getQueryString() != null) return false;
        StringBuilder data = new StringBuilder(publicUrl).append(req.getRequestURI());
        for (var entry : new TreeMap<>(req.getParameterMap()).entrySet()) {
            if (entry.getValue().length != 1) return false;
            data.append(entry.getKey()).append(entry.getValue()[0]);
        }
        Mac mac = Mac.getInstance("HmacSHA1");
        mac.init(new SecretKeySpec(twilioToken.getBytes(StandardCharsets.UTF_8), "HmacSHA1"));
        return MessageDigest.isEqual(signature.getBytes(StandardCharsets.US_ASCII),
                Base64.getEncoder().encode(mac.doFinal(data.toString().getBytes(StandardCharsets.UTF_8))));
    }
}

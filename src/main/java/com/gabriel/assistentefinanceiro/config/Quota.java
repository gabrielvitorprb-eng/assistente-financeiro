package com.gabriel.assistentefinanceiro.config;

import jakarta.servlet.http.HttpServletRequest;
import java.net.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import com.gabriel.assistentefinanceiro.service.MuseService.Problem;

@Component
@RequiredArgsConstructor
public class Quota {
    private final JdbcTemplate db;
    @Value("${FINORA_TRUSTED_PROXIES:}") private String peers;

    // Walk from the TCP peer, never accept the first forwarded IP on faith.
    String client(HttpServletRequest request){
        var trusted=Arrays.asList(peers.split(","));
        String current=request.getRemoteAddr();
        String chain=request.getHeader("X-Forwarded-For");
        if(chain==null || chain.length()>1024 || Collections.list(request.getHeaders("X-Forwarded-For")).size()!=1) return current;
        var ips=chain.split(",");
        for(int i=ips.length-1;i>=0 && trusted.contains(current);i--){
            String ip=ips[i].strip();
            if(!ip.matches("[0-9a-fA-F.:]{3,45}")) break;
            try {current=InetAddress.getByName(ip).getHostAddress();}
            catch(UnknownHostException e){break;}
        }
        return current;
    }
    public boolean allow(String bucket,int max){
        long now=System.currentTimeMillis()/60000;
        var uses=db.queryForObject("""
            insert into limites(chave,janela,usos) values(?,?,1)
            on conflict(chave) do update set janela=excluded.janela,
            usos=case when limites.janela=excluded.janela then limites.usos+1 else 1 end returning usos
            """,Integer.class,Access.digest(bucket),now);
        if(java.util.concurrent.ThreadLocalRandom.current().nextInt(128)==0)
            db.update("delete from limites where janela<?",now-60);
        return uses<=max;
    }
    public void email(String operation,String email){
        if(!allow(operation+"/"+email.strip().toLowerCase(Locale.ROOT),operation.equals("login")?10:3))
            throw new Problem(429,"RATE_LIMITED","Aguarde um minuto.");
    }
}

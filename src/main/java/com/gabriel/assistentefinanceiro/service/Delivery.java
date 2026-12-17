package com.gabriel.assistentefinanceiro.service;

import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.*;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;
import com.gabriel.assistentefinanceiro.service.MuseService.Problem;

@Service
@RequiredArgsConstructor
public class Delivery {
    private final ObjectProvider<MailSender> senders;
    private final ObjectMapper json;
    @Value("${FINORA_FROM:}") private String from;
    @Value("${BREVO_API_KEY:}") private String token;
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public boolean available(){return !from.isBlank() && (!token.isBlank() || senders.getIfAvailable()!=null);}
    public Problem unavailable(){return new Problem(503,"MAIL_UNAVAILABLE","Envio de e-mail indisponível.");}
    public void send(String address,String purpose,String code){
        if(!available()) throw unavailable();
        String subject="Finora · "+switch(purpose){
            case "reset" -> "Redefinir senha";
            case "change" -> "Confirmar novo endereço";
            default -> "Verificar e-mail";
        };
        String body="Código pessoal válido por 15 minutos. Não compartilhe. Se não solicitou, ignore.\n"+code;
        try{
            if(!token.isBlank()){
                var data=Map.of("sender",Map.of("email",from),"to",List.of(Map.of("email",address)),
                        "subject",subject,"textContent",body);
                var req=HttpRequest.newBuilder(URI.create("https://api.brevo.com/v3/smtp/email"))
                    .timeout(Duration.ofSeconds(10)).header("api-key",token).header("Content-Type","application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(data))).build();
                if(http.send(req,HttpResponse.BodyHandlers.discarding()).statusCode()!=201) throw unavailable();
                return;
            }
            var message=new SimpleMailMessage();
            message.setFrom(from); message.setTo(address); message.setSubject(subject); message.setText(body);
            senders.getObject().send(message);
        } catch(InterruptedException e){Thread.currentThread().interrupt();throw unavailable();}
        catch(Exception e){throw unavailable();}
    }
}

package com.gabriel.assistentefinanceiro.config;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.*;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class BodyLimit extends OncePerRequestFilter {
    protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain) throws IOException,ServletException {
        if(!java.util.Set.of("POST","PUT","PATCH").contains(req.getMethod())) {chain.doFilter(req,res);return;}
        int max=req.getRequestURI().endsWith("/imports") || req.getRequestURI().endsWith("/approve")?524288:32768;
        if(req.getContentLengthLong()>max){ res.setStatus(413);return; }
        if(req.getContentLengthLong()<0){
            byte[] data=req.getInputStream().readNBytes(max+1);
            if(data.length>max){res.setStatus(413);return;}
            req=new HttpServletRequestWrapper(req){
                public ServletInputStream getInputStream(){
                    var input=new ByteArrayInputStream(data);
                    return new ServletInputStream(){
                        public int read(){return input.read();}
                        public boolean isFinished(){return input.available()==0;}
                        public boolean isReady(){return true;}
                        public void setReadListener(ReadListener listener){throw new UnsupportedOperationException();}
                    };
                }
            };
        }
        chain.doFilter(req,res);
    }
}

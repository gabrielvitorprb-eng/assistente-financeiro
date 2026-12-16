package com.gabriel.assistentefinanceiro.config;

import java.util.*;
import org.springframework.stereotype.Component;

@Component
public class RequestLimits {
    private long window;
    private final Map<String,Integer> counts=new HashMap<>();

    public synchronized boolean allow(String bucket,int limit,long now) {
        long minute=now/60000;
        if(minute!=window) { counts.clear(); window=minute; }
        if(counts.size()>=20000 && !counts.containsKey(bucket)) return false;
        return counts.merge(bucket,1,Integer::sum)<=limit;
    }
}

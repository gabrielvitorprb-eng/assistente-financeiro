package com.gabriel.assistentefinanceiro.controller;

import com.gabriel.assistentefinanceiro.service.*;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/finora")
@RequiredArgsConstructor
public class FinanceController {
    private final Finance finance;
    private final FinanceViews views;

    @GetMapping
    Object all(@RequestAttribute Long owner) { return views.all(owner); }

    @GetMapping("/activity")
    Object activities(@RequestAttribute Long owner,@RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="") String term,@RequestParam(defaultValue="") String status){
        return views.activities(owner,page,term,status);
    }
    @GetMapping("/export")
    Object export(@RequestAttribute Long owner){return views.export(owner);}

    @PostMapping("/{action}")
    Object execute(@RequestAttribute Long owner,@PathVariable String action,
                   @RequestHeader("Idempotency-Key") UUID key,@RequestBody JsonNode body) {
        return finance.run(owner,action,body,key,false);
    }
}

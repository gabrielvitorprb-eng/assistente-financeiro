package com.gabriel.assistentefinanceiro.controller;

import com.gabriel.assistentefinanceiro.service.MuseService;
import com.gabriel.assistentefinanceiro.service.BankAccounts;
import com.gabriel.assistentefinanceiro.service.MuseService.*;
import jakarta.validation.Valid;
import java.lang.annotation.*;
import java.time.LocalDate;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/integrations/v1")
public class MuseController {
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.METHOD)
    public @interface Scope { String value(); }

    private final MuseService muse;
    private final BankAccounts bankAccounts;

    @GetMapping("/balance")
    @Scope("balance:read")
    public Balance balance(@RequestAttribute Long owner) {
        return muse.balance(owner);
    }

    @GetMapping("/accounts")
    @Scope("accounts:read")
    public List<BankAccounts.Account> accounts(@RequestAttribute Long owner) {
        return bankAccounts.list(owner);
    }

    @GetMapping("/categories")
    @Scope("categories:read")
    public List<Category> categories(@RequestAttribute Long owner) {
        return muse.categories(owner);
    }

    @GetMapping("/transactions")
    @Scope("transactions:read")
    public List<Entry> transactions(@RequestAttribute Long owner,
            @RequestParam(required = false) LocalDate from,
            @RequestParam(required = false) LocalDate to,
            @RequestParam(defaultValue = "50") int limit) {
        return muse.transactions(owner, from, to, limit);
    }

    @PostMapping("/transactions")
    @Scope("transactions:create")
    public Object create(@RequestAttribute Long owner, @RequestHeader("Idempotency-Key") UUID key,
            @Valid @RequestBody Creation request) {
        return finance.createTransaction(owner,key,request);
    }

    @PatchMapping(value="/transactions/{id}", consumes="application/json")
    @Scope("transactions:update")
    public Object update(@RequestAttribute Long owner, @PathVariable long id,
            @RequestHeader(value="Idempotency-Key",required=false) UUID key, @RequestBody byte[] body) {
        return finance.patchTransaction(owner,id,body,key);
    }

    @ExceptionHandler(Problem.class)
    ResponseEntity<?> problem(Problem e) {
        return ResponseEntity.status(e.status).body(Map.of("code", e.code, "message", e.getMessage()));
    }

    @ExceptionHandler({org.springframework.web.bind.ServletRequestBindingException.class,
            org.springframework.web.bind.MethodArgumentNotValidException.class,
            org.springframework.beans.TypeMismatchException.class,
            org.springframework.http.converter.HttpMessageNotReadableException.class})
    ResponseEntity<?> invalid(Exception e) {
        return ResponseEntity.badRequest().body(Map.of("code", "INVALID_REQUEST",
                "message", "Confira os campos, datas e Idempotency-Key (UUID)."));
    }

    private final com.gabriel.assistentefinanceiro.service.Finance finance;
    private final com.gabriel.assistentefinanceiro.service.FinanceViews views;

    @GetMapping("/cards")
    @Scope("cards:read")
    public Object cards(@RequestAttribute Long owner) {
        return views.view(owner,"cards");
    }

    @GetMapping("/invoices")
    @Scope("invoices:read")
    public Object invoices(@RequestAttribute Long owner) {
        return views.view(owner,"invoices");
    }

    @GetMapping("/goals")
    @Scope("goals:read")
    public Object goals(@RequestAttribute Long owner) {
        return views.view(owner,"goals");
    }

    @GetMapping("/budgets")
    @Scope("budgets:read")
    public Object budgets(@RequestAttribute Long owner) {
        return views.view(owner,"budgets");
    }

    @GetMapping("/installments")
    @Scope("installments:read")
    public Object installments(@RequestAttribute Long owner) {
        return views.view(owner,"installments");
    }

    @GetMapping("/summary")
    @Scope("summary:read")
    public Object summary(@RequestAttribute Long owner) {
        return views.view(owner,"summary");
    }

    @GetMapping("/due")
    @Scope("due:read")
    public Object due(@RequestAttribute Long owner) {
        return views.view(owner,"due");
    }

    @GetMapping("/transfers")
    @Scope("transfers:read")
    public Object transfers(@RequestAttribute Long owner) {
        return views.view(owner,"transfers");
    }

    @PostMapping("/accounts")
    @Scope("accounts:create")
    public Object accounts(@RequestAttribute Long owner,@RequestHeader("Idempotency-Key") UUID key,
            @RequestBody tools.jackson.databind.JsonNode body) {
        return finance.reply(finance.run(owner,"accounts",body,key,true),201);
    }

    @PostMapping("/categories")
    @Scope("categories:create")
    public Object categories(@RequestAttribute Long owner,@RequestHeader("Idempotency-Key") UUID key,
            @RequestBody tools.jackson.databind.JsonNode body) {
        return finance.reply(finance.run(owner,"categories",body,key,true),201);
    }

    @PostMapping("/categories/update")
    @Scope("categories:update")
    public Object categoryupdate(@RequestAttribute Long owner,@RequestHeader("Idempotency-Key") UUID key,
            @RequestBody tools.jackson.databind.JsonNode body) {
        return finance.reply(finance.run(owner,"category-update",body,key,true),201);
    }

    @PostMapping("/transactions/delete-request")
    @Scope("transactions:delete")
    public Object delete(@RequestAttribute Long owner,@RequestHeader("Idempotency-Key") UUID key,
            @RequestBody tools.jackson.databind.JsonNode body) {
        return finance.reply(finance.run(owner,"delete",body,key,true),201);
    }

    @PostMapping("/installments")
    @Scope("installments:create")
    public Object installments(@RequestAttribute Long owner,@RequestHeader("Idempotency-Key") UUID key,
            @RequestBody tools.jackson.databind.JsonNode body) {
        return finance.reply(finance.run(owner,"installments",body,key,true),201);
    }

    @PostMapping("/installments/update")
    @Scope("installments:update")
    public Object seriesupdate(@RequestAttribute Long owner,@RequestHeader("Idempotency-Key") UUID key,
            @RequestBody tools.jackson.databind.JsonNode body) {
        return finance.reply(finance.run(owner,"series-update",body,key,true),201);
    }

    @PostMapping("/transfers")
    @Scope("transfers:create")
    public Object transfers(@RequestAttribute Long owner,@RequestHeader("Idempotency-Key") UUID key,
            @RequestBody tools.jackson.databind.JsonNode body) {
        return finance.reply(finance.run(owner,"transfers",body,key,true),201);
    }

    @PostMapping("/cards")
    @Scope("cards:create")
    public Object cards(@RequestAttribute Long owner,@RequestHeader("Idempotency-Key") UUID key,
            @RequestBody tools.jackson.databind.JsonNode body) {
        return finance.reply(finance.run(owner,"cards",body,key,true),201);
    }

    @PostMapping("/cards/update")
    @Scope("cards:update")
    public Object cardupdate(@RequestAttribute Long owner,@RequestHeader("Idempotency-Key") UUID key,
            @RequestBody tools.jackson.databind.JsonNode body) {
        return finance.reply(finance.run(owner,"card-update",body,key,true),201);
    }

    @PostMapping("/invoices/pay")
    @Scope("invoices:pay")
    public Object invoicepay(@RequestAttribute Long owner,@RequestHeader("Idempotency-Key") UUID key,
            @RequestBody tools.jackson.databind.JsonNode body) {
        return finance.reply(finance.run(owner,"invoice-pay",body,key,true),201);
    }

    @PostMapping("/imports")
    @Scope("imports:create")
    public Object imports(@RequestAttribute Long owner,@RequestHeader("Idempotency-Key") UUID key,
            @RequestBody tools.jackson.databind.JsonNode body) {
        return finance.reply(finance.run(owner,"imports",body,key,true),201);
    }

    @PostMapping("/goals")
    @Scope("goals:create")
    public Object goals(@RequestAttribute Long owner,@RequestHeader("Idempotency-Key") UUID key,
            @RequestBody tools.jackson.databind.JsonNode body) {
        return finance.reply(finance.run(owner,"goals",body,key,true),201);
    }

    @PostMapping("/goals/update")
    @Scope("goals:update")
    public Object goalsupdate(@RequestAttribute Long owner,@RequestHeader("Idempotency-Key") UUID key,
            @RequestBody tools.jackson.databind.JsonNode body) {
        return finance.reply(finance.run(owner,"goal-update",body,key,true),201);
    }

    @PostMapping("/contributions")
    @Scope("contributions:create")
    public Object contributions(@RequestAttribute Long owner,@RequestHeader("Idempotency-Key") UUID key,
            @RequestBody tools.jackson.databind.JsonNode body) {
        return finance.reply(finance.run(owner,"contributions",body,key,true),201);
    }

    @PostMapping("/budgets")
    @Scope("budgets:update")
    public Object budgets(@RequestAttribute Long owner,@RequestHeader("Idempotency-Key") UUID key,
            @RequestBody tools.jackson.databind.JsonNode body) {
        return finance.reply(finance.run(owner,"budgets",body,key,true),201);
    }

    @PostMapping("/recurrences")
    @Scope("recurrences:create")
    public Object recurrences(@RequestAttribute Long owner,@RequestHeader("Idempotency-Key") UUID key,
            @RequestBody tools.jackson.databind.JsonNode body) {
        return finance.reply(finance.run(owner,"recurrences",body,key,true),201);
    }
}

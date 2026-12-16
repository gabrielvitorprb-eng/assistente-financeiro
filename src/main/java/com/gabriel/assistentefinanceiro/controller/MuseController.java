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
    @ResponseStatus(HttpStatus.CREATED)
    @Scope("transactions:create")
    public Entry create(@RequestAttribute Long owner, @RequestHeader("Idempotency-Key") UUID key,
            @Valid @RequestBody Creation request) {
        return muse.create(owner, key, request);
    }

    @PatchMapping(value="/transactions/{id}", consumes="application/json")
    @Scope("transactions:update")
    public Entry update(@RequestAttribute Long owner, @PathVariable long id,
            @RequestHeader(value="Idempotency-Key",required=false) UUID key, @RequestBody byte[] body) {
        return muse.patch(owner,id,com.gabriel.assistentefinanceiro.service.TransactionPatch.parse(body),key);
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
    @ResponseStatus(HttpStatus.CREATED)
    public Object accounts(@RequestAttribute Long owner,@RequestHeader("Idempotency-Key") UUID key,
            @RequestBody tools.jackson.databind.JsonNode body) {
        return finance.run(owner,"accounts",body,key,true);
    }

    @PostMapping("/categories")
    @Scope("categories:create")
    @ResponseStatus(HttpStatus.CREATED)
    public Object categories(@RequestAttribute Long owner,@RequestHeader("Idempotency-Key") UUID key,
            @RequestBody tools.jackson.databind.JsonNode body) {
        return finance.run(owner,"categories",body,key,true);
    }

    @PostMapping("/categories/update")
    @Scope("categories:update")
    @ResponseStatus(HttpStatus.CREATED)
    public Object categoryupdate(@RequestAttribute Long owner,@RequestHeader("Idempotency-Key") UUID key,
            @RequestBody tools.jackson.databind.JsonNode body) {
        return finance.run(owner,"category-update",body,key,true);
    }

    @PostMapping("/transactions/delete-request")
    @Scope("transactions:delete")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Object delete(@RequestAttribute Long owner,@RequestHeader("Idempotency-Key") UUID key,
            @RequestBody tools.jackson.databind.JsonNode body) {
        return finance.run(owner,"delete",body,key,true);
    }

    @PostMapping("/installments")
    @Scope("installments:create")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Object installments(@RequestAttribute Long owner,@RequestHeader("Idempotency-Key") UUID key,
            @RequestBody tools.jackson.databind.JsonNode body) {
        return finance.run(owner,"installments",body,key,true);
    }

    @PostMapping("/installments/update")
    @Scope("installments:update")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Object seriesupdate(@RequestAttribute Long owner,@RequestHeader("Idempotency-Key") UUID key,
            @RequestBody tools.jackson.databind.JsonNode body) {
        return finance.run(owner,"series-update",body,key,true);
    }

    @PostMapping("/transfers")
    @Scope("transfers:create")
    @ResponseStatus(HttpStatus.CREATED)
    public Object transfers(@RequestAttribute Long owner,@RequestHeader("Idempotency-Key") UUID key,
            @RequestBody tools.jackson.databind.JsonNode body) {
        return finance.run(owner,"transfers",body,key,true);
    }

    @PostMapping("/cards")
    @Scope("cards:create")
    @ResponseStatus(HttpStatus.CREATED)
    public Object cards(@RequestAttribute Long owner,@RequestHeader("Idempotency-Key") UUID key,
            @RequestBody tools.jackson.databind.JsonNode body) {
        return finance.run(owner,"cards",body,key,true);
    }

    @PostMapping("/cards/update")
    @Scope("cards:update")
    @ResponseStatus(HttpStatus.CREATED)
    public Object cardupdate(@RequestAttribute Long owner,@RequestHeader("Idempotency-Key") UUID key,
            @RequestBody tools.jackson.databind.JsonNode body) {
        return finance.run(owner,"card-update",body,key,true);
    }

    @PostMapping("/invoices/pay")
    @Scope("invoices:pay")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Object invoicepay(@RequestAttribute Long owner,@RequestHeader("Idempotency-Key") UUID key,
            @RequestBody tools.jackson.databind.JsonNode body) {
        return finance.run(owner,"invoice-pay",body,key,true);
    }

    @PostMapping("/imports")
    @Scope("imports:create")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Object imports(@RequestAttribute Long owner,@RequestHeader("Idempotency-Key") UUID key,
            @RequestBody tools.jackson.databind.JsonNode body) {
        return finance.run(owner,"imports",body,key,true);
    }
}

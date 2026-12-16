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
}

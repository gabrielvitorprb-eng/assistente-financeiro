package com.gabriel.assistentefinanceiro.controller;

import com.gabriel.assistentefinanceiro.service.BankAccounts;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/contas-bancarias")
@RequiredArgsConstructor
public class ContaBancariaController {
    private final BankAccounts accounts;
    public record Request(@NotBlank @Size(max=100) String nome) {}

    @GetMapping
    public List<BankAccounts.Account> listar(@RequestAttribute Long owner) {
        return accounts.list(owner);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BankAccounts.Account criar(@RequestAttribute Long owner, @Valid @RequestBody Request request) {
        return accounts.create(owner, request.nome());
    }
}

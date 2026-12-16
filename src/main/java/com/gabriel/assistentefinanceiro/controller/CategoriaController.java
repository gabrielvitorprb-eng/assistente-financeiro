package com.gabriel.assistentefinanceiro.controller;

import com.gabriel.assistentefinanceiro.dto.CategoriaRequest;
import com.gabriel.assistentefinanceiro.dto.CategoriaResponse;
import com.gabriel.assistentefinanceiro.service.CategoriaService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import com.gabriel.assistentefinanceiro.config.Access;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/categorias")
@RequiredArgsConstructor
public class CategoriaController {

    private final CategoriaService categoriaService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CategoriaResponse criar(@RequestAttribute Long owner, @Valid @RequestBody CategoriaRequest request) {
        Access.require(owner, request.usuarioId());
        return categoriaService.criar(request);
    }

    @GetMapping
    public List<CategoriaResponse> listar(@RequestAttribute Long owner, @RequestParam Long usuarioId) {
        Access.require(owner, usuarioId);
        return categoriaService.listar(usuarioId);
    }

    @GetMapping("/{id}")
    public CategoriaResponse buscar(@RequestAttribute Long owner, @PathVariable Long id) {
        Access.require(owner, categoriaService.buscar(id).usuarioId());
        return categoriaService.buscar(id);
    }

    @PutMapping("/{id}")
    public CategoriaResponse atualizar(@RequestAttribute Long owner, @PathVariable Long id, @Valid @RequestBody CategoriaRequest request) {
        Access.require(owner, categoriaService.buscar(id).usuarioId());
        Access.require(owner, request.usuarioId());
        return categoriaService.atualizar(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@RequestAttribute Long owner, @PathVariable Long id) {
        Access.require(owner, categoriaService.buscar(id).usuarioId());
        categoriaService.excluir(id);
    }
}

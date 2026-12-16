package com.gabriel.assistentefinanceiro.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public record UsuarioRegistroRequest(
        @NotBlank String nome,
        @NotBlank @Email String email,
        @NotBlank @jakarta.validation.constraints.Size(min = 8, max = 72) String senha,
        @NotBlank String telefoneWhatsapp
) {
}

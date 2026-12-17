package com.gabriel.assistentefinanceiro.exception;

import java.util.Map;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice
public class UnexpectedErrors {
    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<?> storage(DataAccessException e) {
        return ResponseEntity.status(503).body(Map.of("code","STORAGE_UNAVAILABLE",
                "message","Não foi possível concluir. Confira os registros antes de tentar novamente."));
    }
}

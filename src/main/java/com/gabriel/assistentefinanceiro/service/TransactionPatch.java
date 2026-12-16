package com.gabriel.assistentefinanceiro.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import tools.jackson.databind.*;
import tools.jackson.databind.json.JsonMapper;
import static com.gabriel.assistentefinanceiro.service.MuseService.*;

public record TransactionPatch(BigDecimal amount, String description, Long categoryId,
                               Long accountId, LocalDate date, Status status) {
    private static final Set<String> FIELDS = Set.of("amount","description","categoryId","accountId","date","status");
    private static final ObjectMapper JSON = JsonMapper.builder()
            .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS,
                    DeserializationFeature.FAIL_ON_READING_DUP_TREE_KEY, DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .build();

    private static Problem invalid() {
        return new Problem(400,"INVALID_REQUEST","Confira os campos da edição. Não envie type ou valores nulos.");
    }

    private static Long id(JsonNode node) {
        if (node == null) return null;
        if (!node.isIntegralNumber() || !node.canConvertToLong() || node.asLong() <= 0) throw invalid();
        return node.asLong();
    }

    public static TransactionPatch parse(byte[] body) {
        try {
            JsonNode node = JSON.readTree(body);
            if (!node.isObject() || node.isEmpty() || !FIELDS.containsAll(node.propertyNames())) throw invalid();
            for (String name : node.propertyNames()) {
                if (node.get(name).isNull()) throw invalid();
            }
            String description = node.has("description") ? node.get("description").stringValue() : null;
            if (node.has("description") && (description == null || description.isBlank()
                    || description.length()>255 || description.indexOf(0)>=0)) throw invalid();
            BigDecimal amount = null;
            if (node.has("amount")) {
                if (!node.get("amount").isNumber()) throw invalid();
                amount = node.get("amount").decimalValue();
                if (amount.signum()<=0 || amount.scale()>2 || amount.precision()-amount.scale()>17) throw invalid();
            }
            if (node.has("date") && !node.get("date").asString().matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) throw invalid();
            return new TransactionPatch(amount, description, id(node.get("categoryId")), id(node.get("accountId")),
                    node.has("date") ? LocalDate.parse(node.get("date").stringValue()) : null,
                    node.has("status") ? Status.valueOf(node.get("status").stringValue()) : null);
        } catch (RuntimeException e) {
            throw invalid();
        }
    }
}

package com.example.fausto_importados_api.exception;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;

import java.sql.SQLException;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** O que a API responde quando é o banco que recusa a escrita: sem repetir a mensagem dele para quem pediu. */
class DatabaseRefusalResponseTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    // 23P01 é a constraint de períodos sobrepostos das campanhas (V11), a garantia final por trás da API
    @ParameterizedTest
    @CsvSource({
            "23P01, 409, conflict",
            "23505, 409, conflict",
            "23503, 409, conflict",
            "23514, 400, invalid_data",
            "22001, 400, invalid_data",
    })
    void aRefusedWriteAnswersByItsKind(String sqlState, int status, String code) {
        var cause = new SQLException("detalhe interno: excl_campaigns_overlap", sqlState);

        ResponseEntity<?> response = handler.handleIntegrity(new DataIntegrityViolationException("falhou", cause));

        assertThat(response.getStatusCode().value()).isEqualTo(status);
        assertThat(body(response).get("code")).isEqualTo(code);
        assertThat(response.getBody().toString()).doesNotContain("detalhe interno", "excl_campaigns_overlap");
    }

    @Test
    void contentionAsksToTryAgain() {
        var cause = new SQLException("canceling statement due to lock timeout", "55P03");

        ResponseEntity<?> response = handler.handleContention(new CannotAcquireLockException("falhou", cause));

        assertThat(response.getStatusCode().value()).isEqualTo(409);
        assertThat(response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER)).isEqualTo("1");
        assertThat(body(response).get("code")).isEqualTo("concurrent_operation");
    }

    private static Map<?, ?> body(ResponseEntity<?> response) {
        return (Map<?, ?>) response.getBody();
    }
}

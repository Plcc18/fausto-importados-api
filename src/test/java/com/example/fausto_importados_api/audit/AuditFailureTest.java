package com.example.fausto_importados_api.audit;

import com.example.fausto_importados_api.repository.AuditLogRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.PlatformTransactionManager;

import java.time.Clock;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * As ações sobre campanhas registram depois do commit: se gravar a auditoria falhasse para fora, o painel veria erro
 * numa publicação que já aconteceu.
 */
class AuditFailureTest {

    @Test
    void aTrailThatCannotBeWrittenDoesNotFailTheOperation() {
        AuditLogRepository repository = mock(AuditLogRepository.class);
        when(repository.save(any())).thenThrow(new DataAccessResourceFailureException("banco fora"));
        AuditService audit = new AuditService(
                repository, new ObjectMapper(), Clock.systemUTC(), mock(PlatformTransactionManager.class));

        assertThatCode(() -> audit.recordSuccess(
                AuditAction.CAMPAIGN_PUBLISHED, "CAMPAIGN", UUID.randomUUID(), Map.of("name", "Natal")))
                .doesNotThrowAnyException();

        verify(repository).save(any());
    }
}

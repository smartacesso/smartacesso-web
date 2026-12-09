package br.com.startjob.acesso.entrypoint.scheduler;

import br.com.startjob.acesso.core.config.SmartAcessoProperties;
import br.com.startjob.acesso.core.domain.rhid.ConfigRhid;
import br.com.startjob.acesso.core.gateway.ConfiguracaoRhidGateway;
import br.com.startjob.acesso.core.usecase.rhid.ExportarAfdRhidUseCase;
import br.com.startjob.acesso.core.usecase.rhid.ExportarRhidUseCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class RhidSchedulerTest {

    private final ConfiguracaoRhidGateway configs = mock(ConfiguracaoRhidGateway.class);
    private final ExportarRhidUseCase exportar = mock(ExportarRhidUseCase.class);
    private final SmartAcessoProperties properties = new SmartAcessoProperties();
    private final RhidScheduler scheduler = new RhidScheduler(configs, exportar, mock(ExportarAfdRhidUseCase.class),
            properties);

    @Test
    @DisplayName("Desligado por padrão: não lê configuração nem chama o RHID")
    void desligado() {
        scheduler.executar();
        verifyNoInteractions(configs, exportar);
    }

    @Test
    @DisplayName("Intervalo: primeira um minuto após subir, depois a cada N minutos")
    void intervalo() {
        ConfigRhid c = config(30, "22");
        LocalDateTime t = LocalDateTime.now().plusMinutes(2);
        assertThat(scheduler.exportacaoVence(c, t)).isTrue();
        assertThat(scheduler.exportacaoVence(c, t.plusMinutes(29))).isFalse();
        assertThat(scheduler.exportacaoVence(c, t.plusMinutes(30))).isTrue();
    }

    @Test
    @DisplayName("Sem intervalo válido: uma vez em cada hora configurada por dia; AFD idem")
    void horas() {
        ConfigRhid c = config(5, "8, 22");
        LocalDateTime oito = LocalDateTime.of(2026, 12, 9, 8, 0);
        assertThat(scheduler.exportacaoVence(c, oito)).isTrue();
        assertThat(scheduler.exportacaoVence(c, oito.plusMinutes(30))).isFalse();
        assertThat(scheduler.exportacaoVence(c, oito.plusHours(1))).isFalse();
        assertThat(scheduler.exportacaoVence(c, oito.plusDays(1))).isTrue();
        c.setAfdHorasExecucao("22");
        assertThat(scheduler.afdVence(c, oito)).isFalse();
        assertThat(scheduler.afdVence(c, oito.withHour(22))).isTrue();
    }

    private static ConfigRhid config(int intervalo, String horas) {
        ConfigRhid c = new ConfigRhid();
        c.setId(1L);
        c.setIntervaloMinutos(intervalo);
        c.setHorasExecucaoAutomatica(horas);
        return c;
    }
}

package br.com.startjob.acesso.core.usecase.relatorio;

import br.com.startjob.acesso.core.domain.relatorio.EventoPresenca;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RelatorioVisitantesRegrasTest {

    @Test
    @DisplayName("CPF parcial sem a permissão de dados sensíveis; inteiro com ela")
    void documento() {
        assertThat(RelatorioVisitantesUseCase.documento("529.982.247-25", false)).isEqualTo("529.***.***-25");
        assertThat(RelatorioVisitantesUseCase.documento("52998224725", true)).isEqualTo("52998224725");
        assertThat(RelatorioVisitantesUseCase.documento("123", false)).isNull();
        assertThat(RelatorioVisitantesUseCase.documento(null, true)).isNull();
    }

    @Test
    @DisplayName("Visitas: entrada abre, saída fecha; duas entradas seguidas viram visita sem saída")
    void visitas() {
        LocalDateTime t = LocalDateTime.of(2026, 12, 1, 9, 0);
        var r = RelatorioVisitantesUseCase.visitas(List.of(
                new EventoPresenca(1L, 7L, "SAIDA", t),
                new EventoPresenca(2L, 7L, "ENTRADA", t.plusMinutes(1)),
                new EventoPresenca(3L, 7L, "ENTRADA", t.plusMinutes(2)),
                new EventoPresenca(4L, 7L, "SAIDA", t.plusMinutes(32))));
        assertThat(r).containsExactlyInAnyOrder(
                new RelatorioVisitantesUseCase.Aberta(7L, t.plusMinutes(1), null),
                new RelatorioVisitantesUseCase.Aberta(7L, t.plusMinutes(2), t.plusMinutes(32)));
    }
}

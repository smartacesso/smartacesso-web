package br.com.startjob.acesso.core.domain.relatorio;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class CalculoOcupacaoTest {

    private static final LocalDate DIA = LocalDate.of(2026, 3, 11);
    private final List<EventoPresenca> passagens = new ArrayList<>();
    private long id;

    @Test
    @DisplayName("Quem entrou ontem à noite e não saiu está dentro à meia-noite")
    void entradaDoDiaAnterior() {
        passagem(1L, "ENTRADA", DIA.minusDays(1).atTime(22, 0));
        passagem(1L, "SAIDA", DIA.atTime(6, 30));

        CalculoOcupacao.Dia d = CalculoOcupacao.doDia(passagens, DIA, DIA.plusDays(1).atStartOfDay());

        assertThat(d.presentes()[0]).isEqualTo(1);
        assertThat(d.presentes()[6]).isEqualTo(1);
        assertThat(d.presentes()[7]).isZero();
        assertThat(d.pico()).isEqualTo(1);
        assertThat(d.horarioPico()).isEqualTo(DIA.atStartOfDay());
        assertThat(d.permanenciaMedia()).isEqualTo(510);
        assertThat(d.pessoas()).isZero();
    }

    @Test
    @DisplayName("Entrada sem saída deixa de contar depois de 24 h")
    void entradaExpira() {
        passagem(1L, "ENTRADA", DIA.minusDays(1).atTime(9, 0));

        CalculoOcupacao.Dia d = CalculoOcupacao.doDia(passagens, DIA, DIA.plusDays(1).atStartOfDay());

        assertThat(d.presentes()[8]).isEqualTo(1);
        assertThat(d.presentes()[9]).isZero();
        assertThat(d.dentroNoFim()).isZero();
        assertThat(CalculoOcupacao.dentro(passagens, DIA.atTime(8, 59))).hasSize(1);
        assertThat(CalculoOcupacao.dentro(passagens, DIA.atTime(9, 1))).isEmpty();
        assertThat(CalculoOcupacao.semSaida(passagens, DIA.atTime(9, 1))).hasSize(1);
    }

    @Test
    @DisplayName("Entrada repetida não conta duas vezes e renova o prazo; saída sem entrada é ignorada")
    void entradaRepetidaESaidaSolta() {
        passagem(2L, "SAIDA", DIA.atTime(7, 0));
        passagem(1L, "ENTRADA", DIA.atTime(8, 0));
        passagem(1L, "ENTRADA", DIA.atTime(9, 0));
        passagem(3L, "ENTRADA", DIA.atTime(9, 30));
        passagem(1L, "SAIDA", DIA.atTime(10, 0));

        CalculoOcupacao.Dia d = CalculoOcupacao.doDia(passagens, DIA, DIA.plusDays(1).atStartOfDay());

        assertThat(d.presentes()[7]).isZero();
        assertThat(d.presentes()[8]).isEqualTo(1);
        assertThat(d.presentes()[9]).isEqualTo(2);
        assertThat(d.presentes()[10]).isEqualTo(2);
        assertThat(d.presentes()[11]).isEqualTo(1);
        assertThat(d.horarioPico()).isEqualTo(DIA.atTime(9, 30));
        assertThat(d.entradas()[9]).isEqualTo(2);
        assertThat(d.saidas()[7]).isEqualTo(1);
        // A permanência conta da entrada mais recente (09:00)
        assertThat(d.permanenciaMedia()).isEqualTo(60);
        assertThat(d.pessoas()).isEqualTo(2);
    }

    @Test
    @DisplayName("Hoje: horas que ainda não chegaram ficam sem valor")
    void horasFuturas() {
        passagem(1L, "ENTRADA", DIA.atTime(8, 0));

        CalculoOcupacao.Dia d = CalculoOcupacao.doDia(passagens, DIA, DIA.atTime(10, 15));

        assertThat(d.presentes()[10]).isEqualTo(1);
        assertThat(d.presentes()[11]).isNull();
        assertThat(d.dentroNoFim()).isEqualTo(1);
    }

    private void passagem(Long pessoa, String sentido, LocalDateTime data) {
        passagens.add(new EventoPresenca(++id, pessoa, sentido, data));
    }
}

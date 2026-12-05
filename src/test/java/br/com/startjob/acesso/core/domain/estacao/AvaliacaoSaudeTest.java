package br.com.startjob.acesso.core.domain.estacao;

import br.com.startjob.acesso.core.domain.estacao.SaudeEstacao.EstadoCatraca;
import br.com.startjob.acesso.core.domain.estacao.SaudeEstacao.Situacao;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

class AvaliacaoSaudeTest {

    private static final ZoneId ZONA = ZoneId.of("America/Sao_Paulo");
    private static final LocalDateTime AGORA = LocalDateTime.of(2026, 3, 11, 15, 30);

    private static long ms(LocalDateTime t) {
        return t.atZone(ZONA).toInstant().toEpochMilli();
    }

    private static BatimentoEstacao saudavel(LocalDateTime batimento) {
        return new BatimentoEstacao(7L, "Portaria", batimento, true, true, "Catraca 1:CONNECTED",
                ms(batimento.minusMinutes(2)), ms(batimento.minusMinutes(1)), 5, null, 0, "3.4.0", 0L,
                0L, 0L, 0L, 0L, true);
    }

    @Test
    void estacaoSaudavelFicaOk() {
        SaudeEstacao s = AvaliacaoSaude.avaliar(saudavel(AGORA.minusSeconds(40)), AGORA, ZONA);
        assertThat(s.situacao()).isEqualTo(Situacao.OK);
        assertThat(s.motivos()).isEmpty();
        assertThat(s.avisos()).isEmpty();
        assertThat(s.segundosSemBatimento()).isEqualTo(40);
        assertThat(s.ultimoEnvioAcessos()).isEqualTo(AGORA.minusSeconds(40).minusMinutes(1));
    }

    @Test
    void semBatimentoHaMaisDeTresMinutosFicaSemSinal() {
        assertThat(AvaliacaoSaude.avaliar(saudavel(AGORA.minusMinutes(3)), AGORA, ZONA).situacao())
                .isEqualTo(Situacao.OK);
        assertThat(AvaliacaoSaude.avaliar(saudavel(AGORA.minusMinutes(4)), AGORA, ZONA).situacao())
                .isEqualTo(Situacao.SEM_SINAL);
    }

    @Test
    void motivosCriticosSaoOsDoLegado() {
        LocalDateTime bat = AGORA.minusSeconds(10);
        BatimentoEstacao b = new BatimentoEstacao(7L, "Portaria", bat, false, false,
                "Catraca 1:CONNECTED;Entrada: bloco A:DISCONNECTED",
                ms(bat.minusMinutes(11)), ms(bat.minusMinutes(9)), 5, null, 12, null, -150L,
                3L, 40L, 0L, 0L, false);
        SaudeEstacao s = AvaliacaoSaude.avaliar(b, AGORA, ZONA);
        assertThat(s.situacao()).isEqualTo(Situacao.CRITICA);
        // Relógio 150 s atrasado: 11 min no relógio da estação são 8 min 30 s no do servidor
        assertThat(s.motivos()).containsExactly(
                "Core parado",
                "TopData parado",
                "Catraca desconectada: Entrada: bloco A",
                "12 não girou na última hora",
                "Relógio atrasado 150 s",
                "Tempo real desconectado");
    }

    @Test
    void cadastrosParadosHaMaisDeDoisIntervalos() {
        LocalDateTime bat = AGORA.minusSeconds(10);
        BatimentoEstacao b = new BatimentoEstacao(7L, "Portaria", bat, true, true, "",
                ms(LocalDateTime.of(2026, 3, 10, 22, 5)), ms(bat.minusMinutes(1)), 5, null, null, null, null,
                null, null, null, null, null);
        SaudeEstacao s = AvaliacaoSaude.avaliar(b, AGORA, ZONA);
        assertThat(s.motivos()).containsExactly("Cadastros sem sincronizar desde 10/03 22:05");
    }

    @Test
    void estacaoSoDeCamerasNaoPrecisaDeTopData() {
        LocalDateTime bat = AGORA.minusSeconds(10);
        BatimentoEstacao b = new BatimentoEstacao(7L, "Facial", bat, true, false, null, null, null, 5, null,
                3, null, 20L, null, null, null, 2L, true);
        SaudeEstacao s = AvaliacaoSaude.avaliar(b, AGORA, ZONA);
        assertThat(s.situacao()).isEqualTo(Situacao.ATENCAO);
        assertThat(s.avisos()).containsExactly(
                "3 não girou na última hora", "Relógio adiantado 20 s", "2 cadastros sem unique id");
    }

    @Test
    void catracasLidasDoTexto() {
        assertThat(AvaliacaoSaude.catracas("A:CONNECTED; B:ONLY_ENABLED;C;;D:XYZ"))
                .extracting(SaudeEstacao.Catraca::nome, SaudeEstacao.Catraca::estado)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("A", EstadoCatraca.CONECTADA),
                        org.assertj.core.groups.Tuple.tuple("B", EstadoCatraca.MONITORADA),
                        org.assertj.core.groups.Tuple.tuple("C", EstadoCatraca.DESCONHECIDO),
                        org.assertj.core.groups.Tuple.tuple("D", EstadoCatraca.DESCONHECIDO));
        assertThat(AvaliacaoSaude.catracas(" ")).isEmpty();
    }
}

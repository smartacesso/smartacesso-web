package br.com.startjob.acesso.core.domain.relatorio;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class FaixasRefeicaoTest {

    // 2026-12-03 é quinta; 2026-12-04 é sexta
    private static LocalDateTime quinta(int h, int m) {
        return LocalDateTime.of(2026, 12, 3, h, m);
    }

    private static LocalDateTime sexta(int h, int m) {
        return LocalDateTime.of(2026, 12, 4, h, m);
    }

    @Test
    void escolheTabelaPeloNomeDaEmpresa() {
        assertThat(FaixasRefeicao.daEmpresa("Alvo Engenharia")).contains(FaixasRefeicao.ALVO);
        assertThat(FaixasRefeicao.daEmpresa("CORONA")).contains(FaixasRefeicao.RONA);
        assertThat(FaixasRefeicao.daEmpresa("Beta")).isEmpty();
        assertThat(FaixasRefeicao.daEmpresa(null)).isEmpty();
    }

    @Test
    void classificaComAsFaixasDoLegado() {
        var alvo = FaixasRefeicao.ALVO;
        assertThat(alvo.classificar(quinta(6, 30))).isEqualTo("Café da Manhã");
        assertThat(alvo.classificar(quinta(6, 51))).isEqualTo(FaixasRefeicao.FORA);
        assertThat(alvo.classificar(quinta(12, 0))).isEqualTo("Almoço");
        assertThat(alvo.classificar(quinta(1, 30))).isEqualTo("Lanche Extra Noite");
    }

    @Test
    void sextaEhPorPassagemECafeDaTarde2DeSextaCasa() {
        var rona = FaixasRefeicao.RONA;
        assertThat(rona.classificar(quinta(15, 0))).isEqualTo("Café da Tarde");
        assertThat(rona.classificar(quinta(16, 40))).isEqualTo("Café da Tarde 2");
        assertThat(rona.classificar(sexta(15, 0))).isEqualTo("Café da Tarde (Sexta)");
        assertThat(rona.classificar(sexta(15, 45))).isEqualTo("Café da Tarde 2 (Sexta)");
        assertThat(rona.classificar(sexta(16, 40))).isEqualTo(FaixasRefeicao.FORA);
        assertThat(rona.refeicoes()).startsWith("Café da Manhã", "Café da Manhã 2", "Almoço");
    }
}

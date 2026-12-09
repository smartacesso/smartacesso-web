package br.com.startjob.acesso.core.domain.salesiano;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RegrasSalesianoTest {

    private static CadastroEducacional c(String origem, String matricula, String cpf, String status) {
        return new CadastroEducacional(1, 2, origem, "Inspetoria", "123", "Colégio - Dom Bosco Centro", "Nome",
                "Masculino", matricula, "T1", "Curso", cpf, status);
    }

    @Test
    void tiposEStatus() {
        assertThat(RegrasSalesiano.tipo("folha")).isEqualTo("FUNCIONARIO");
        assertThat(RegrasSalesiano.tipo("RESPONSAVEL_TEMPORARIO")).isEqualTo("RESPONSAVEL TEMPORARIO");
        assertThat(RegrasSalesiano.tipo("OUTRA")).isNull();
        assertThat(RegrasSalesiano.responsavel("RESPONSAVEL TEMPORARIO")).isTrue();
        assertThat(RegrasSalesiano.responsavel("ALUNO")).isFalse();
        assertThat(RegrasSalesiano.permitido("177")).isTrue();
        assertThat(RegrasSalesiano.permitido("a")).isTrue();
        assertThat(RegrasSalesiano.permitido("174")).isFalse();
        assertThat(RegrasSalesiano.permitido(null)).isFalse();
    }

    @Test
    void matriculaDoResponsavelGanhaOCodigoDaOrigem() {
        assertThat(RegrasSalesiano.matricula(c("ALUNO", "0525", "1", "A"), false)).isEqualTo("0525");
        assertThat(RegrasSalesiano.matricula(c("RESPONSAVEL_PAI", "0525", "1", "A"), true)).isEqualTo("05254");
        assertThat(RegrasSalesiano.matricula(c("RESPONSAVEL_FINANCEIRO", "0525", "1", "A"), true)).isEqualTo("05256");
        assertThatThrownBy(() -> RegrasSalesiano.matricula(c("ALUNO", "0525", "1", "A"), true))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void cpfNumeroEUnidade() {
        assertThat(RegrasSalesiano.cpf("529.982.247-25")).isEqualTo("52998224725");
        assertThat(RegrasSalesiano.cpf("1234")).isEqualTo("00000001234");
        assertThat(RegrasSalesiano.cpf("0052998224725")).isEqualTo("52998224725");
        assertThat(RegrasSalesiano.cpf("--")).isNull();
        assertThat(RegrasSalesiano.numero("000123")).isEqualTo("123");
        assertThat(RegrasSalesiano.numero(null)).isEqualTo("0");
        // Como no legado, os espaços da filial saem antes de escolher a palavra.
        assertThat(RegrasSalesiano.unidade("Inspetoria", "Colégio - Dom Bosco Centro"))
                .isEqualTo("Inspetoriadomboscocentro");
        assertThat(RegrasSalesiano.palavraDaFilial("Colégio Salesiano São João")).isEqualTo("sao");
    }

    @Test
    void consolidacaoPrefereOCadastroLiberado() {
        CadastroEducacional bloqueado = c("ALUNO", "1", "529.982.247-25", "174");
        CadastroEducacional liberado = c("FOLHA", "2", "52998224725", "177");
        CadastroEducacional outro = c("ALUNO", "3", "11144477735", "174");
        assertThat(RegrasSalesiano.consolidarPorCpf(List.of(bloqueado, liberado, outro)))
                .containsExactly(liberado, outro);
        assertThat(RegrasSalesiano.consolidarPorCpf(List.of(liberado, bloqueado))).containsExactly(liberado);
    }

    @Test
    void parserLeONewDataSetEscapado() {
        String soap = "<s:Envelope><s:Body><RealizarConsultaSQLResult>&lt;NewDataSet&gt;&lt;Resultado&gt;"
                + "&lt;CODCOLIGADA&gt;1&lt;/CODCOLIGADA&gt;&lt;CODFILIAL&gt;7&lt;/CODFILIAL&gt;"
                + "&lt;ORIGEM&gt;ALUNO&lt;/ORIGEM&gt;&lt;NOME&gt;Ana &amp;amp; Bia&lt;/NOME&gt;"
                + "&lt;CPF&gt;52998224725&lt;/CPF&gt;&lt;NIVELENSINO /&gt;"
                + "&lt;/Resultado&gt;&lt;/NewDataSet&gt;</RealizarConsultaSQLResult></s:Body></s:Envelope>";
        List<CadastroEducacional> r = TotvsEducacionalParser.parse(soap);
        assertThat(r).hasSize(1);
        assertThat(r.getFirst().codFilial()).isEqualTo(7);
        assertThat(r.getFirst().nome()).isEqualTo("Ana & Bia");
        assertThat(r.getFirst().matricula()).isEmpty();
        assertThat(TotvsEducacionalParser.parse("sem dados")).isEmpty();
    }
}

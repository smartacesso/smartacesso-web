package br.com.startjob.acesso.core.domain.rhid;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RhidRegrasTest {

    @Test
    @DisplayName("CPF, PIS derivado e CNPJ como no legado")
    void documentos() {
        assertThat(RhidRegras.normalizarCpf11("123.456.789-01")).isEqualTo("12345678901");
        assertThat(RhidRegras.normalizarCpf11("1234")).isEqualTo("00000001234");
        assertThat(RhidRegras.normalizarCpf11("abc")).isNull();
        FuncionarioExterno f = new FuncionarioExterno();
        f.setCpf("12345678901");
        assertThat(RhidRegras.resolverPisNumerico(f)).isEqualTo(912345678901L);
        f.setPis("123.45678.90-1");
        assertThat(RhidRegras.resolverPisNumerico(f)).isEqualTo(12345678901L);
        assertThat(RhidRegras.validaCnpj("11.222.333/0001-81")).isTrue();
        assertThat(RhidRegras.validaCnpj("11222333000180")).isFalse();
        assertThat(RhidRegras.isCpfInformadoComoCnpj("12345678901")).isTrue();
        assertThat(RhidRegras.normalizarCnpj14("1222333000181")).isEqualTo("01222333000181");
    }

    @Test
    @DisplayName("Horários das rotinas, ids do AFD e erros não bloqueantes")
    void horasEIds() {
        assertThat(RhidRegras.parseHoras("22; 8, 8 25 x")).containsExactly(8, 22);
        assertThat(RhidRegras.resolverHoras("", 7, 22)).containsExactly(7);
        assertThat(RhidRegras.resolverHoras(null, null, 22)).containsExactly(22);
        assertThat(RhidRegras.normalizarJsonIdsEmpresas("[1, 2]")).isEqualTo("[1,2]");
        assertThat(RhidRegras.normalizarJsonIdsEmpresas("3;4")).isEqualTo("[3,4]");
        assertThatThrownBy(() -> RhidRegras.normalizarJsonIdsEmpresas("a")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RhidRegras.normalizarJsonIdsEmpresas("[]")).isInstanceOf(IllegalArgumentException.class);
        assertThat(RhidRegras.indicaErroNaoBloqueante("Já existe outro funcionário com esse PIS")).isTrue();
        assertThat(RhidRegras.indicaErroNaoBloqueante("Limite de funcionários atingido")).isTrue();
        assertThat(RhidRegras.indicaErroNaoBloqueante("Erro no RHID: timeout")).isFalse();
    }

    @Test
    @DisplayName("Consolidação por CPF: vale a admissão mais recente e o ponto vigente desse cadastro")
    void consolidacao() {
        FuncionarioExterno antigo = func("1", "100", LocalDateTime.of(2015, 1, 1, 0, 0), 1, true,
                LocalDateTime.of(2024, 1, 1, 0, 0));
        FuncionarioExterno atual = func("2", "200", LocalDateTime.of(2022, 3, 1, 0, 0), 0, false,
                LocalDateTime.of(2023, 1, 1, 0, 0));
        FuncionarioExterno outro = func("3", "300", null, 1, true, null);
        outro.setCpf("99999999999");
        List<FuncionarioExterno> r = ConsolidadorCpf.consolidar(List.of(antigo, atual, outro));
        assertThat(r).hasSize(2);
        FuncionarioExterno escolhido = r.stream().filter(f -> "200".equals(f.getMatricula())).findFirst().orElseThrow();
        assertThat(escolhido.getStatus()).isZero();
        assertThat(escolhido.getUtilizaPonto()).isFalse();
        assertThat(escolhido.getDataAlteracao()).isEqualTo(LocalDateTime.of(2024, 1, 1, 0, 0));
    }

    @Test
    @DisplayName("Parser do TOTVS: XML escapado, situação D inativa, histórico de ponto mais recente")
    void parser() {
        String inner = "<NewDataSet><Resultado><CPF>123.456.789-01</CPF><NOME>ANA</NOME><MATRICULA>7</MATRICULA>"
                + "<STATUS>1</STATUS><SITUACAOATUAL>D</SITUACAOATUAL><DATAADMISSAO>2020-02-03T00:00:00</DATAADMISSAO>"
                + "<DATAALTERACAO>2024-05-06</DATAALTERACAO><CNPJEMPRESA>11222333000181</CNPJEMPRESA>"
                + "<UTILIZAHISTORICO>1</UTILIZAHISTORICO><UTILIZAHISTORICO2>0</UTILIZAHISTORICO2>"
                + "<DATAINICIO>2023-01-01</DATAINICIO><DATAINICIO>2021-01-01</DATAINICIO></Resultado>"
                + "<Resultado><NOME>SEM CPF</NOME></Resultado></NewDataSet>";
        String soap = "<s:Envelope><s:Body><RealizarConsultaSQLResult>"
                + inner.replace("<", "&lt;").replace(">", "&gt;") + "</RealizarConsultaSQLResult></s:Body></s:Envelope>";
        List<FuncionarioExterno> r = TotvsResultadoParser.parse(soap);
        assertThat(r).hasSize(1);
        FuncionarioExterno f = r.getFirst();
        assertThat(f.getIdExterno()).isEqualTo("12345678901");
        assertThat(f.getStatus()).isZero();
        assertThat(f.getDataAlteracao()).isEqualTo(LocalDateTime.of(2024, 5, 6, 0, 0));
        assertThat(f.getUtilizaPonto()).isTrue();
        assertThat(f.getCnpjEmpresa()).isEqualTo("11222333000181");
    }

    private static FuncionarioExterno func(String id, String matricula, LocalDateTime admissao, int status,
                                           boolean ponto, LocalDateTime alteracao) {
        FuncionarioExterno f = new FuncionarioExterno();
        f.setIdExterno(id);
        f.setCpf("12345678901");
        f.setMatricula(matricula);
        f.setDataAdmissao(admissao);
        f.setStatus(status);
        f.setUtilizaPonto(ponto);
        f.setDataInicioUtilizaPonto(admissao);
        f.setDataAlteracao(alteracao);
        return f;
    }
}

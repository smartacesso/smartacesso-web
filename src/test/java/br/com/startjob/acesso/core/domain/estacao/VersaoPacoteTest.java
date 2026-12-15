package br.com.startjob.acesso.core.domain.estacao;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class VersaoPacoteTest {

    @Test
    void comparaPorNumeroENaoPorTexto() {
        assertThat(VersaoPacote.comparar("1.0.9", "1.0.10")).isNegative();
        assertThat(VersaoPacote.comparar("1.0.40", "1.0.40")).isZero();
        assertThat(VersaoPacote.comparar("1.1", "1.0.99")).isPositive();
        assertThat(VersaoPacote.comparar("1.0", "1.0.0")).isZero();
    }

    @Test
    void versaoAusenteOuInvalidaEhAMenor() {
        assertThat(VersaoPacote.comparar(null, "1.0.1")).isNegative();
        assertThat(VersaoPacote.comparar("", "1.0.1")).isNegative();
        assertThat(VersaoPacote.comparar("4.0-SNAPSHOT", "1.0.1")).isNegative();
        assertThat(VersaoPacote.valida("1.0.40")).isTrue();
        assertThat(VersaoPacote.valida("v1")).isFalse();
    }
}

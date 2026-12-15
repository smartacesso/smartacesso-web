package br.com.startjob.acesso.core.usecase.relatorio;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.OptionalLong;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class AvisoMemoriaBancoTest {

    @Test
    @DisplayName("MySQL com 8 MB avisa com os comandos; o valor é lido uma vez e guardado")
    void poucaMemoriaAvisa() {
        AtomicInteger leituras = new AtomicInteger();
        AvisoMemoriaBanco aviso = new AvisoMemoriaBanco(() -> {
            leituras.incrementAndGet();
            return OptionalLong.of(8L * 1024 * 1024);
        });

        assertThat(aviso.abaixoDoRecomendado()).isTrue();
        assertThat(aviso.aviso()).hasValueSatisfying(t -> assertThat(t)
                .contains("8 MB").contains("SET GLOBAL innodb_buffer_pool_size = 2147483648")
                .contains("innodb_buffer_pool_size=2G"));
        assertThat(leituras).hasValue(1);
    }

    @Test
    @DisplayName("2 GB ou mais, ou banco que não é MySQL: sem aviso")
    void semAviso() {
        assertThat(new AvisoMemoriaBanco(() -> OptionalLong.of(AvisoMemoriaBanco.MINIMO_BYTES)).aviso()).isEmpty();
        assertThat(new AvisoMemoriaBanco(() -> OptionalLong.of(8L * 1024 * 1024 * 1024)).aviso()).isEmpty();
        assertThat(new AvisoMemoriaBanco(OptionalLong::empty).aviso()).isEmpty();
    }

    @Test
    void tamanhoLegivel() {
        assertThat(AvisoMemoriaBanco.tamanho(8L * 1024 * 1024)).isEqualTo("8 MB");
        assertThat(AvisoMemoriaBanco.tamanho(6442450944L)).isEqualTo("6,0 GB");
    }
}

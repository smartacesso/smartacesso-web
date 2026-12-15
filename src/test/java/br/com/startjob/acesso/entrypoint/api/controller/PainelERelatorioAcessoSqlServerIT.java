package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.multibanco.BancoDeTeste;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Painel e relatório de acessos no banco real, do zero. Ver {@link BancoDeTeste}. */
@EnabledIf("br.com.startjob.acesso.multibanco.BancoDeTeste#sqlServerDisponivel")
@Import(PainelERelatorioAcessoIntegrationTest.RelogioParado.class)
class PainelERelatorioAcessoSqlServerIT extends PainelERelatorioAcessoIntegrationTest {

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry r) {
        BancoDeTeste.SQLSERVER.registrar(r);
    }
}

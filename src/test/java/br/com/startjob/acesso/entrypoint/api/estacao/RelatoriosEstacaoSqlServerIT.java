package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.multibanco.BancoDeTeste;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Relatórios da estação no banco real, do zero. Ver {@link BancoDeTeste}. */
@EnabledIf("br.com.startjob.acesso.multibanco.BancoDeTeste#sqlServerDisponivel")
class RelatoriosEstacaoSqlServerIT extends RelatoriosEstacaoIntegrationTest {

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry r) {
        BancoDeTeste.SQLSERVER.registrar(r);
    }
}

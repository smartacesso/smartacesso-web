package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.multibanco.BancoDeTeste;
import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** Sincronismo de pedestres (consultas nativas) no banco real, do zero. Ver {@link BancoDeTeste}. */
@EnabledIf("br.com.startjob.acesso.multibanco.BancoDeTeste#sqlServerDisponivel")
class SincronismoPedestresSqlServerIT extends SincronismoPedestresIntegrationTest {

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry r) {
        BancoDeTeste.SQLSERVER.registrar(r);
    }
}

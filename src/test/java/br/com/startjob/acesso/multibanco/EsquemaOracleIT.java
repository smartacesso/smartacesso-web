package br.com.startjob.acesso.multibanco;

import org.junit.jupiter.api.condition.EnabledIf;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@EnabledIf("br.com.startjob.acesso.multibanco.BancoDeTeste#oracleDisponivel")
class EsquemaOracleIT extends EsquemaMultibancoTeste {

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry r) {
        BancoDeTeste.ORACLE.registrar(r);
    }
}

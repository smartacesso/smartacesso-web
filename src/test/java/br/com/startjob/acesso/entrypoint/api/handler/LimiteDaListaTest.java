package br.com.startjob.acesso.entrypoint.api.handler;

import br.com.startjob.acesso.dataprovider.repository.PedestreRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.mock.web.MockHttpServletRequest;

import java.lang.reflect.Method;
import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class LimiteDaListaTest {

    @Test
    @DisplayName("Lista de pedestres (e a contagem) tem limite de tempo no banco")
    void listaTemLimite() {
        Method m = Arrays.stream(PedestreRepository.class.getMethods())
                .filter(x -> x.getName().equals("buscarPedestresOtimizado")).findFirst().orElseThrow();
        QueryHints hints = m.getAnnotation(QueryHints.class);
        assertThat(hints).isNotNull();
        assertThat(hints.forCounting()).isTrue();
        assertThat(hints.value()[0].name()).isEqualTo("jakarta.persistence.query.timeout");
        assertThat(Integer.parseInt(hints.value()[0].value())).isBetween(1, 59_000);
    }

    @Test
    @DisplayName("Consulta cancelada pelo limite vira 503 com orientação")
    void tempoEsgotadoVira503() {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/pedestres");
        var r = new GlobalExceptionHandler().tempoEsgotado(new QueryTimeoutException("x"), req);
        assertThat(r.getStatusCode().value()).isEqualTo(503);
        assertThat(r.getBody().toString()).contains("Use um filtro");
    }
}

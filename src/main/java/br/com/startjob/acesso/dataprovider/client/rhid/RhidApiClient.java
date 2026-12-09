package br.com.startjob.acesso.dataprovider.client.rhid;

import br.com.startjob.acesso.core.gateway.RhidApiGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.net.http.HttpClient;
import java.time.Duration;

/** Abre sessões na API do RHID com java.net.http (uma por domínio, como o RhidService do legado). */
@Component
@RequiredArgsConstructor
public class RhidApiClient implements RhidApiGateway {

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private final ObjectMapper objectMapper;

    @Override
    public Sessao abrir(String urlBase, String email, String senha, String dominio) {
        return new RhidSessaoHttp(HTTP, objectMapper, urlBase, email, senha, dominio, new RitmoRhid());
    }
}

package br.com.startjob.acesso.core.usecase.sincronismo;

import br.com.startjob.acesso.core.domain.sincronismo.DadosSincronismo;
import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.gateway.SincronismoEstacaoGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Dados que a estação baixa da web (DesktopApiService.requestAll* do legado). O cliente vem do JWT de
 * estação, nunca de fora.
 */
@Component
@RequiredArgsConstructor
public class SincronismoEstacaoUseCase {

    private final SincronismoEstacaoGateway gateway;
    private final WebPermissaoUseCase webPermissaoUseCase;

    /**
     * {@code lastsync} (epoch ms) no relógio do servidor, como o legado faz ao passar um java.util.Date
     * para a consulta: é comparado com DATA_ALTERACAO, gravada em horário local.
     */
    public static LocalDateTime desde(Long lastSync) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(lastSync != null ? lastSync : 0L), ZoneId.systemDefault());
    }

    public List<DadosSincronismo.Usuario> usuarios(Long cliente, Long lastSync) {
        return gateway.usuarios(cliente, desde(lastSync));
    }

    public List<DadosSincronismo.Local> locais(Long cliente, Long lastSync) {
        return gateway.locais(cliente, desde(lastSync));
    }

    public List<DadosSincronismo.Empresa> empresas(Long cliente, Long lastSync) {
        return gateway.empresas(cliente, desde(lastSync));
    }

    public List<DadosSincronismo.Regra> regras(Long cliente, Long lastSync) {
        return gateway.regras(cliente, desde(lastSync));
    }

    public List<DadosSincronismo.Parametro> parametros(Long cliente, Long lastSync) {
        return gateway.parametros(cliente, desde(lastSync));
    }

    public List<DadosSincronismo.Plano> planos(Long cliente, Long lastSync) {
        return gateway.planos(cliente, desde(lastSync));
    }

    public List<DadosSincronismo.PerfilPermissoes> matrizPermissoes(Long cliente) {
        List<DadosSincronismo.PerfilPermissoes> r = new ArrayList<>();
        for (Map.Entry<PerfilAcesso, Set<String>> e : webPermissaoUseCase.carregarMatrizEfetiva(cliente).entrySet()) {
            if (e.getKey() != null) {
                r.add(new DadosSincronismo.PerfilPermissoes(e.getKey().name(),
                        e.getValue() == null ? List.of() : List.copyOf(e.getValue())));
            }
        }
        return r;
    }
}

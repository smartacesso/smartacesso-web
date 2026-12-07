package br.com.startjob.acesso.core.usecase.sincronismo;

import br.com.startjob.acesso.core.domain.sincronismo.DadosSincronismo;
import br.com.startjob.acesso.core.domain.sincronismo.PedestreSincronismo;
import br.com.startjob.acesso.core.enumeration.PerfilAcesso;
import br.com.startjob.acesso.core.gateway.PedestreSincronismoGateway;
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
    private final PedestreSincronismoGateway pedestreGateway;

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


    /** Versão do desktop a partir da qual todas as digitais descem, não só as alteradas. */
    static final double VERSAO_TODAS_DIGITAIS = 3.09d;
    /** Teto de página do legado (recuperaIdsPedestresParaSync). */
    static final int LIMITE_PAGINA = 200;

    /**
     * Pedestres alterados desde lastsync (DesktopApiService.requestAll do legado). Com {@code limite} > 0
     * pagina por id ({@code depoisDe}), até 200 por página; sem, traz todos.
     */
    public List<PedestreSincronismo> pedestres(Long cliente, Long lastSync, double versao, String tipo,
                                               Long depoisDe, Integer limite) {
        LocalDateTime desde = desde(lastSync);
        boolean todasDigitais = versao >= VERSAO_TODAS_DIGITAIS;
        boolean paginado = limite != null && limite > 0;
        List<Long> ids = pedestreGateway.idsAlterados(cliente, desde, tipo, depoisDe != null ? depoisDe : 0L,
                paginado ? Math.min(limite, LIMITE_PAGINA) : null);
        if (ids.isEmpty()) {
            return List.of();
        }
        return pedestreGateway.carregar(ids, todasDigitais, desde, !paginado);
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

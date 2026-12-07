package br.com.startjob.acesso.core.usecase.acesso;

import br.com.startjob.acesso.core.domain.acesso.LogAcessoEstacao;
import br.com.startjob.acesso.core.gateway.AlertaPermanenciaGateway;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.gateway.PedestreGateway;
import br.com.startjob.acesso.core.gateway.RegistroAcessoGateway;
import br.com.startjob.acesso.core.usecase.notificacao.AppPushNotificationUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Acessos que a estação sobe (DesktopApiService.registerlog do legado). O cliente vem do JWT de estação.
 * Cada log é gravado na sua transação: a estação reenvia o lote quando falha, e os já gravados são
 * reconhecidos e ignorados. Depois de gravar:
 * <ul>
 *   <li>push no app para os responsáveis e gerenciais da empresa da pessoa;</li>
 *   <li>fan-out do último acesso às outras estações do cliente, menos o INDEFINIDO (o giro com a mesma
 *   data atualiza o registro e faz um fan-out só).</li>
 * </ul>
 * Reenvio já gravado não gera push nem fan-out de novo. O push do app antigo (deviceKey, porta 8085)
 * não foi portado.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RegistrarAcessosEstacaoUseCase {

    /** config.tempo.dispositivo do legado: janela em que o giro completa um INDEFINIDO. */
    public static final long SEGUNDOS_INDEFINIDO = 10;

    private final RegistroAcessoGateway gateway;
    private final PedestreGateway pedestreGateway;
    private final DesktopSyncGateway desktopSyncGateway;
    private final AppPushNotificationUseCase push;
    private final AlertaPermanenciaGateway destinatarios;

    public List<LogAcessoEstacao.Resultado> registrar(Long clienteId, List<LogAcessoEstacao> logs) {
        List<LogAcessoEstacao.Resultado> resultados = new ArrayList<>();
        for (LogAcessoEstacao log : logs) {
            Long idPedestre = gateway.resolverPedestre(clienteId, uniqueIdValido(log.pedestreUniqueId()),
                    log.idPedestreInformado());
            resultados.add(gateway.gravar(clienteId, log, idPedestre, SEGUNDOS_INDEFINIDO));
        }
        for (LogAcessoEstacao.Resultado r : resultados) {
            if (r.situacao() == LogAcessoEstacao.Situacao.IGNORADO || r.idPedestre() == null) {
                continue;
            }
            notificarApp(r);
            if (!r.log().indefinido()) {
                notificarEstacoes(r);
            }
        }
        return resultados;
    }

    private void notificarApp(LogAcessoEstacao.Resultado r) {
        try {
            String nome = gateway.nomeDoPedestre(r.idPedestre());
            if (nome == null || nome.isBlank()) {
                nome = "Pedestre";
            }
            String sentido = r.log().sentido() != null ? r.log().sentido().trim() : "acesso";
            String titulo = "Smart Acesso";
            String corpo = String.format("Acesso de %s: %s", nome, sentido);
            Set<Long> ids = new LinkedHashSet<>(destinatarios.destinatariosDaPessoa(r.idPedestre()));
            ids.remove(r.idPedestre());
            if (ids.isEmpty()) {
                return;
            }
            Map<String, String> dados = AppPushNotificationUseCase.montarPayload("acesso", "/historico",
                    r.idAcesso(), titulo, corpo);
            push.enviarParaPedestres(new ArrayList<>(ids), titulo, corpo, dados);
        } catch (RuntimeException e) {
            log.warn("Falha ao enviar push de acesso pedestre={}", r.idPedestre(), e);
        }
    }

    private void notificarEstacoes(LogAcessoEstacao.Resultado r) {
        try {
            pedestreGateway.findById(r.idPedestre()).ifPresent(p ->
                    desktopSyncGateway.notificarAcesso(p, r.log(), r.log().origemUsuarioId()));
        } catch (RuntimeException e) {
            log.warn("Falha no fan-out de acesso pedestre={}", r.idPedestre(), e);
        }
    }

    private static String uniqueIdValido(String uniqueId) {
        if (uniqueId == null) {
            return null;
        }
        String u = uniqueId.trim();
        return u.isEmpty() || "null".equalsIgnoreCase(u) ? null : u;
    }
}

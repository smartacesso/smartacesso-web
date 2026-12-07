package br.com.startjob.acesso.core.usecase.estacao;

import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.AlertaPermanenciaGateway;
import br.com.startjob.acesso.core.gateway.SolicitacaoLiberacaoGateway;
import br.com.startjob.acesso.core.gateway.UniqueIdPedestreGateway;
import br.com.startjob.acesso.core.usecase.notificacao.AppPushNotificationUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * Pedidos que só a estação faz: exceção de acesso para a gestão aprovar no app (solicitarExcecao) e o unique id
 * de pedestres antigos (garantirUniqueId, preencherUniqueIds), como o DesktopApiService do legado.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PedidosEstacaoUseCase {

    static final int MAX_MOTIVO = 200;
    static final int MAX_EQUIPAMENTO = 100;
    static final int MAX_CARTAO = 40;

    private final SolicitacaoLiberacaoGateway solicitacoes;
    private final UniqueIdPedestreGateway uniqueIds;
    private final AlertaPermanenciaGateway destinatarios;
    private final AppPushNotificationUseCase push;

    /** Grava o pedido PENDENTE e avisa os gerenciais do app; devolve o id do pedido. */
    public Long solicitarExcecao(Long idCliente, Long idPedestre, String equipamento, Long idEstacao, String motivo,
                                 String cartao) {
        if (motivo == null || motivo.isBlank()) {
            throw new BusinessException("Motivo obrigatório");
        }
        String equip = corta(equipamento, MAX_EQUIPAMENTO);
        SolicitacaoLiberacaoGateway.PedidoCriado pedido = solicitacoes.criar(idCliente, idPedestre, equip, idEstacao,
                corta(motivo.trim(), MAX_MOTIVO), corta(cartao, MAX_CARTAO), LocalDateTime.now());
        try {
            String titulo = "Liberação pendente";
            String nome = pedido.nomePedestre() != null ? pedido.nomePedestre() : cartao;
            String corpo = (nome != null ? nome : "Acesso") + " em " + (equip != null ? equip : "catraca");
            push.enviarParaPedestres(destinatarios.gerenciaisDoCliente(idCliente), titulo, corpo,
                    AppPushNotificationUseCase.montarPayload("excecao", "/excecoes", pedido.id(), titulo, corpo));
        } catch (RuntimeException e) {
            log.warn("Falha ao enviar push de exceção cliente={} pedido={}", idCliente, pedido.id(), e);
        }
        return pedido.id();
    }

    /** Unique id do pedestre do cliente (gerado se faltar); null se o pedestre não for do cliente. */
    public String garantirUniqueId(Long idCliente, Long idPedestre) {
        return uniqueIds.garantir(idCliente, idPedestre);
    }

    /** Gera o unique id de todos os pedestres do cliente que não têm; devolve quantos foram preenchidos. */
    public int preencherUniqueIds(Long idCliente) {
        int atualizados = 0;
        for (Long id : uniqueIds.semUniqueId(idCliente)) {
            if (uniqueIds.garantir(idCliente, id) != null) {
                atualizados++;
            }
        }
        return atualizados;
    }

    private static String corta(String v, int max) {
        if (v == null) {
            return null;
        }
        return v.length() > max ? v.substring(0, max) : v;
    }
}

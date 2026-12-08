package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.relatorio.PedidoExcecao;

import java.time.LocalDateTime;
import java.util.List;

public interface SolicitacaoLiberacaoGateway {

    /** Pedidos de exceção do período [inicio, fim), do mais recente para o mais antigo. */
    List<PedidoExcecao> listar(Long idCliente, LocalDateTime inicio, LocalDateTime fim, String equipamento, int limite);

    /**
     * Grava um pedido PENDENTE (PortariaOperacaoService.solicitarExcecao do legado). Um pedestre de outro cliente
     * é ignorado: o pedido fica só com o cartão.
     */
    PedidoCriado criar(Long idCliente, Long idPedestre, String equipamento, Long idEstacao, String motivo,
                       String cartao, LocalDateTime quando);

    record PedidoCriado(Long id, String nomePedestre) {
    }

    /** Pedidos PENDENTE do cliente, do mais novo para o mais antigo (findPendentes do legado). */
    List<PedidoPendente> pendentes(Long idCliente);

    /**
     * Decide um pedido do cliente (PortariaOperacaoService.decidir do legado). Aprovado grava o acesso ATIVO de
     * ENTRADA ligado ao pedido. Pedido já decidido volta como está, sem mudar nada.
     *
     * @return vazio se o pedido não for do cliente
     */
    java.util.Optional<Decisao> decidir(Long idCliente, Long id, Long idAprovador, boolean aprovar, String motivo,
                                        LocalDateTime quando);

    record PedidoPendente(Long id, String nome, String equipamento, String motivo, LocalDateTime data) {
    }

    /** @param mudou false quando o pedido já estava decidido */
    record Decisao(Long id, String status, String equipamento, Long idEstacao, boolean mudou) {
    }
}

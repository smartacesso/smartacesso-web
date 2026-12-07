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
}

package br.com.startjob.acesso.entrypoint.api.dto;

import br.com.startjob.acesso.core.domain.relatorio.PedidoExcecao;
import br.com.startjob.acesso.core.domain.relatorio.RelatorioLiberacoes;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * @param liberados todas as liberações do período (pessoas e manuais), para a parte manual
 * @param minutosMedioDecisao tempo médio entre o pedido de exceção e a decisão; null sem decisão
 */
public record RelatorioLiberacoesResponse(
        String agrupamento,
        long manuais,
        long manuaisPeriodoAnterior,
        long liberados,
        List<ContagemResponse> pontos,
        List<ContagemResponse> motivos,
        List<ContagemResponse> porEquipamento,
        long pedidosTotal,
        long aprovados,
        long recusados,
        long pendentes,
        Long minutosMedioDecisao,
        List<PedidoResponse> pedidos,
        int limitePedidos
) {
    /**
     * @param status PENDENTE, APROVADA ou RECUSADA
     * @param estacao nome da estação que pediu, quando ela já mandou batimento
     */
    public record PedidoResponse(Long id, LocalDateTime dataPedido, Long idPedestre, String nome, String tipo,
                                 String matricula, String cartao, String equipamento, Long idEstacao,
                                 String estacao, String motivo, String status, String aprovador,
                                 String motivoDecisao, LocalDateTime dataDecisao, Long minutosDecisao) {
        static PedidoResponse from(PedidoExcecao p, Map<Long, String> nomes) {
            Long minutos = p.dataDecisao() == null || p.dataPedido() == null ? null
                    : Math.max(0, Duration.between(p.dataPedido(), p.dataDecisao()).toMinutes());
            return new PedidoResponse(p.id(), p.dataPedido(), p.idPedestre(), p.nome(),
                    p.tipo() == null ? null : p.tipo().name(), p.matricula(), p.cartao(), p.equipamento(),
                    p.idEstacao(), p.idEstacao() == null ? null : nomes.get(p.idEstacao()), p.motivo(),
                    p.status(), p.aprovador(), p.motivoDecisao(), p.dataDecisao(), minutos);
        }
    }

    public static RelatorioLiberacoesResponse from(RelatorioLiberacoes r) {
        return new RelatorioLiberacoesResponse(r.agrupamento().name(), r.manuais(), r.manuaisPeriodoAnterior(),
                r.liberados(),
                r.pontos().stream().map(ContagemResponse::from).toList(),
                r.motivos().stream().map(ContagemResponse::from).toList(),
                r.porEquipamento().stream().map(ContagemResponse::from).toList(),
                r.pedidosTotal(), r.aprovados(), r.recusados(), r.pendentes(), r.minutosMedioDecisao(),
                r.pedidos().stream().map(p -> PedidoResponse.from(p, r.nomesEstacao())).toList(),
                r.limitePedidos());
    }
}

package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.relatorio.ContagemBruta;
import br.com.startjob.acesso.core.domain.relatorio.EventoPresenca;
import br.com.startjob.acesso.core.domain.relatorio.FiltroAcessos;
import br.com.startjob.acesso.core.domain.relatorio.LinhaAcesso;
import br.com.startjob.acesso.core.domain.relatorio.NegacaoBruta;
import br.com.startjob.acesso.core.domain.relatorio.OrigemAcesso;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Leitura de TB_ACESSO para painel e relatórios. Só consulta: quem grava acesso é a estação.
 * Todo filtro exige cliente e período.
 */
public interface AcessoConsultaGateway {

    Page<LinhaAcesso> buscar(FiltroAcessos filtro, Pageable pageable);

    long contar(FiltroAcessos filtro);

    /** Último acesso (qualquer resultado) de cada código de equipamento desde a data. */
    java.util.Map<String, java.time.LocalDateTime> ultimoAcessoPorEquipamento(Long idCliente,
                                                                             java.time.LocalDateTime desde);

    /**
     * Próximo lote da exportação, na ordem do relatório (data e id decrescentes), depois da última linha
     * entregue. Sem OFFSET nem contagem: cada lote começa onde o anterior parou.
     * Com {@code depoisDe} nulo, começa do mais recente.
     */
    List<LinhaAcesso> proximoLote(FiltroAcessos filtro, LinhaAcesso depoisDe, int limite);

    /** Pessoas diferentes com acesso no filtro (liberações manuais não contam). */
    long contarPessoas(FiltroAcessos filtro);

    List<ContagemBruta> contarPorHora(FiltroAcessos filtro);

    List<ContagemBruta> contarPorDia(FiltroAcessos filtro);

    List<ContagemBruta> contarPorEquipamento(FiltroAcessos filtro);

    List<ContagemBruta> contarPorRazao(FiltroAcessos filtro);

    /** Negações por pessoa (ou cartão, quando não há pessoa) e motivo. Use com tipo INATIVO. */
    List<NegacaoBruta> contarPorPessoaERazao(FiltroAcessos filtro);

    /** Passagens liberadas (TIPO = ATIVO) de pessoas cadastradas, em ordem de data. */
    default List<EventoPresenca> passagensLiberadas(Long idCliente, LocalDateTime inicio, LocalDateTime fim) {
        return passagensLiberadas(idCliente, inicio, fim, null, null);
    }

    /** Passagens liberadas filtradas por tipo de pessoa (PEDESTRE ou VISITANTE) e empresa. */
    List<EventoPresenca> passagensLiberadas(Long idCliente, LocalDateTime inicio, LocalDateTime fim,
                                            OrigemAcesso origem, Long idEmpresa);

    /** Linhas de acesso do cliente pelos IDs. */
    List<LinhaAcesso> linhasPorId(Long idCliente, Collection<Long> ids);

    /** Acessos da pessoa, do mais recente para o mais antigo. */
    List<LinhaAcesso> ultimosDoPedestre(Long idCliente, Long idPedestre, int limite);

    /** Acessos da pessoa por dia (chave yyyy-MM-dd) e TIPO no período [inicio, fim). */
    List<ContagemBruta> porDiaDoPedestre(Long idCliente, Long idPedestre, LocalDateTime inicio, LocalDateTime fim);

    /** Negações da pessoa por motivo no período [inicio, fim). */
    List<ContagemBruta> negacoesDoPedestrePorRazao(Long idCliente, Long idPedestre, LocalDateTime inicio,
                                                   LocalDateTime fim);

    /** Passagens liberadas da pessoa no período, em ordem de data (para a regra de presença). */
    List<EventoPresenca> passagensDoPedestre(Long idCliente, Long idPedestre, LocalDateTime inicio, LocalDateTime fim);

    /** Quando o último acesso do cliente chegou na web. */
    Optional<LocalDateTime> ultimoRegistroRecebido(Long idCliente);

    /** Último giro (acesso liberado) de cada equipamento do cliente desde a data. */
    java.util.Map<String, LocalDateTime> ultimoGiroPorEquipamento(Long idCliente, LocalDateTime desde);

    /** Giros (acessos liberados) de cada equipamento do cliente desde a data. */
    java.util.Map<String, Long> girosPorEquipamento(Long idCliente, LocalDateTime desde);

    /** Nomes de equipamento que aparecem nos acessos do cliente desde a data. */
    List<String> equipamentos(Long idCliente, LocalDateTime desde);
}

package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.sincronismo.PedestreSincronismo;

import java.time.LocalDateTime;
import java.util.List;

/** Consultas de pedestres do sincronismo da estação (PedestreEJB.recuperaPedestresControleAcesso* do legado). */
public interface PedestreSincronismoGateway {

    /**
     * Ids dos pedestres do cliente com DATA_ALTERACAO >= desde e id > depoisDe, do menor para o maior.
     * {@code tipo} vazio ou AMBOS não filtra. {@code limite} nulo traz todos.
     */
    List<Long> idsAlterados(Long clienteId, LocalDateTime desde, String tipo, long depoisDe, Integer limite);

    /**
     * Monta os pedestres com as listas. Sem {@code todasDigitais}, só biometrias alteradas desde
     * {@code desde}. {@code empresaVisitada} usa a empresa visitada quando houver, como a consulta sem
     * paginação do legado; a paginada usa só ID_EMPRESA.
     */
    List<PedestreSincronismo> carregar(List<Long> ids, boolean todasDigitais, LocalDateTime desde,
                                       boolean empresaVisitada);
}

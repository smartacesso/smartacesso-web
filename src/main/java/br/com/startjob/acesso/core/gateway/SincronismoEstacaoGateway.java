package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.sincronismo.DadosSincronismo;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Consultas do sincronismo da estação, iguais às named queries do legado: DATA_ALTERACAO >= desde, do id
 * menor para o maior. Usuários, locais, empresas e regras descem também removidos (a estação apaga);
 * parâmetros e planos só os ativos.
 */
public interface SincronismoEstacaoGateway {

    List<DadosSincronismo.Usuario> usuarios(Long clienteId, LocalDateTime desde);

    /** Gera o UUID do local que ainda não tem, como o legado. */
    List<DadosSincronismo.Local> locais(Long clienteId, LocalDateTime desde);

    List<DadosSincronismo.Empresa> empresas(Long clienteId, LocalDateTime desde);

    List<DadosSincronismo.Regra> regras(Long clienteId, LocalDateTime desde);

    /** Regra não removida do cliente pelo unique id ou, sem ele (ou não achando), pelo id. */
    Optional<DadosSincronismo.Regra> regra(Long clienteId, Long id, String uniqueId);

    List<DadosSincronismo.Parametro> parametros(Long clienteId, LocalDateTime desde);

    List<DadosSincronismo.Plano> planos(Long clienteId, LocalDateTime desde);
}

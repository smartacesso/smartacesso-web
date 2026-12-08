package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.app.ConsultasApp.AcessoApp;
import br.com.startjob.acesso.core.domain.app.ConsultasApp.AvisoApp;
import br.com.startjob.acesso.core.domain.app.ConsultasApp.EncomendaApp;
import br.com.startjob.acesso.core.domain.app.ConsultasApp.Pagina;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** Consultas do app mobile, sempre dentro do cliente do token (AppEJB do legado). */
public interface ConsultaAppGateway {

    /** Pessoas de quem o usuário é responsável. */
    List<Long> idsTutorados(Long pedestreId);

    /** Pedestres (tipo PEDESTRE) da mesma empresa do usuário. */
    List<Long> idsFuncionarios(Long pedestreId);

    Pagina<AcessoApp> acessos(List<Long> ids, Long idCliente, LocalDateTime inicio, LocalDateTime fim, String sentido,
                              String busca, int pagina, int tamanho);

    long contarAcessos(List<Long> ids, Long idCliente, LocalDateTime inicio, LocalDateTime fim);

    /** Do destinatário, ou de todo o cliente com {@code todas}. status: TODAS, DISPONIVEL ou ENTREGUE. */
    Pagina<EncomendaApp> encomendas(Long pedestreId, Long idCliente, LocalDateTime inicio, LocalDateTime fim,
                                    String status, String busca, int pagina, int tamanho, boolean todas);

    long contarEncomendasPendentes(Long pedestreId, Long idCliente, boolean todas);

    Optional<EncomendaApp> encomenda(Long id, Long idCliente);

    /** Marca a retirada (confirmaRetirada = S) e devolve a encomenda atualizada. */
    EncomendaApp registrarRetirada(Long id, String nome, String documento, LocalDateTime quando);

    Pagina<AvisoApp> avisos(Long idCliente, String busca, int pagina, int tamanho);

    Optional<byte[]> imagemAviso(Long id, Long idCliente);
}

package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.enumeration.TipoCadastroExterno;

import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;

public interface CadastroExternoGateway {

    CadastroExterno save(CadastroExterno cadastroExterno);

    Optional<CadastroExterno> findById(Long id);

    long countTotemPendentesByCliente(Long idCliente);

    Page<CadastroExterno> findTotemPendentesByCliente(Long idCliente, Pageable pageable);

    Optional<CadastroExterno> findTotemByIdAndCliente(Long id, Long idCliente);

    Optional<CadastroExterno> findTotemPendenteByClienteAndToken(Long idCliente, Long token);

    /** Link de convite facial ainda válido para cadastro (AGUARDANDO_CADASTRO), pelo token do link. */
    Optional<CadastroExterno> findLinkConviteAtivo(Long idCliente, Long token);

    /** Link de pré-cadastro facial do pedestre ainda válido para cadastro, pelo token do link. */
    Optional<CadastroExterno> findLinkPrecadastroAtivo(Long idCliente, Long idPedestre, Long token);

    long countPendentesByClienteAndTipo(Long idCliente, TipoCadastroExterno tipo);

    /** Pendentes do tipo, dos mais antigos para os mais novos. */
    Page<CadastroExterno> findPendentesByClienteAndTipo(Long idCliente, TipoCadastroExterno tipo, Pageable pageable);

    Optional<CadastroExterno> findByIdAndClienteAndTipo(Long id, Long idCliente, TipoCadastroExterno tipo);

    /** Cadastros internos em ERRO (completo e simplificado), dos mais novos para os mais antigos. */
    List<CadastroExterno> findErrosInternosByCliente(Long idCliente);

    /** Clientes com cadastro interno em erro que tem pessoa (o que dá para reenviar). */
    List<Long> findClientesComErrosInternos();
}

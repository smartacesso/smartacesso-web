package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.convite.Convite;

import java.time.LocalDateTime;
import java.util.List;

public interface ConviteGateway {

    /** Visitantes do cliente com fim do agendamento a partir de {@code agora}, do que vence antes. */
    List<Convite> vigentes(Long idCliente, LocalDateTime agora);

    boolean empresaDoCliente(Long idEmpresa, Long idCliente);

    /**
     * Grava o visitante, o vínculo com a regra "Convite de visitante" (criada se faltar) e o acesso:
     * QR estático no modo QR, ou o cadastro externo do link facial no modo FACE.
     *
     * @param urlPublica base da página pública do legado, terminada em "/"
     * @param validadeLink fim da validade do link facial, em epoch ms
     */
    Convite criar(Long idCliente, Long idEmpresa, String nome, String documento, LocalDateTime inicio,
                  LocalDateTime fim, boolean liberadoAgora, boolean facial, String urlPublica, long validadeLink);

    /** Dias de validade do link facial do cliente, quando configurado. */
    Integer diasValidadeLinkFacial(Long idCliente);

    /** Nome e contatos do pedestre, se ele for do cliente e não estiver removido. */
    java.util.Optional<ContatoPedestre> pedestreDoCliente(Long idCliente, Long idPedestre);

    /**
     * Grava o link de pré-cadastro facial do pedestre (CadastroFacialLinkService.gravarCadastroExternoPrecadastro
     * do legado): renova o token de um link ainda aguardando cadastro ou cria um novo.
     */
    void gravarLinkPrecadastro(Long idCliente, Long idPedestre, long validadeLink);

    record ContatoPedestre(Long id, String nome, String celular, String email) {
    }

    /** Visitante simples cadastrado pelo app (criarNovoCadastro do AppRequestService): cartão = CPF. */
    VisitanteCadastrado cadastrarVisitante(Long idCliente, String nome, String cpf, String celular, String observacoes);

    /** Empresa do pedestre do cliente, se tiver. */
    java.util.Optional<EmpresaResumo> empresaDoPedestre(Long idPedestre, Long idCliente);

    /**
     * Link de convite facial da empresa (gravarCadastroExternoConvite do legado): renova o token de um convite
     * ainda aguardando cadastro da empresa ou cria um novo, com quem gerou.
     */
    void gravarLinkConvite(Long idCliente, Long idEmpresa, Long idGerador, long validadeLink);

    record VisitanteCadastrado(Long id, String nome, String cpf, String celular) {
    }

    record EmpresaResumo(Long id, String nome) {
    }
}

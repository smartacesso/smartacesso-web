package br.com.startjob.acesso.core.usecase.totem;

import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;
import br.com.startjob.acesso.core.domain.cliente.Cliente;
import br.com.startjob.acesso.core.domain.desktop.ResultadoSyncDesktop;
import br.com.startjob.acesso.core.domain.empresa.Empresa;
import br.com.startjob.acesso.core.domain.parametro.Parametro;
import br.com.startjob.acesso.core.domain.pedestre.Pedestre;
import br.com.startjob.acesso.core.domain.pedestre.PedestreRegra;
import br.com.startjob.acesso.core.domain.regra.Regra;
import br.com.startjob.acesso.core.domain.totem.ResultadoDecisaoTotem;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.ParametroCatalogo;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.StatusDecisaoTotem;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.enumeration.TipoRegra;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.CadastroExternoGateway;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.gateway.EmpresaGateway;
import br.com.startjob.acesso.core.gateway.ParametroGateway;
import br.com.startjob.acesso.core.gateway.PedestreGateway;
import br.com.startjob.acesso.core.gateway.RegraGateway;
import br.com.startjob.acesso.core.usecase.pedestre.SalvarPedestreUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Slf4j
@RequiredArgsConstructor
@Component
public class ProcessarAprovacaoTotemUseCase {

    static final String MENSAGEM_APROVADO = "Visitante aprovado e liberado com sucesso.";
    static final String MENSAGEM_PENDENTE_FACIAL =
            "Visitante gravado, mas o envio facial falhou. A solicitação permanece pendente.";
    static final String NOTA_FACIAL_PENDENTE =
            "[Facial pendente] Falha ao enviar aos equipamentos faciais — tente aprovar novamente.";
    private static final int MAX_OBSERVACAO_TOTEM = 500;

    private final PedestreGateway pedestreGateway;
    private final EmpresaGateway empresaGateway;
    private final RegraGateway regraGateway;
    private final ParametroGateway parametroGateway;
    private final CadastroExternoGateway cadastroExternoGateway;
    private final DesktopSyncGateway desktopSyncGateway;

    /**
     * Executa a aprovação de uma solicitação pendente do totem, podendo ser chamada tanto pelo
     * fluxo autenticado ({@code usuarioAprovador != null}) quanto pelo fluxo público por token
     * ({@code usuarioAprovador == null}).
     * <p>
     * Não utiliza {@code @Transactional} no método inteiro para não manter transação/conexão aberta
     * durante a espera síncrona pelo ACK facial no WebSocket; cada persistência ocorre em sua própria
     * transação curta no gateway.
     */
    public ResultadoDecisaoTotem execute(CadastroExterno solicitacao, Usuario usuarioAprovador) {
        if (solicitacao == null
                || !StatusCadastroExterno.AGUARDANDO_APROVACAO.equals(solicitacao.getStatusCadastroExterno())) {
            throw new BusinessException("Solicitação não encontrada ou já decidida.");
        }
        if (solicitacao.getCliente() == null || solicitacao.getCliente().getId() == null) {
            throw new BusinessException("Solicitação sem cliente associado.");
        }

        Long idCliente = solicitacao.getCliente().getId();
        String cpfLimpo = solicitacao.getCpfVisitante() != null
                ? solicitacao.getCpfVisitante().replaceAll("\\D", "")
                : "";
        if (cpfLimpo.length() != 11) {
            throw new BusinessException("CPF inválido na solicitação.");
        }

        Optional<Pedestre> existenteOpt = pedestreGateway.findByCpfAndCliente(cpfLimpo, idCliente);
        if (existenteOpt.isPresent() && existenteOpt.get().isPedestre()) {
            throw new BusinessException("CPF pertence a colaborador, não visitante.");
        }

        Map<String, String> parametrosCliente = carregarParametrosCliente(idCliente);

        Pedestre pedestre = existenteOpt.orElseGet(() -> criarNovoVisitante(solicitacao.getCliente(), cpfLimpo));
        garantirDefaultsVisitante(pedestre, solicitacao.getCliente(), cpfLimpo, parametrosCliente);

        if (solicitacao.getNomeVisitante() != null && !solicitacao.getNomeVisitante().isBlank()) {
            pedestre.setNome(solicitacao.getNomeVisitante().trim());
        }
        if (solicitacao.getObservacaoTotem() != null) {
            pedestre.setObservacoes(solicitacao.getObservacaoTotem().trim());
        }
        if (solicitacao.getPrimeiraFoto() != null && solicitacao.getPrimeiraFoto().length > 0) {
            pedestre.setFoto(solicitacao.getPrimeiraFoto());
            pedestre.setDataAlteracaoFoto(LocalDateTime.now());
        }

        Empresa empresaEfetiva = aplicarEmpresaVisitada(pedestre, solicitacao.getEmpresa(), idCliente);

        if (usuarioAprovador != null) {
            pedestre.setUsuario(usuarioAprovador);
        }

        if (isCartaoVazioOuSoZeros(pedestre.getCodigoCartaoAcesso())) {
            pedestre.setCodigoCartaoAcesso(cpfLimpo);
        }

        garantirRegraPadraoVisitante(pedestre, solicitacao.getCliente());
        pedestre.reporCreditoDeEntrada();

        Pedestre pedestreSalvo = pedestreGateway.save(pedestre);

        boolean temFacial = obterBooleanParametro(parametrosCliente, ParametroCatalogo.ENVIO_FACIAL);
        ResultadoSyncDesktop envio = desktopSyncGateway.notificarCadastroAguardandoFacial(
                pedestreSalvo,
                temFacial,
                false
        );

        boolean facialOk = envio != null && envio.entregaOkParaFluxo(temFacial);
        if (facialOk) {
            LocalDateTime agora = LocalDateTime.now();
            solicitacao.setPedestre(pedestreSalvo);
            solicitacao.setStatusCadastroExterno(StatusCadastroExterno.APROVADO);
            solicitacao.setDataDecisao(agora);
            solicitacao.setDataCadastroDaFace(agora);
            solicitacao.setToken(null);
            cadastroExternoGateway.save(solicitacao);

            log.info("Solicitação totem aprovada com sucesso. idSolicitacao={}, idPedestre={}, idCliente={}",
                    solicitacao.getId(), pedestreSalvo.getId(), idCliente);

            return montarResultado(
                    StatusDecisaoTotem.APROVADO,
                    MENSAGEM_APROVADO,
                    solicitacao,
                    pedestreSalvo,
                    cpfLimpo,
                    empresaEfetiva
            );
        }

        solicitacao.setPedestre(pedestreSalvo);
        solicitacao.setStatusCadastroExterno(StatusCadastroExterno.AGUARDANDO_APROVACAO);
        solicitacao.setObservacaoTotem(anexarNotaFalhaFacial(solicitacao.getObservacaoTotem()));
        cadastroExternoGateway.save(solicitacao);

        log.warn("Solicitação totem mantida pendente após falha no envio facial. idSolicitacao={}, idPedestre={}, idCliente={}, detalhe={}",
                solicitacao.getId(), pedestreSalvo.getId(), idCliente, envio != null ? envio.detalhe() : null);

        return montarResultado(
                StatusDecisaoTotem.PENDENTE_FACIAL,
                MENSAGEM_PENDENTE_FACIAL,
                solicitacao,
                pedestreSalvo,
                cpfLimpo,
                empresaEfetiva
        );
    }

    private Pedestre criarNovoVisitante(Cliente cliente, String cpfLimpo) {
        Pedestre novo = new Pedestre();
        novo.setTipo(TipoPedestre.VISITANTE);
        novo.setStatus(Status.ATIVO);
        novo.setCliente(cliente);
        novo.setCpf(cpfLimpo);
        novo.setRemovido(false);
        novo.setSempreLiberado(false);
        novo.setHabilitarTeclado(false);
        novo.setCadastroFacialObrigatorio(false);
        novo.setEnviaSmsAoPassarNaCatraca(false);
        return novo;
    }

    private void garantirDefaultsVisitante(
            Pedestre pedestre,
            Cliente cliente,
            String cpfLimpo,
            Map<String, String> parametrosCliente
    ) {
        pedestre.setTipo(TipoPedestre.VISITANTE);
        pedestre.setRemovido(false);
        if (pedestre.getCliente() == null) {
            pedestre.setCliente(cliente);
        }
        if (pedestre.getCpf() == null || pedestre.getCpf().isBlank()) {
            pedestre.setCpf(cpfLimpo);
        }
        if (pedestre.getStatus() == null) {
            pedestre.setStatus(Status.ATIVO);
        }
        if (pedestre.getSempreLiberado() == null) {
            pedestre.setSempreLiberado(false);
        }
        if (pedestre.getHabilitarTeclado() == null) {
            pedestre.setHabilitarTeclado(false);
        }
        if (pedestre.getCadastroFacialObrigatorio() == null) {
            pedestre.setCadastroFacialObrigatorio(false);
        }
        if (pedestre.getEnviaSmsAoPassarNaCatraca() == null) {
            pedestre.setEnviaSmsAoPassarNaCatraca(false);
        }
        if (pedestre.getUuidLocal() == null || pedestre.getUuidLocal().isBlank()) {
            String localPadraoVisitante = obterValorParametro(parametrosCliente, ParametroCatalogo.LOCAL_PADRAO_VISITANTE);
            if (localPadraoVisitante != null && !localPadraoVisitante.isBlank()) {
                pedestre.setUuidLocal(localPadraoVisitante.trim());
            }
        }
    }

    private Empresa aplicarEmpresaVisitada(Pedestre pedestre, Empresa empresaSolicitacao, Long idCliente) {
        if (empresaSolicitacao == null || empresaSolicitacao.getId() == null) {
            return null;
        }
        Empresa empresaValida = empresaGateway.findById(empresaSolicitacao.getId())
                .filter(e -> !Boolean.TRUE.equals(e.getRemovido())
                        && e.getCliente() != null
                        && idCliente.equals(e.getCliente().getId()))
                .orElse(null);

        Empresa empresaEfetiva = empresaValida != null ? empresaValida : empresaSolicitacao;
        pedestre.aplicarEmpresaVisitadaInformada(empresaEfetiva);
        return empresaEfetiva;
    }

    private void garantirRegraPadraoVisitante(Pedestre visitante, Cliente cliente) {
        List<PedestreRegra> regras = visitante.getRegras() != null
                ? new ArrayList<>(visitante.getRegras())
                : new ArrayList<>();

        boolean possuiRegraAtiva = regras.stream()
                .anyMatch(r -> r != null && !Boolean.TRUE.equals(r.getRemovido()) && r.getDataRemovido() == null);

        if (!possuiRegraAtiva) {
            Regra regraPadrao = regraGateway.findByNomeAndCliente(
                            SalvarPedestreUseCase.NOME_REGRA_PADRAO_VISITANTE, cliente.getId())
                    .orElseGet(() -> regraGateway.save(Regra.builder()
                            .nome(SalvarPedestreUseCase.NOME_REGRA_PADRAO_VISITANTE)
                            .tipoPedestre(TipoPedestre.VISITANTE)
                            .tipo(TipoRegra.ACESSO_UNICO)
                            .status(Status.ATIVO)
                            .qtdeDeCreditos(1L)
                            .cliente(cliente)
                            .removido(false)
                            .build()));

            PedestreRegra pr = PedestreRegra.builder()
                    .regra(regraPadrao)
                    .qtdeDeCreditos(1L)
                    .qtdeTotalDeCreditos(1L)
                    .removido(false)
                    .build();
            regras.add(pr);
            visitante.setRegras(regras);
        }
    }

    private ResultadoDecisaoTotem montarResultado(
            StatusDecisaoTotem status,
            String mensagem,
            CadastroExterno solicitacao,
            Pedestre pedestreSalvo,
            String cpfLimpo,
            Empresa empresaEfetiva
    ) {
        Empresa empresaRetorno = empresaEfetiva != null ? empresaEfetiva : solicitacao.getEmpresa();
        return ResultadoDecisaoTotem.builder()
                .status(status)
                .mensagem(mensagem)
                .idSolicitacao(solicitacao.getId())
                .idPedestre(pedestreSalvo.getId())
                .nomeVisitante(pedestreSalvo.getNome() != null ? pedestreSalvo.getNome() : solicitacao.getNomeVisitante())
                .cpfVisitante(pedestreSalvo.getCpf() != null ? pedestreSalvo.getCpf() : cpfLimpo)
                .idEmpresa(empresaRetorno != null ? empresaRetorno.getId() : null)
                .nomeEmpresa(empresaRetorno != null ? empresaRetorno.getNome() : null)
                .build();
    }

    private String anexarNotaFalhaFacial(String observacaoAtual) {
        String obsLimpa = observacaoAtual != null ? observacaoAtual.trim() : "";
        if (obsLimpa.isEmpty()) {
            return NOTA_FACIAL_PENDENTE;
        }
        String separador = " — ";
        String combinado = obsLimpa + separador + NOTA_FACIAL_PENDENTE;
        if (combinado.length() <= MAX_OBSERVACAO_TOTEM) {
            return combinado;
        }
        int maxObs = MAX_OBSERVACAO_TOTEM - separador.length() - NOTA_FACIAL_PENDENTE.length();
        if (maxObs <= 0) {
            return NOTA_FACIAL_PENDENTE.substring(0, Math.min(NOTA_FACIAL_PENDENTE.length(), MAX_OBSERVACAO_TOTEM));
        }
        return obsLimpa.substring(0, Math.min(obsLimpa.length(), maxObs)).trim() + separador + NOTA_FACIAL_PENDENTE;
    }

    private static boolean isCartaoVazioOuSoZeros(String cartaoAtual) {
        if (cartaoAtual == null || cartaoAtual.trim().isEmpty()) {
            return true;
        }
        String digits = cartaoAtual.replaceAll("\\D", "");
        return digits.isEmpty() || digits.replace("0", "").isEmpty();
    }

    private Map<String, String> carregarParametrosCliente(Long idCliente) {
        List<Parametro> lista = parametroGateway.findAllByCliente(idCliente);
        Map<String, String> mapa = new HashMap<>();
        if (lista != null) {
            for (Parametro p : lista) {
                if (p != null && p.getNome() != null && p.getValor() != null) {
                    String nomeNormalizado = ParametroCatalogo.normalizarNomeLegado(p.getNome());
                    if (!ParametroCatalogo.isDepreciado(nomeNormalizado)) {
                        mapa.putIfAbsent(nomeNormalizado, p.getValor());
                    }
                }
            }
        }
        return mapa;
    }

    private String obterValorParametro(Map<String, String> parametrosCliente, ParametroCatalogo catalogo) {
        String valorBruto = parametrosCliente.getOrDefault(
                catalogo.getNomePersistido(),
                catalogo.getValorPadraoPersistido()
        );
        return catalogo.normalizarValorPersistidoLeitura(valorBruto);
    }

    private boolean obterBooleanParametro(Map<String, String> parametrosCliente, ParametroCatalogo catalogo) {
        String valorBruto = parametrosCliente.getOrDefault(
                catalogo.getNomePersistido(),
                catalogo.getValorPadraoPersistido()
        );
        return Boolean.TRUE.equals(catalogo.converterPersistidoParaTipado(valorBruto));
    }
}

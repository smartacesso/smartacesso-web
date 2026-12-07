package br.com.startjob.acesso.core.usecase.totem;

import br.com.startjob.acesso.core.config.SmartAcessoProperties;
import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;
import br.com.startjob.acesso.core.domain.empresa.Empresa;
import br.com.startjob.acesso.core.domain.parametro.Parametro;
import br.com.startjob.acesso.core.domain.pedestre.Pedestre;
import br.com.startjob.acesso.core.domain.pedestre.PedestreRegra;
import br.com.startjob.acesso.core.domain.regra.Regra;
import br.com.startjob.acesso.core.domain.totem.CadastroTotemInput;
import br.com.startjob.acesso.core.domain.totem.ResultadoCadastroTotem;
import br.com.startjob.acesso.core.domain.cliente.Cliente;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.ParametroCatalogo;
import br.com.startjob.acesso.core.enumeration.Status;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.StatusResultadoTotem;
import br.com.startjob.acesso.core.enumeration.TipoCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.enumeration.TipoRegra;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.CadastroExternoGateway;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.gateway.EmpresaGateway;
import br.com.startjob.acesso.core.gateway.NotificacaoAprovacaoTotemGateway;
import br.com.startjob.acesso.core.gateway.ParametroGateway;
import br.com.startjob.acesso.core.gateway.PedestreGateway;
import br.com.startjob.acesso.core.gateway.RegraGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import br.com.startjob.acesso.core.usecase.pedestre.SalvarPedestreUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;

@Slf4j
@RequiredArgsConstructor
@Component
public class CadastrarVisitanteTotemUseCase {

    private static final int FOTO_CROP_MAX_LADO_PX = 640;
    private static final int DIAS_VALIDADE_TOKEN_PADRAO = 3;

    private final PedestreGateway pedestreGateway;
    private final EmpresaGateway empresaGateway;
    private final RegraGateway regraGateway;
    private final ParametroGateway parametroGateway;
    private final CadastroExternoGateway cadastroExternoGateway;
    private final NotificacaoAprovacaoTotemGateway notificacaoAprovacaoTotemGateway;
    private final UsuarioGateway usuarioGateway;
    private final WebPermissaoUseCase webPermissaoUseCase;
    private final SmartAcessoProperties properties;
    private final DesktopSyncGateway desktopSyncGateway;

    @Transactional
    public ResultadoCadastroTotem execute(CadastroTotemInput input) {
        if (input == null) {
            throw new BusinessException("Dados do visitante não informados.");
        }

        Usuario usuarioLogado = usuarioGateway.findLoggedUser()
                .orElseThrow(() -> new BusinessException("Usuário não está logado."));

        if (usuarioLogado.getCliente() == null || usuarioLogado.getCliente().getId() == null) {
            throw new BusinessException("Usuário logado não possui cliente associado.");
        }
        Long idClienteLogado = usuarioLogado.getCliente().getId();

        Set<String> permissoes = webPermissaoUseCase.resolverPermissoesWeb(usuarioLogado);
        if (!permissoes.contains(WebPermissao.TOTEM_AUTO_VER.getCodigo())) {
            throw new BusinessException("Você não possui permissão para cadastrar visitantes pelo totem.");
        }

        return cadastrar(usuarioLogado, input);
    }

    /**
     * Totem do desktop da portaria (/access/totem/autoatendimento): o cliente vem do JWT de estação e quem
     * libera o menu é o Core. {@code operador} é o usuário da web informado pela estação, se for do cliente;
     * sem ele, o visitante fica sem usuário responsável, como no legado.
     */
    @Transactional
    public ResultadoCadastroTotem executeNaEstacao(Long idCliente, Long idOperador, CadastroTotemInput input) {
        if (input == null) {
            throw new BusinessException("Dados do visitante não informados.");
        }
        Usuario operador = idOperador == null ? null : usuarioGateway.findById(idOperador)
                .filter(u -> u.getCliente() != null && idCliente.equals(u.getCliente().getId()))
                .orElse(null);
        if (operador == null) {
            operador = new Usuario();
            operador.setCliente(Cliente.builder().id(idCliente).build());
        }
        return cadastrar(operador, input);
    }

    private ResultadoCadastroTotem cadastrar(Usuario usuarioLogado, CadastroTotemInput input) {
        Long idClienteLogado = usuarioLogado.getCliente().getId();

        String cpfLimpo = input.getCpf() != null ? input.getCpf().replaceAll("\\D", "") : "";
        if (cpfLimpo.length() != 11) {
            throw new BusinessException("Informe um CPF válido.");
        }

        if (input.getNome() == null || input.getNome().isBlank()) {
            throw new BusinessException("Preencha todos os campos obrigatórios!");
        }
        String nomeLimpo = input.getNome().trim();

        if (input.getIdEmpresa() == null) {
            throw new BusinessException("Selecione a empresa visitada!");
        }

        if (input.getFoto() == null || input.getFoto().length == 0) {
            throw new BusinessException("Capture a foto antes de concluir.");
        }

        Empresa empresa = carregarEmpresaValidaDoCliente(input.getIdEmpresa(), idClienteLogado);

        Optional<Pedestre> existenteOpt = pedestreGateway.findByCpfAndCliente(cpfLimpo, idClienteLogado);
        if (existenteOpt.isPresent() && existenteOpt.get().isPedestre()) {
            throw new BusinessException("Liberado apenas para visitantes.");
        }

        byte[] fotoComprimida = comprimirFotoJpeg(input.getFoto(), FOTO_CROP_MAX_LADO_PX);
        String observacoesLimpas = trimOrNull(input.getObservacoes());
        Map<String, String> parametrosCliente = carregarParametrosCliente(idClienteLogado);

        if (!Boolean.TRUE.equals(empresa.getAutoAtendimentoLiberado())) {
            return registrarSolicitacaoPendenteAprovacao(
                    usuarioLogado,
                    empresa,
                    cpfLimpo,
                    nomeLimpo,
                    observacoesLimpas,
                    fotoComprimida,
                    parametrosCliente
            );
        }

        return salvarVisitanteAutomatico(
                usuarioLogado,
                empresa,
                existenteOpt.orElse(null),
                cpfLimpo,
                nomeLimpo,
                observacoesLimpas,
                fotoComprimida,
                parametrosCliente
        );
    }

    private ResultadoCadastroTotem registrarSolicitacaoPendenteAprovacao(
            Usuario usuarioLogado,
            Empresa empresa,
            String cpfLimpo,
            String nomeLimpo,
            String observacoesLimpas,
            byte[] fotoComprimida,
            Map<String, String> parametrosCliente
    ) {
        Long idCliente = usuarioLogado.getCliente().getId();
        int diasValidade = obterIntParametro(
                parametrosCliente,
                ParametroCatalogo.DIAS_VALIDADE_LINK_CADASTRO_FACIAL_EXTERNO,
                DIAS_VALIDADE_TOKEN_PADRAO
        );
        long tokenAprovacao = Instant.now().plus(diasValidade, ChronoUnit.DAYS).toEpochMilli();

        CadastroExterno solicitacao = CadastroExterno.builder()
                .cliente(usuarioLogado.getCliente())
                .empresa(empresa)
                .pedestre(null)
                .tipo(TipoCadastroExterno.TOTEM_VISITANTE)
                .statusCadastroExterno(StatusCadastroExterno.AGUARDANDO_APROVACAO)
                .token(tokenAprovacao)
                .cpfVisitante(cpfLimpo)
                .nomeVisitante(nomeLimpo)
                .observacaoTotem(observacoesLimpas)
                .primeiraFoto(fotoComprimida)
                .removido(false)
                .build();

        CadastroExterno salva = cadastroExternoGateway.save(solicitacao);

        String urlAprovacao = montarUrlAprovacaoPublica(idCliente, tokenAprovacao);
        String telefoneEmpresa = (empresa.getCelular() != null && !empresa.getCelular().isBlank())
                ? empresa.getCelular()
                : empresa.getTelefone();

        notificacaoAprovacaoTotemGateway.enviarLinkAprovacao(salva, urlAprovacao, telefoneEmpresa);

        log.info("Solicitação totem registrada aguardando aprovação. idSolicitacao={}, idCliente={}, idEmpresa={}",
                salva.getId(), idCliente, empresa.getId());

        return ResultadoCadastroTotem.builder()
                .status(StatusResultadoTotem.AGUARDANDO_APROVACAO)
                .mensagem("Cadastro enviado. Aguarde a aprovação da empresa visitada.")
                .idSolicitacao(salva.getId())
                .cpf(cpfLimpo)
                .nome(nomeLimpo)
                .idEmpresa(empresa.getId())
                .nomeEmpresa(empresa.getNome())
                .build();
    }

    private ResultadoCadastroTotem salvarVisitanteAutomatico(
            Usuario usuarioLogado,
            Empresa empresa,
            Pedestre visitanteExistente,
            String cpfLimpo,
            String nomeLimpo,
            String observacoesLimpas,
            byte[] fotoComprimida,
            Map<String, String> parametrosCliente
    ) {
        Long idCliente = usuarioLogado.getCliente().getId();
        Pedestre visitante = visitanteExistente != null ? visitanteExistente : new Pedestre();

        visitante.setTipo(TipoPedestre.VISITANTE);
        visitante.setCliente(usuarioLogado.getCliente());
        visitante.setUsuario(usuarioLogado.getId() != null ? usuarioLogado : null);
        visitante.setCpf(cpfLimpo);
        visitante.setNome(nomeLimpo);
        visitante.setObservacoes(observacoesLimpas);
        visitante.setFoto(fotoComprimida);
        visitante.setDataAlteracaoFoto(LocalDateTime.now());
        visitante.setRemovido(false);

        if (visitante.getStatus() == null) {
            visitante.setStatus(Status.ATIVO);
        }
        if (visitante.getSempreLiberado() == null) {
            visitante.setSempreLiberado(false);
        }
        if (visitante.getHabilitarTeclado() == null) {
            visitante.setHabilitarTeclado(false);
        }
        if (visitante.getCadastroFacialObrigatorio() == null) {
            visitante.setCadastroFacialObrigatorio(false);
        }
        if (visitante.getEnviaSmsAoPassarNaCatraca() == null) {
            visitante.setEnviaSmsAoPassarNaCatraca(false);
        }

        visitante.aplicarEmpresaVisitadaInformada(empresa);

        if (visitante.getUuidLocal() == null || visitante.getUuidLocal().isBlank()) {
            String localPadraoVisitante = obterValorParametro(parametrosCliente, ParametroCatalogo.LOCAL_PADRAO_VISITANTE);
            if (localPadraoVisitante != null && !localPadraoVisitante.isBlank()) {
                visitante.setUuidLocal(localPadraoVisitante.trim());
            }
        }

        garantirRegraPadraoVisitante(visitante, usuarioLogado);
        visitante.reporCreditoDeEntrada();
        tratarCartaoAcessoAutomatico(visitante, idCliente, parametrosCliente);

        Pedestre salvo = pedestreGateway.save(visitante);

        boolean envioFacial = obterBooleanParametro(parametrosCliente, ParametroCatalogo.ENVIO_FACIAL);
        desktopSyncGateway.notificarCadastroMelhorEsforco(salvo, envioFacial, true);
        desktopSyncGateway.notificarSyncImediato(idCliente);

        log.info("Visitante cadastrado automaticamente via totem. idPedestre={}, idCliente={}, idEmpresa={}",
                salvo.getId(), idCliente, empresa.getId());

        return ResultadoCadastroTotem.builder()
                .status(StatusResultadoTotem.APROVADO_AUTOMATICAMENTE)
                .mensagem("Cadastro concluído com sucesso!")
                .idPedestre(salvo.getId())
                .cpf(salvo.getCpf())
                .nome(salvo.getNome())
                .idEmpresa(empresa.getId())
                .nomeEmpresa(empresa.getNome())
                .build();
    }

    private Empresa carregarEmpresaValidaDoCliente(Long idEmpresa, Long idClienteLogado) {
        Empresa empresa = empresaGateway.findById(idEmpresa)
                .orElseThrow(() -> new BusinessException("Empresa não encontrada."));

        if (Boolean.TRUE.equals(empresa.getRemovido())) {
            throw new BusinessException("Empresa não encontrada.");
        }

        if (empresa.getCliente() == null || !empresa.getCliente().getId().equals(idClienteLogado)) {
            throw new BusinessException("A empresa não pertence ao seu cliente.");
        }

        return empresa;
    }

    private void garantirRegraPadraoVisitante(Pedestre visitante, Usuario usuarioLogado) {
        List<PedestreRegra> regras = visitante.getRegras() != null
                ? new ArrayList<>(visitante.getRegras())
                : new ArrayList<>();

        boolean possuiRegraAtiva = regras.stream()
                .anyMatch(r -> r != null && !Boolean.TRUE.equals(r.getRemovido()) && r.getDataRemovido() == null);

        if (!possuiRegraAtiva) {
            Long idCliente = usuarioLogado.getCliente().getId();
            Regra regraPadrao = regraGateway.findByNomeAndCliente(
                            SalvarPedestreUseCase.NOME_REGRA_PADRAO_VISITANTE, idCliente)
                    .orElseGet(() -> regraGateway.save(Regra.builder()
                            .nome(SalvarPedestreUseCase.NOME_REGRA_PADRAO_VISITANTE)
                            .tipoPedestre(TipoPedestre.VISITANTE)
                            .tipo(TipoRegra.ACESSO_UNICO)
                            .status(Status.ATIVO)
                            .qtdeDeCreditos(1L)
                            .cliente(usuarioLogado.getCliente())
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

    private void tratarCartaoAcessoAutomatico(
            Pedestre visitante,
            Long idCliente,
            Map<String, String> parametrosCliente
    ) {
        if (!isCartaoVazioOuSoZeros(visitante.getCodigoCartaoAcesso())) {
            return;
        }
        boolean preencherAuto = obterBooleanParametro(parametrosCliente, ParametroCatalogo.PREENCHER_CARTAO_AUTO);
        if (preencherAuto) {
            int qtdeDigitos = obterIntParametro(parametrosCliente, ParametroCatalogo.ESCOLHER_QTDE_DIGITOS_CARTAO, 10);
            visitante.setCodigoCartaoAcesso(gerarCartaoUnicoPorTimestamp(idCliente, visitante.getId(), qtdeDigitos));
        }
    }

    private String gerarCartaoUnicoPorTimestamp(Long idCliente, Long idPedestre, int qtdeDigitos) {
        int size = (qtdeDigitos > 0 && qtdeDigitos <= 16) ? qtdeDigitos : 10;
        Random rnd = new Random();
        long modulo = 1L;
        for (int i = 0; i < size; i++) {
            modulo *= 10L;
        }

        for (int tentativa = 0; tentativa < 30; tentativa++) {
            long millis = System.currentTimeMillis();
            long valor = Math.abs((millis + rnd.nextInt(1000) + tentativa) % modulo);
            String codigo = SalvarPedestreUseCase.normalizarCartao(String.format("%0" + size + "d", valor));
            if (codigo == null || codigo.isEmpty()) {
                continue;
            }
            if (!pedestreGateway.existsAtivoByCartaoNormalizadoAndCliente(codigo, idCliente, idPedestre)) {
                return codigo;
            }
        }

        String fallback = String.valueOf(System.currentTimeMillis()) + (rnd.nextInt(90) + 10);
        fallback = fallback.replaceAll("\\D", "");
        if (fallback.length() > size) {
            fallback = fallback.substring(fallback.length() - size);
        }
        return SalvarPedestreUseCase.normalizarCartao(fallback);
    }

    private static boolean isCartaoVazioOuSoZeros(String cartaoAtual) {
        if (cartaoAtual == null || cartaoAtual.trim().isEmpty()) {
            return true;
        }
        String digits = cartaoAtual.replaceAll("\\D", "");
        return digits.isEmpty() || digits.replace("0", "").isEmpty();
    }

    private String montarUrlAprovacaoPublica(Long idCliente, long token) {
        String baseUrl = (properties != null
                && properties.getTotem() != null
                && properties.getTotem().getApprovalBaseUrl() != null
                && !properties.getTotem().getApprovalBaseUrl().isBlank())
                ? properties.getTotem().getApprovalBaseUrl().trim()
                : "http://localhost:5173";

        if (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        return baseUrl + "/aprovacao-totem?cliente=" + idCliente + "&token=" + token;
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

    private int obterIntParametro(Map<String, String> parametrosCliente, ParametroCatalogo catalogo, int padrao) {
        String valorBruto = parametrosCliente.getOrDefault(
                catalogo.getNomePersistido(),
                catalogo.getValorPadraoPersistido()
        );
        Object convertido = catalogo.converterPersistidoParaTipado(valorBruto);
        if (convertido instanceof Integer i && i > 0) {
            return i;
        }
        return padrao;
    }

    private String trimOrNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private byte[] comprimirFotoJpeg(byte[] original, int maxLadoPx) {
        if (original == null || original.length == 0) {
            return original;
        }
        try {
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(original));
            if (img == null) {
                return original;
            }
            int largura = img.getWidth();
            int altura = img.getHeight();
            int maiorLado = Math.max(largura, altura);
            if (maiorLado > maxLadoPx) {
                double escala = (double) maxLadoPx / maiorLado;
                largura = Math.max(1, (int) Math.round(largura * escala));
                altura = Math.max(1, (int) Math.round(altura * escala));
            }
            BufferedImage saida = new BufferedImage(largura, altura, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = saida.createGraphics();
            g.drawImage(img, 0, 0, largura, altura, null);
            g.dispose();
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            ImageIO.write(saida, "jpg", bos);
            return bos.toByteArray();
        } catch (IOException e) {
            return original;
        }
    }
}

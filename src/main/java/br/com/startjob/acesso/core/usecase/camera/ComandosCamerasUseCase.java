package br.com.startjob.acesso.core.usecase.camera;

import br.com.startjob.acesso.core.domain.desktop.ComandoDesktop;
import br.com.startjob.acesso.core.domain.desktop.ResultadoComandoDesktop;
import br.com.startjob.acesso.core.enumeration.TipoResultadoComandoDesktop;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.CamerasEstacaoGateway;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.usecase.relatorio.ContextoRelatorio;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * Tela de câmeras do legado (cameras.xhtml): situação do Hikvision na estação principal e comandos pelo canal
 * /ws/comando. A web só dispara; quem fala com as câmeras é o Core da estação.
 */
@Component
@RequiredArgsConstructor
public class ComandosCamerasUseCase {

    /** Comandos gerais aceitos (nome na tela → action do Core). */
    static final Map<String, String> GERAIS = Map.of(
            "sincronizar-faces", ComandoDesktop.SYNC_FACES,
            "reconfigurar-listeners", ComandoDesktop.SYNC_LISTENERS,
            "sincronizar-horarios", ComandoDesktop.SYNC_SCHEDULES,
            "atualizar-fotos", ComandoDesktop.SYNC_PHOTOS_FROM_WEB,
            "limpar-erros", ComandoDesktop.CLEAR_HIK_ERRORS,
            "remover-visitantes", ComandoDesktop.REMOVE_VISITORS);

    /** Formato do legado (CameraController.DATE_PATTERN, dd/MM/yyyy HH:mm), que o Core lê. */
    private static final DateTimeFormatter DATA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ContextoRelatorio contexto;
    private final DesktopSyncGateway desktop;
    private final CamerasEstacaoGateway cameras;

    public record Situacao(boolean estacaoConectada, boolean principalConectada, Boolean hikivisionOnline,
                           Integer cameraCount, List<CamerasEstacaoGateway.Camera> cameras) {
    }

    public record Resposta(boolean ok, String mensagem) {
    }

    public Situacao situacao() {
        Long cliente = contexto.exigir(WebPermissao.DISPOSITIVO_CAMERAS_VER).idCliente();
        boolean conectada = desktop.isClienteConectado(cliente);
        boolean principal = desktop.isPrincipalConectado(cliente);
        Boolean online = null;
        Integer quantidade = null;
        if (principal) {
            ResultadoComandoDesktop r = desktop.enviarComandoPrincipal(cliente,
                    ComandoDesktop.builder().action(ComandoDesktop.GET_STATUS).build());
            if (r != null && r.isOk()) {
                online = r.hikivisionOnline();
                quantidade = r.cameraCount();
            }
        }
        return new Situacao(conectada, principal, online, quantidade, cameras.listar(cliente));
    }

    public Resposta atualizarInventario() {
        Long cliente = exigirComando();
        return resposta(desktop.enviarComandoPrincipal(cliente,
                ComandoDesktop.builder().action(ComandoDesktop.REFRESH_INVENTORY).build()), "Inventário atualizado.");
    }

    public Resposta geral(String acao, LocalDate inicio, LocalDate fim, List<String> dispositivos) {
        Long cliente = exigirComando();
        String action = GERAIS.get(acao);
        if (action == null) {
            throw new BusinessException("Comando desconhecido.");
        }
        ComandoDesktop.ComandoDesktopBuilder b = ComandoDesktop.builder().action(action);
        if (ComandoDesktop.SYNC_FACES.equals(action)) {
            if (inicio != null && fim != null && fim.isBefore(inicio)) {
                throw new BusinessException("A data final não pode ser anterior à inicial.");
            }
            b.dataInicio(inicio == null ? null : DATA.format(inicio) + " 00:00");
            b.dataFim(fim == null ? null : DATA.format(fim) + " 23:59");
        }
        if (ComandoDesktop.SYNC_FACES.equals(action) || ComandoDesktop.REMOVE_VISITORS.equals(action)) {
            b.devicesToSync(dispositivos == null || dispositivos.isEmpty() ? null : List.copyOf(dispositivos));
        }
        return resposta(desktop.enviarComandoPrincipal(cliente, b.build()), "Comando enviado à estação.");
    }

    public Resposta daCamera(String acao, String devIndex) {
        Long cliente = exigirComando();
        CamerasEstacaoGateway.Camera camera = camera(cliente, devIndex);
        switch (acao) {
            case "liberar" -> {
                return desktop.liberarHikivision(cliente, camera.devIndex())
                        ? new Resposta(true, "Liberação enviada.")
                        : new Resposta(false, "Nenhuma estação conectada para liberar.");
            }
            case "testar", "reconfigurar-listener" -> {
                String action = "testar".equals(acao) ? ComandoDesktop.TEST_CAMERA : ComandoDesktop.SYNC_LISTENER;
                ComandoDesktop c = ComandoDesktop.builder().action(action).deviceId(camera.devIndex())
                        .usuarioId(camera.idEstacao()).build();
                return resposta(desktop.enviarComandoPrincipal(cliente, c),
                        "testar".equals(acao) ? "Câmera respondeu." : "Listener reconfigurado.");
            }
            default -> throw new BusinessException("Comando desconhecido.");
        }
    }

    private CamerasEstacaoGateway.Camera camera(Long cliente, String devIndex) {
        return cameras.listar(cliente).stream()
                .filter(c -> c.devIndex() != null && c.devIndex().equals(devIndex))
                .findFirst()
                .orElseThrow(() -> new BusinessException(
                        "Câmera não encontrada no inventário. Atualize o inventário e tente de novo."));
    }

    private Long exigirComando() {
        return contexto.exigir(WebPermissao.DISPOSITIVO_COMANDO_EXECUTAR).idCliente();
    }

    static Resposta resposta(ResultadoComandoDesktop r, String sucesso) {
        if (r == null) {
            return new Resposta(false, "Falha ao enviar o comando.");
        }
        if (r.tipo() == TipoResultadoComandoDesktop.OK) {
            return new Resposta(true, r.detalhe() == null || r.detalhe().isBlank() ? sucesso : r.detalhe());
        }
        if (r.tipo() == TipoResultadoComandoDesktop.BUSY) {
            return new Resposta(false, r.detalhe() == null ? "Já existe um comando em andamento." : r.detalhe());
        }
        if (r.tipo() == TipoResultadoComandoDesktop.DESCONECTADO || "principal_offline".equals(r.detalhe())) {
            return new Resposta(false, "A estação principal não está conectada.");
        }
        if ("timeout".equals(r.detalhe())) {
            return new Resposta(false, "A estação não respondeu a tempo.");
        }
        return new Resposta(false, r.detalhe() == null || r.detalhe().isBlank() ? "A estação recusou o comando."
                : r.detalhe());
    }
}

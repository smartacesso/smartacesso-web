package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.acesso.LogAcessoEstacao;
import br.com.startjob.acesso.core.domain.desktop.ComandoDesktop;
import br.com.startjob.acesso.core.domain.desktop.ResultadoComandoDesktop;
import br.com.startjob.acesso.core.domain.desktop.ResultadoSyncDesktop;
import br.com.startjob.acesso.core.domain.pedestre.Pedestre;

/**
 * Port de domínio para sincronização em tempo real com as estações desktop conectadas
 * (canais de cadastro/local e de comando).
 */
public interface DesktopSyncGateway {

    /**
     * Espalha o cadastro do pedestre/visitante às estações conectadas e, quando aplicável,
     * enfileira o envio facial em background para a estação principal (fire-and-forget).
     */
    ResultadoSyncDesktop notificarCadastro(Pedestre pedestre, boolean clienteTemFacial, boolean forcarReenvio);

    /**
     * Mesmo comportamento de {@link #notificarCadastro}, em melhor esforço (registra aviso
     * em caso de falha sem propagar exceções ao fluxo chamador).
     */
    void notificarCadastroMelhorEsforco(Pedestre pedestre, boolean clienteTemFacial, boolean forcarReenvio);

    /**
     * Espalha o cadastro e aguarda confirmação real da sincronização facial na estação principal
     * (fluxo prioritário na fila facial).
     */
    ResultadoSyncDesktop notificarCadastroAguardandoFacial(Pedestre pedestre, boolean clienteTemFacial, boolean forcarReenvio);

    /**
     * Faz fan-out do cadastro para todas as estações conectadas do cliente, podendo excluir
     * a estação de origem ({@code exceptUsuarioId}) para evitar eco em uploads vindos do desktop.
     */
    void notificarFanOut(Pedestre pedestre, Long exceptUsuarioId, boolean reenvioFacialObrigatorio);

    /**
     * Espalha o último acesso do pedestre (lastAccess*) às estações conectadas do cliente, sem foto, exceto a
     * que subiu o log ({@code exceptUsuarioId}). Fan-out do registerlog do legado.
     */
    void notificarAcesso(Pedestre pedestre, LogAcessoEstacao acesso, Long exceptUsuarioId);

    /**
     * Cadastro que veio de uma estação (uploadVisitantes): espalha às outras estações, sem eco para a de
     * origem, e, com facial, manda a face para a principal, a não ser que a origem seja a própria principal
     * (ela já tratou a Hikvision). {@code reporAcesso} repõe o crédito de entrada e obriga o reenvio da face
     * (salvamento do visitante na portaria). FacialWebSocketHelper.espalharCadastroGarantindoFacial do legado.
     */
    void espalharCadastroDaEstacao(Pedestre pedestre, boolean clienteTemFacial, Long origemUsuarioId,
                                   boolean reporAcesso);

    /**
     * Manda o deviceId a liberar pelo canal /ws/liberacao: à estação que informou essa câmera ou, se nenhuma
     * informou, à principal. False quando nenhuma estação do cliente está nesse canal.
     */
    boolean liberarHikivision(Long clienteId, String deviceId);

    /**
     * Solicita às estações conectadas do cliente que executem sincronização incremental imediata
     * a partir da web ({@code SYNC_ALL_FROM_WEB} com {@code full=false}), sem aguardar ACK.
     */
    void notificarSyncImediato(Long clienteId);

    /**
     * Envia um comando à estação principal do cliente e aguarda ACK correlacionado por {@code requestId}.
     */
    ResultadoComandoDesktop enviarComandoPrincipal(Long clienteId, ComandoDesktop comando);

    /**
     * Envia um comando a todas as estações conectadas do cliente e aguarda ACK da estação alvo.
     */
    ResultadoComandoDesktop enviarComandoTodasEstacoes(Long clienteId, ComandoDesktop comando);

    /**
     * Envia um comando a uma estação (id da conta de máquina, o sub do token dela) e aguarda o ACK.
     */
    default ResultadoComandoDesktop enviarComandoEstacao(Long clienteId, Long estacaoId, ComandoDesktop comando) {
        return ResultadoComandoDesktop.falha("nao_suportado");
    }

    /**
     * Indica se ao menos uma estação desktop do cliente está conectada no canal de cadastro.
     */
    boolean isClienteConectado(Long clienteId);

    /**
     * Indica se a estação principal do cliente está conectada no canal de cadastro.
     */
    boolean isPrincipalConectado(Long clienteId);
}

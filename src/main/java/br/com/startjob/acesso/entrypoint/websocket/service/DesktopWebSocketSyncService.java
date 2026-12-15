package br.com.startjob.acesso.entrypoint.websocket.service;

import br.com.startjob.acesso.core.config.SmartAcessoProperties;
import br.com.startjob.acesso.core.domain.acesso.LogAcessoEstacao;
import br.com.startjob.acesso.core.domain.desktop.ComandoDesktop;
import br.com.startjob.acesso.core.domain.desktop.ResultadoComandoDesktop;
import br.com.startjob.acesso.core.domain.desktop.ResultadoSyncDesktop;
import br.com.startjob.acesso.core.domain.pedestre.Pedestre;
import br.com.startjob.acesso.core.enumeration.TipoResultadoComandoDesktop;
import br.com.startjob.acesso.core.enumeration.TipoResultadoSyncDesktop;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.entrypoint.websocket.dto.WebSocketComandoAckDTO;
import br.com.startjob.acesso.entrypoint.websocket.dto.WebSocketComandoDTO;
import br.com.startjob.acesso.entrypoint.websocket.dto.WebSocketComandoPayloadDTO;
import br.com.startjob.acesso.entrypoint.websocket.dto.WebSocketPedestrianAccessDTO;
import br.com.startjob.acesso.entrypoint.websocket.session.DesktopWebSocketSessionRegistry;
import br.com.startjob.acesso.entrypoint.websocket.session.InventarioHikvisionRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Implementação de {@link DesktopSyncGateway} baseada em WebSockets Spring.
 * <p>
 * Espelha fielmente {@code FacialWebSocketHelper} e {@code WebSocketComandoHelper} do legado:
 * <ul>
 *     <li>Fan-out do cadastro ({@code envioFacial=false}) para todas as estações conectadas do cliente.</li>
 *     <li>Fila facial serializada por cliente (prioridade alta para fluxo aguardando ACK, normal para async),
 *     enviando {@code SYNC_ONE_FACE} à estação principal com retentativas e fallback no canal de cadastro.</li>
 *     <li>{@code SYNC_ALL_FROM_WEB} com {@code full=false} para sincronização incremental imediata.</li>
 *     <li>Quando invocado dentro de uma transação ativa, agenda o disparo para {@code afterCommit},
 *     evitando notificar o desktop antes da persistência ou em caso de rollback.</li>
 * </ul>
 */
@Slf4j
@Service
public class DesktopWebSocketSyncService implements DesktopSyncGateway {

    private final DesktopWebSocketSessionRegistry cadastroSessions;
    private final DesktopWebSocketSessionRegistry comandoSessions;
    private final DesktopWebSocketSessionRegistry liberacaoSessions;
    private final InventarioHikvisionRegistry inventarioHikvision;
    private final ObjectMapper objectMapper;
    private final SmartAcessoProperties properties;

    private final Map<String, FilaCliente> filasFaciais = new ConcurrentHashMap<>();

    public DesktopWebSocketSyncService(
            @Qualifier("cadastroSessionRegistry") DesktopWebSocketSessionRegistry cadastroSessions,
            @Qualifier("comandoSessionRegistry") DesktopWebSocketSessionRegistry comandoSessions,
            @Qualifier("liberacaoSessionRegistry") DesktopWebSocketSessionRegistry liberacaoSessions,
            InventarioHikvisionRegistry inventarioHikvision,
            ObjectMapper objectMapper,
            SmartAcessoProperties properties
    ) {
        this.cadastroSessions = cadastroSessions;
        this.comandoSessions = comandoSessions;
        this.liberacaoSessions = liberacaoSessions;
        this.inventarioHikvision = inventarioHikvision;
        this.objectMapper = objectMapper;
        this.properties = properties;
    }

    @Override
    public boolean liberarHikivision(Long clienteId, String deviceId) {
        if (clienteId == null || deviceId == null || deviceId.isBlank()) {
            return false;
        }
        String cliente = String.valueOf(clienteId);
        if (!liberacaoSessions.isClienteConectado(cliente)) {
            return false;
        }
        Long dona = inventarioHikvision.estacaoDoDispositivo(cliente, deviceId);
        if (dona != null) {
            liberacaoSessions.sendToUsuario(cliente, dona, deviceId);
        } else {
            liberacaoSessions.sendToPrincipal(cliente, deviceId);
        }
        return true;
    }

    @Override
    public ResultadoSyncDesktop notificarCadastro(Pedestre pedestre, boolean clienteTemFacial, boolean forcarReenvio) {
        if (pedestre == null || pedestre.getId() == null
                || pedestre.getCliente() == null || pedestre.getCliente().getId() == null) {
            return ResultadoSyncDesktop.ignorado();
        }
        String clienteId = String.valueOf(pedestre.getCliente().getId());
        if (!cadastroSessions.isClienteConectado(clienteId)) {
            log.info("Desktop nao conectado; cadastro segue no sync periodico. clienteId={} pedestreId={}",
                    clienteId, pedestre.getId());
            return ResultadoSyncDesktop.desconectado();
        }

        final Long pedestreId = pedestre.getId();
        final boolean temFoto = temFoto(pedestre);
        if (forcarReenvio) {
            pedestre.reporCreditoDeEntrada();
        }
        final String fanOutPayload = serializarCadastro(pedestre, false, forcarReenvio, true);
        final String facialFallbackPayload = (clienteTemFacial && temFoto)
                ? serializarCadastro(pedestre, true, forcarReenvio, true)
                : null;

        if (fanOutPayload == null) {
            return ResultadoSyncDesktop.falha("Falha ao serializar payload de cadastro");
        }

        executarAposCommitOuAgora(() -> {
            Thread aviso = new Thread(() -> {
                try {
                    cadastroSessions.broadcast(clienteId, fanOutPayload);
                    if (clienteTemFacial) {
                        if (!temFoto) {
                            log.info("Facial ignorado: cadastro sem foto. pedestreId={}", pedestreId);
                        } else {
                            enfileirarFacial(clienteId, new TrabalhoFacial(
                                    pedestreId, facialFallbackPayload, false, null, forcarReenvio));
                        }
                    }
                } catch (Exception e) {
                    log.warn("Falha ao notificar desktop pedestreId={}", pedestreId, e);
                }
            }, "cadastro-ws-notify-" + pedestreId);
            aviso.setDaemon(true);
            aviso.start();
        });

        return ResultadoSyncDesktop.ok();
    }

    @Override
    public void notificarCadastroMelhorEsforco(Pedestre pedestre, boolean clienteTemFacial, boolean forcarReenvio) {
        try {
            ResultadoSyncDesktop resultado = notificarCadastro(pedestre, clienteTemFacial, forcarReenvio);
            if (resultado.tipo() == TipoResultadoSyncDesktop.FALHA) {
                log.warn("Falha ao notificar desktop apos persistencia. pedestreId={} detalhe={}",
                        pedestre != null ? pedestre.getId() : null, resultado.detalhe());
            }
        } catch (Exception e) {
            log.warn("Erro inesperado ao notificar desktop em melhor esforco. pedestreId={}",
                    pedestre != null ? pedestre.getId() : null, e);
        }
    }

    @Override
    public ResultadoSyncDesktop notificarCadastroAguardandoFacial(
            Pedestre pedestre,
            boolean clienteTemFacial,
            boolean forcarReenvio
    ) {
        if (pedestre == null || pedestre.getId() == null
                || pedestre.getCliente() == null || pedestre.getCliente().getId() == null) {
            return ResultadoSyncDesktop.ignorado();
        }
        String clienteId = String.valueOf(pedestre.getCliente().getId());
        if (!cadastroSessions.isClienteConectado(clienteId)) {
            log.info("Desktop nao conectado; cadastro segue no sync periodico. clienteId={} pedestreId={}",
                    clienteId, pedestre.getId());
            return ResultadoSyncDesktop.desconectado();
        }

        if (forcarReenvio) {
            pedestre.reporCreditoDeEntrada();
        }
        String fanOutPayload = serializarCadastro(pedestre, false, forcarReenvio, true);
        if (fanOutPayload != null) {
            cadastroSessions.broadcast(clienteId, fanOutPayload);
        }

        if (!clienteTemFacial) {
            return ResultadoSyncDesktop.ok();
        }
        if (!temFoto(pedestre)) {
            log.info("Facial sincrono ignorado: cadastro sem foto. pedestreId={}", pedestre.getId());
            return ResultadoSyncDesktop.ok();
        }

        String facialFallbackPayload = serializarCadastro(pedestre, true, forcarReenvio, true);
        CompletableFuture<ResultadoSyncDesktop> espera = new CompletableFuture<>();
        enfileirarFacial(clienteId, new TrabalhoFacial(
                pedestre.getId(), facialFallbackPayload, true, espera, forcarReenvio));
        try {
            return espera.get(wsConfig().getFacialQueueTimeoutSeconds(), TimeUnit.SECONDS);
        } catch (TimeoutException e) {
            log.warn("Timeout aguardando fila facial pedestreId={}", pedestre.getId(), e);
            return ResultadoSyncDesktop.falha("timeout");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return ResultadoSyncDesktop.falha("interrompido");
        } catch (Exception e) {
            log.warn("Falha aguardando fila facial pedestreId={}", pedestre.getId(), e);
            return ResultadoSyncDesktop.falha(e.getMessage());
        }
    }

    @Override
    public void notificarFanOut(Pedestre pedestre, Long exceptUsuarioId, boolean reenvioFacialObrigatorio) {
        if (pedestre == null || pedestre.getId() == null
                || pedestre.getCliente() == null || pedestre.getCliente().getId() == null) {
            return;
        }
        String clienteId = String.valueOf(pedestre.getCliente().getId());
        if (!cadastroSessions.isClienteConectado(clienteId)) {
            log.info("Desktop nao conectado; cadastro segue no sync periodico. clienteId={} pedestreId={}",
                    clienteId, pedestre.getId());
            return;
        }
        if (reenvioFacialObrigatorio) {
            pedestre.reporCreditoDeEntrada();
        }
        String payload = serializarCadastro(pedestre, false, reenvioFacialObrigatorio, true);
        if (payload == null) {
            return;
        }
        executarAposCommitOuAgora(() -> {
            try {
                if (exceptUsuarioId != null) {
                    cadastroSessions.broadcastExceptUsuario(clienteId, exceptUsuarioId, payload);
                } else {
                    cadastroSessions.broadcast(clienteId, payload);
                }
            } catch (Exception e) {
                log.warn("Falha no fan-out WebSocket cadastro pedestreId={}", pedestre.getId(), e);
            }
        });
    }

    @Override
    public void espalharCadastroDaEstacao(Pedestre pedestre, boolean clienteTemFacial, Long origemUsuarioId,
                                          boolean reporAcesso) {
        try {
            if (pedestre == null || pedestre.getId() == null
                    || pedestre.getCliente() == null || pedestre.getCliente().getId() == null) {
                return;
            }
            String clienteId = String.valueOf(pedestre.getCliente().getId());
            notificarFanOut(pedestre, origemUsuarioId, reporAcesso);
            if (!clienteTemFacial || !cadastroSessions.isClienteConectado(clienteId)) {
                return;
            }
            if (origemUsuarioId != null && cadastroSessions.isPrincipalUsuario(clienteId, origemUsuarioId)) {
                log.info("Facial ja tratado na origem principal. usuarioId={} pedestreId={}",
                        origemUsuarioId, pedestre.getId());
                return;
            }
            if (!temFoto(pedestre)) {
                log.info("Facial ignorado: cadastro sem foto. pedestreId={}", pedestre.getId());
                return;
            }
            String facialPayload = serializarCadastro(pedestre, true, reporAcesso, true);
            Long pedestreId = pedestre.getId();
            executarAposCommitOuAgora(() -> enfileirarFacial(clienteId,
                    new TrabalhoFacial(pedestreId, facialPayload, false, null, reporAcesso)));
        } catch (Exception e) {
            log.warn("Falha ao espalhar cadastro vindo da estacao pedestreId={}",
                    pedestre != null ? pedestre.getId() : null, e);
        }
    }

    @Override
    public void notificarAcesso(Pedestre pedestre, LogAcessoEstacao acesso, Long exceptUsuarioId) {
        if (pedestre == null || pedestre.getId() == null || acesso == null
                || pedestre.getCliente() == null || pedestre.getCliente().getId() == null) {
            return;
        }
        String clienteId = String.valueOf(pedestre.getCliente().getId());
        if (!cadastroSessions.isClienteConectado(clienteId)) {
            return;
        }
        String payload;
        try {
            WebSocketPedestrianAccessDTO dto = WebSocketPedestrianAccessDTO.fromPedestre(pedestre, false, false, false);
            dto.setLastAccessDirection(acesso.sentido());
            dto.setLastAccessDateEpoch(acesso.data() == null ? null
                    : acesso.data().atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli());
            dto.setLastAccessStatus(acesso.tipo());
            dto.setLastAccessEquipament(acesso.equipamento());
            dto.setLastAccessCard(acesso.cartaoAcessoRecebido());
            dto.setLastAccessLocation(acesso.local());
            dto.setLastAccessReason(acesso.razao());
            payload = objectMapper.writeValueAsString(dto);
        } catch (Exception e) {
            log.warn("Falha ao serializar fan-out de acesso pedestreId={}", pedestre.getId(), e);
            return;
        }
        executarAposCommitOuAgora(() -> {
            try {
                if (exceptUsuarioId != null) {
                    cadastroSessions.broadcastExceptUsuario(clienteId, exceptUsuarioId, payload);
                } else {
                    cadastroSessions.broadcast(clienteId, payload);
                }
            } catch (Exception e) {
                log.warn("Falha no fan-out WebSocket de acesso pedestreId={}", pedestre.getId(), e);
            }
        });
    }

    @Override
    public void notificarSyncImediato(Long clienteId) {
        if (clienteId == null) {
            return;
        }
        String id = String.valueOf(clienteId);
        executarAposCommitOuAgora(() -> {
            try {
                if (!comandoSessions.isClienteConectado(id)) {
                    return;
                }
                WebSocketComandoPayloadDTO payload = new WebSocketComandoPayloadDTO();
                payload.setFull(Boolean.FALSE);

                WebSocketComandoDTO comando = new WebSocketComandoDTO();
                comando.setAction(WebSocketComandoDTO.SYNC_ALL_FROM_WEB);
                comando.setRequestId(UUID.randomUUID().toString());
                comando.setPayload(payload);

                comandoSessions.broadcast(id, objectMapper.writeValueAsString(comando));
                log.info("Sync imediato disparado clienteId={}", id);
            } catch (Exception e) {
                log.debug("Sync imediato nao enviado clienteId={}", clienteId, e);
            }
        });
    }

    @Override
    public ResultadoComandoDesktop enviarComandoPrincipal(Long clienteId, ComandoDesktop comando) {
        if (clienteId == null || comando == null || comando.action() == null || comando.action().isBlank()) {
            return ResultadoComandoDesktop.desconectado();
        }
        String id = String.valueOf(clienteId);
        if (!comandoSessions.isPrincipalConectado(id)) {
            log.warn("Comando sem estacao principal conectada. action={} clienteId={}", comando.action(), id);
            return ResultadoComandoDesktop.falha("principal_offline");
        }
        WebSocketComandoDTO dto = montarComandoDto(comando);
        int timeout = timeoutSegundos(dto.getAction());
        try {
            String resposta = comandoSessions.sendToPrincipalAndWait(id, objectMapper.writeValueAsString(dto), timeout);
            ResultadoComandoDesktop r = interpretarAck(dto, resposta, id, "principal");
            guardarInventarioDaPrincipal(id, r);
            return r;
        } catch (TimeoutException e) {
            log.warn("Timeout WebSocket comando principal action={} clienteId={}", dto.getAction(), id);
            return ResultadoComandoDesktop.falha("timeout");
        } catch (Exception e) {
            log.warn("Erro WebSocket comando principal action={} clienteId={}", dto.getAction(), id, e);
            return ResultadoComandoDesktop.falha(e.getMessage());
        }
    }

    @Override
    public ResultadoComandoDesktop enviarComandoTodasEstacoes(Long clienteId, ComandoDesktop comando) {
        if (clienteId == null || comando == null || comando.action() == null || comando.action().isBlank()) {
            return ResultadoComandoDesktop.desconectado();
        }
        String id = String.valueOf(clienteId);
        if (!comandoSessions.isClienteConectado(id)) {
            return ResultadoComandoDesktop.desconectado();
        }
        WebSocketComandoDTO dto = montarComandoDto(comando);
        int timeout = timeoutSegundos(dto.getAction());
        try {
            String resposta = comandoSessions.broadcastAndWait(id, objectMapper.writeValueAsString(dto), timeout);
            return interpretarAck(dto, resposta, id, "todas");
        } catch (TimeoutException e) {
            log.warn("Timeout WebSocket comando (todas) action={} clienteId={}", dto.getAction(), id);
            return ResultadoComandoDesktop.falha("timeout");
        } catch (Exception e) {
            log.warn("Erro WebSocket comando (todas) action={} clienteId={}", dto.getAction(), id, e);
            return ResultadoComandoDesktop.falha(e.getMessage());
        }
    }

    @Override
    public ResultadoComandoDesktop enviarComandoEstacao(Long clienteId, Long estacaoId, ComandoDesktop comando) {
        if (clienteId == null || estacaoId == null || comando == null || comando.action() == null) {
            return ResultadoComandoDesktop.desconectado();
        }
        String id = String.valueOf(clienteId);
        if (!comandoSessions.isUsuarioConectado(id, estacaoId)) {
            return ResultadoComandoDesktop.falha("estacao_offline");
        }
        WebSocketComandoDTO dto = montarComandoDto(comando);
        try {
            String resposta = comandoSessions.sendToUsuarioAndWait(id, estacaoId, objectMapper.writeValueAsString(dto),
                    timeoutSegundos(dto.getAction()));
            return interpretarAck(dto, resposta, id, "estacao " + estacaoId);
        } catch (TimeoutException e) {
            log.warn("Timeout WebSocket comando action={} clienteId={} estacao={}", dto.getAction(), id, estacaoId);
            return ResultadoComandoDesktop.falha("timeout");
        } catch (Exception e) {
            log.warn("Erro WebSocket comando action={} clienteId={} estacao={}", dto.getAction(), id, estacaoId, e);
            return ResultadoComandoDesktop.falha(e.getMessage());
        }
    }

    /**
     * Envia cadastro diretamente para a estação principal aguardando ACK simples ({@code "ok"}).
     */
    public ResultadoSyncDesktop enviarCadastroPrincipalAguardandoAck(
            Pedestre pedestre,
            boolean envioFacial,
            boolean forcarReenvio
    ) {
        if (pedestre == null || pedestre.getId() == null
                || pedestre.getCliente() == null || pedestre.getCliente().getId() == null) {
            return ResultadoSyncDesktop.ignorado();
        }
        String clienteId = String.valueOf(pedestre.getCliente().getId());
        if (!cadastroSessions.isPrincipalConectado(clienteId)) {
            return ResultadoSyncDesktop.falha("principal_offline");
        }
        try {
            String payload = serializarCadastro(pedestre, envioFacial, forcarReenvio, true);
            String resposta = cadastroSessions.sendToPrincipalAndWait(
                    clienteId, payload, wsConfig().getCadastroAckTimeoutSeconds());
            if (resposta != null && "ok".equalsIgnoreCase(resposta.trim())) {
                return ResultadoSyncDesktop.ok();
            }
            return ResultadoSyncDesktop.falha(resposta);
        } catch (TimeoutException e) {
            return ResultadoSyncDesktop.falha("timeout");
        } catch (Exception e) {
            return ResultadoSyncDesktop.falha(e.getMessage());
        }
    }

    @Override
    public boolean isClienteConectado(Long clienteId) {
        return clienteId != null && cadastroSessions.isClienteConectado(String.valueOf(clienteId));
    }

    @Override
    public boolean isPrincipalConectado(Long clienteId) {
        return clienteId != null && cadastroSessions.isPrincipalConectado(String.valueOf(clienteId));
    }

    // -------------------------------------------------------------------------
    // Fila facial serializada por cliente (espelho fiel do FacialWebSocketHelper)
    // -------------------------------------------------------------------------

    private void enfileirarFacial(String clienteId, TrabalhoFacial trabalho) {
        FilaCliente fila = filasFaciais.computeIfAbsent(clienteId, key -> new FilaCliente());
        boolean iniciar;
        synchronized (fila) {
            if (trabalho.prioritario && trabalho.retentativa) {
                fila.alta.addFirst(trabalho);
            } else if (trabalho.prioritario) {
                fila.alta.addLast(trabalho);
            } else {
                fila.normal.addLast(trabalho);
            }
            iniciar = !fila.executando;
            if (iniciar) {
                fila.executando = true;
            }
        }
        if (iniciar) {
            Thread worker = new Thread(() -> processarFila(clienteId, fila), "facial-ws-" + clienteId);
            worker.setDaemon(true);
            worker.start();
        }
    }

    private void processarFila(String clienteId, FilaCliente fila) {
        while (true) {
            TrabalhoFacial trabalho;
            synchronized (fila) {
                trabalho = fila.alta.pollFirst();
                if (trabalho == null) {
                    trabalho = fila.normal.pollFirst();
                }
                if (trabalho == null) {
                    fila.executando = false;
                    return;
                }
            }
            try {
                executarTrabalhoFacial(clienteId, trabalho);
            } catch (Exception e) {
                log.warn("Facial async falhou pedestreId={}", trabalho.pedestreId, e);
                completarEspera(trabalho, ResultadoSyncDesktop.falha(e.getMessage()));
            }
        }
    }

    private void executarTrabalhoFacial(String clienteId, TrabalhoFacial trabalho) {
        long initialDelay = wsConfig().getFacialInitialDelayMs();
        if (!trabalho.retentativa && initialDelay > 0) {
            if (!dormir(initialDelay)) {
                completarEspera(trabalho, ResultadoSyncDesktop.falha("interrompido"));
                return;
            }
        }

        ResultadoSyncDesktop face = sincronizarFace(
                clienteId, trabalho.pedestreId, trabalho.prioritario, trabalho.forcarReenvio);

        if (pedestreAindaNaoExiste(face)) {
            long retryBase = wsConfig().getFacialRetryBaseDelayMs();
            for (int tentativa = 1; tentativa <= 3 && pedestreAindaNaoExiste(face); tentativa++) {
                if (!dormir(retryBase * tentativa)) {
                    break;
                }
                face = solicitarSyncOneFaceNaPrincipal(clienteId, trabalho.pedestreId, trabalho.forcarReenvio);
            }
        }

        if (corridaDeEspera(face) && !trabalho.retentativa) {
            trabalho.retentativa = true;
            log.info("SYNC_ONE_FACE recolocado na fila. pedestreId={}", trabalho.pedestreId);
            enfileirarFacial(clienteId, trabalho);
            return;
        }

        if (face.entregue()) {
            log.info("Facial via SYNC_ONE_FACE apos fan-out. pedestreId={}", trabalho.pedestreId);
            completarEspera(trabalho, face);
            return;
        }

        if (recusaDeCadastro(face)) {
            log.info("SYNC_ONE_FACE encerrado sem payload. pedestreId={} detalhe={}",
                    trabalho.pedestreId, face.detalhe());
            completarEspera(trabalho, face);
            return;
        }

        if (pedestreAindaNaoExiste(face) && trabalho.payloadFallback != null) {
            log.info("Pedestre ainda nao esta na principal; enviando cadastro com face. pedestreId={}",
                    trabalho.pedestreId);
            enviarFacialComFallback(clienteId, trabalho.pedestreId, trabalho.payloadFallback, trabalho.forcarReenvio);
            completarEspera(trabalho, ResultadoSyncDesktop.ok());
            return;
        }

        if (canalComandoDesconectado(face)) {
            log.info("Canal de comando desconectado; fallback payload facial. pedestreId={} detalhe={}",
                    trabalho.pedestreId, face.detalhe());
            if (trabalho.payloadFallback != null) {
                ResultadoSyncDesktop viaFallback = enviarFacialComFallback(
                        clienteId, trabalho.pedestreId, trabalho.payloadFallback, trabalho.forcarReenvio);
                if (viaFallback.entregue()) {
                    completarEspera(trabalho, viaFallback);
                    return;
                }
            }
            completarEspera(trabalho, face);
            return;
        }

        log.info("SYNC_ONE_FACE nao confirmado. pedestreId={} detalhe={}", trabalho.pedestreId, face.detalhe());
        completarEspera(trabalho, face);
    }

    private ResultadoSyncDesktop sincronizarFace(
            String clienteId,
            Long pedestreId,
            boolean prioritario,
            boolean forcarReenvio
    ) {
        ResultadoSyncDesktop face = solicitarSyncOneFaceNaPrincipal(clienteId, pedestreId, forcarReenvio);
        if (!prioritario) {
            return face;
        }
        long retryBase = wsConfig().getFacialTotemRetryBaseDelayMs();
        for (int tentativa = 1; tentativa <= 2; tentativa++) {
            if (face.entregue() || recusaDeCadastro(face) || corridaDeEspera(face) || canalComandoDesconectado(face)) {
                return face;
            }
            if (!dormir(retryBase * tentativa)) {
                return face;
            }
            face = solicitarSyncOneFaceNaPrincipal(clienteId, pedestreId, forcarReenvio);
            if (face.entregue()) {
                log.info("Facial prioritario ok apos retry {}. pedestreId={}", tentativa, pedestreId);
                return face;
            }
        }
        return face;
    }

    private ResultadoSyncDesktop enviarFacialComFallback(
            String clienteId,
            Long pedestreId,
            String payload,
            boolean forcarReenvio
    ) {
        if (cadastroSessions.isPrincipalConectado(clienteId)) {
            cadastroSessions.sendToPrincipal(clienteId, payload);
            log.info("Facial enviado via canal cadastro sem wait ACK. pedestreId={}", pedestreId);
            return ResultadoSyncDesktop.falha("comando_desconectado");
        }

        log.warn("ENVIO_FACIAL sem principal no WS cadastro — tentando SYNC_ONE_FACE. clienteId={} pedestreId={}",
                clienteId, pedestreId);
        ResultadoSyncDesktop face = solicitarSyncOneFaceNaPrincipal(clienteId, pedestreId, forcarReenvio);
        if (face.entregue()) {
            log.info("Facial via SYNC_ONE_FACE ok. pedestreId={}", pedestreId);
            return face;
        }

        long fallbackRetryBase = wsConfig().getFacialFallbackRetryBaseDelayMs();
        for (int tentativa = 1; tentativa <= 3; tentativa++) {
            if (!dormir(fallbackRetryBase * tentativa)) {
                return face;
            }
            if (cadastroSessions.isPrincipalConectado(clienteId)) {
                cadastroSessions.sendToPrincipal(clienteId, payload);
                log.info("Facial enviado via canal cadastro apos retry {}. pedestreId={}", tentativa, pedestreId);
                return ResultadoSyncDesktop.falha("comando_desconectado");
            }
            ResultadoSyncDesktop retryFace = solicitarSyncOneFaceNaPrincipal(clienteId, pedestreId, forcarReenvio);
            if (retryFace.entregue()) {
                log.info("Facial via SYNC_ONE_FACE apos retry {}. pedestreId={}", tentativa, pedestreId);
                return retryFace;
            }
            face = retryFace;
        }
        log.warn("Facial nao entregue (principal offline apos retries). pedestreId={} detalhe={}",
                pedestreId, face.detalhe());
        return face;
    }

    private ResultadoSyncDesktop solicitarSyncOneFaceNaPrincipal(
            String clienteId,
            Long pedestreId,
            boolean forcarReenvio
    ) {
        if (clienteId == null || pedestreId == null) {
            return ResultadoSyncDesktop.ignorado();
        }
        try {
            Long idCliente = Long.valueOf(clienteId);
            ComandoDesktop cmd = ComandoDesktop.builder()
                    .action(ComandoDesktop.SYNC_ONE_FACE)
                    .pedestreId(pedestreId)
                    .forcarReenvio(forcarReenvio ? Boolean.TRUE : null)
                    .build();
            ResultadoComandoDesktop r = enviarComandoPrincipal(idCliente, cmd);
            if (r.tipo() == TipoResultadoComandoDesktop.OK) {
                return ResultadoSyncDesktop.ok();
            }
            if (r.tipo() == TipoResultadoComandoDesktop.DESCONECTADO) {
                return ResultadoSyncDesktop.desconectado();
            }
            return ResultadoSyncDesktop.falha(r.detalhe() != null ? r.detalhe() : "SYNC_ONE_FACE_falhou");
        } catch (Exception e) {
            log.warn("Falha SYNC_ONE_FACE pedestreId={}", pedestreId, e);
            return ResultadoSyncDesktop.falha(e.getMessage());
        }
    }

    // -------------------------------------------------------------------------
    // Auxiliares
    // -------------------------------------------------------------------------

    private WebSocketComandoDTO montarComandoDto(ComandoDesktop comando) {
        WebSocketComandoPayloadDTO payload = new WebSocketComandoPayloadDTO();
        payload.setPedestreId(comando.pedestreId());
        payload.setForcarReenvio(comando.forcarReenvio());
        payload.setFull(comando.full());
        payload.setDeviceId(comando.deviceId());
        payload.setIdentifier(comando.identifier());
        payload.setUsuarioId(comando.usuarioId());
        payload.setUsuario(comando.usuario());
        payload.setJobId(comando.jobId());
        payload.setDevicesToSync(comando.devicesToSync());
        payload.setDataInicio(comando.dataInicio());
        payload.setDataFim(comando.dataFim());

        WebSocketComandoDTO dto = new WebSocketComandoDTO();
        dto.setAction(comando.action());
        dto.setRequestId(UUID.randomUUID().toString());
        dto.setPayload(payload);
        return dto;
    }

    private ResultadoComandoDesktop interpretarAck(
            WebSocketComandoDTO comando,
            String resposta,
            String clienteId,
            String escopo
    ) {
        WebSocketComandoAckDTO ack = null;
        try {
            if (resposta != null && !resposta.isBlank()) {
                ack = objectMapper.readValue(resposta, WebSocketComandoAckDTO.class);
            }
        } catch (Exception e) {
            log.warn("Falha ao deserializar ACK de comando action={} clienteId={}: {}",
                    comando.getAction(), clienteId, e.getMessage());
        }

        log.info("WS comando ({}) action={} requestId={} clienteId={} status={} ok={}",
                escopo, comando.getAction(), comando.getRequestId(), clienteId,
                ack != null ? ack.getStatus() : "null", ack != null && ack.isOk());

        if (ack != null && "busy".equalsIgnoreCase(ack.getStatus())) {
            return ResultadoComandoDesktop.builder()
                    .tipo(TipoResultadoComandoDesktop.BUSY)
                    .detalhe(ack.getMessage() != null ? ack.getMessage() : "Comando em andamento")
                    .requestId(ack.getRequestId())
                    .action(ack.getAction())
                    .status(ack.getStatus())
                    .jobId(ack.getJobId())
                    .percent(ack.getPercent())
                    .jobStatus(ack.getJobStatus())
                    .usuarioId(ack.getUsuarioId())
                    .build();
        }
        if (ack != null && ack.isOk()) {
            List<ResultadoComandoDesktop.Camera> cameras = cameras(ack);
            if (cameras != null && ack.getUsuarioId() != null) {
                inventarioHikvision.definir(clienteId, ack.getUsuarioId(), cameras.stream()
                        .map(c -> new InventarioHikvisionRegistry.Dispositivo(c.nome(), c.devIndex(), null))
                        .toList());
            }
            return ResultadoComandoDesktop.builder()
                    .tipo(TipoResultadoComandoDesktop.OK)
                    .detalhe(ack.getMessage())
                    .requestId(ack.getRequestId())
                    .action(ack.getAction())
                    .status(ack.getStatus())
                    .jobId(ack.getJobId())
                    .percent(ack.getPercent())
                    .jobStatus(ack.getJobStatus())
                    .usuarioId(ack.getUsuarioId())
                    .hikivisionOnline(ack.getHikivisionOnline())
                    .cameraCount(ack.getCameraCount())
                    .cameras(cameras)
                    .build();
        }
        String detalhe = ack != null && ack.getMessage() != null ? ack.getMessage() : resposta;
        return ResultadoComandoDesktop.builder()
                .tipo(TipoResultadoComandoDesktop.FALHA)
                .detalhe(detalhe)
                .requestId(ack != null ? ack.getRequestId() : comando.getRequestId())
                .action(ack != null ? ack.getAction() : comando.getAction())
                .status(ack != null ? ack.getStatus() : null)
                .jobId(ack != null ? ack.getJobId() : null)
                .percent(ack != null ? ack.getPercent() : null)
                .jobStatus(ack != null ? ack.getJobStatus() : null)
                .usuarioId(ack != null ? ack.getUsuarioId() : null)
                .build();
    }

    /** O ACK do Core não traz usuarioId: as câmeras de um comando à principal são da estação principal. */
    private void guardarInventarioDaPrincipal(String clienteId, ResultadoComandoDesktop r) {
        if (r == null || !r.isOk() || r.cameras() == null || r.usuarioId() != null) {
            return;
        }
        comandoSessions.usuarioIds(clienteId).stream()
                .filter(u -> comandoSessions.isPrincipalUsuario(clienteId, u))
                .findFirst()
                .ifPresent(u -> inventarioHikvision.definir(clienteId, u, r.cameras().stream()
                        .map(c -> new InventarioHikvisionRegistry.Dispositivo(c.nome(), c.devIndex(), null))
                        .toList()));
    }

    /** Lista de câmeras do ACK (devName/devIndex), ou nulo se o ACK não trouxe lista. */
    static List<ResultadoComandoDesktop.Camera> cameras(WebSocketComandoAckDTO ack) {
        if (ack.getDevices() == null) {
            return null;
        }
        return ack.getDevices().stream().filter(java.util.Objects::nonNull)
                .map(d -> new ResultadoComandoDesktop.Camera(texto(d.get("devName")), texto(d.get("devIndex"))))
                .filter(c -> c.devIndex() != null && !c.devIndex().isBlank())
                .toList();
    }

    private static String texto(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    int timeoutSegundos(String action) {
        if (WebSocketComandoDTO.GET_JOB.equals(action) || WebSocketComandoDTO.GET_STATUS.equals(action)) {
            return 15;
        }
        if (WebSocketComandoDTO.APPLY_WEB_PREFERENCES.equals(action)
                || WebSocketComandoDTO.CONNECT_ALL_TURNSTILES.equals(action)) {
            return 120;
        }
        if (WebSocketComandoDTO.SYNC_PARAMETROS.equals(action)) {
            return 60;
        }
        if (WebSocketComandoDTO.SYNC_ONE_FACE.equals(action) || WebSocketComandoDTO.SYNC_FACES.equals(action)) {
            return 20;
        }
        if (WebSocketComandoDTO.APPLY_STATION_CONFIG.equals(action)) {
            return 15;
        }
        int configurado = wsConfig().getComandoTimeoutSeconds();
        return configurado > 0 ? configurado : 30;
    }

    private String serializarCadastro(
            Pedestre pedestre,
            boolean envioFacial,
            boolean reenvioFacialObrigatorio,
            boolean incluirFoto
    ) {
        try {
            WebSocketPedestrianAccessDTO dto = WebSocketPedestrianAccessDTO.fromPedestre(
                    pedestre, envioFacial, reenvioFacialObrigatorio, incluirFoto);
            return objectMapper.writeValueAsString(dto);
        } catch (Exception e) {
            log.warn("Falha ao serializar payload WS cadastro pedestreId={}", pedestre.getId(), e);
            return null;
        }
    }

    private void executarAposCommitOuAgora(Runnable action) {
        if (TransactionSynchronizationManager.isActualTransactionActive()
                && TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    action.run();
                }
            });
            return;
        }
        action.run();
    }

    private SmartAcessoProperties.WebSocket wsConfig() {
        return properties != null && properties.getWebsocket() != null
                ? properties.getWebsocket()
                : new SmartAcessoProperties.WebSocket();
    }

    private static boolean temFoto(Pedestre pedestre) {
        return pedestre != null && pedestre.getFoto() != null && pedestre.getFoto().length > 0;
    }

    private static boolean pedestreAindaNaoExiste(ResultadoSyncDesktop face) {
        if (face == null || face.detalhe() == null) {
            return false;
        }
        String detalhe = face.detalhe().toLowerCase();
        return detalhe.contains("nao encontrado") || detalhe.contains("não encontrado");
    }

    private static boolean recusaDeCadastro(ResultadoSyncDesktop face) {
        if (face == null || face.detalhe() == null) {
            return false;
        }
        String detalhe = face.detalhe();
        return detalhe.contains("Pedestre sem cartao de acesso")
                || detalhe.contains("Pedestre sem foto local");
    }

    private static boolean corridaDeEspera(ResultadoSyncDesktop face) {
        return face != null && face.detalhe() != null
                && face.detalhe().contains("Novo envio iniciado antes de receber resposta");
    }

    private static boolean canalComandoDesconectado(ResultadoSyncDesktop face) {
        return face != null && (face.desktopOffline()
                || (face.detalhe() != null && face.detalhe().contains("principal_offline")));
    }

    private static void completarEspera(TrabalhoFacial trabalho, ResultadoSyncDesktop resultado) {
        if (trabalho.espera != null && !trabalho.espera.isDone()) {
            trabalho.espera.complete(resultado);
        }
    }

    private static boolean dormir(long ms) {
        if (ms <= 0) {
            return true;
        }
        try {
            Thread.sleep(ms);
            return true;
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private static final class FilaCliente {
        private final ArrayDeque<TrabalhoFacial> alta = new ArrayDeque<>();
        private final ArrayDeque<TrabalhoFacial> normal = new ArrayDeque<>();
        private boolean executando;
    }

    private static final class TrabalhoFacial {
        private final Long pedestreId;
        private final String payloadFallback;
        private final boolean prioritario;
        private final CompletableFuture<ResultadoSyncDesktop> espera;
        private final boolean forcarReenvio;
        private boolean retentativa;

        private TrabalhoFacial(
                Long pedestreId,
                String payloadFallback,
                boolean prioritario,
                CompletableFuture<ResultadoSyncDesktop> espera,
                boolean forcarReenvio
        ) {
            this.pedestreId = pedestreId;
            this.payloadFallback = payloadFallback;
            this.prioritario = prioritario;
            this.espera = espera;
            this.forcarReenvio = forcarReenvio;
        }
    }
}

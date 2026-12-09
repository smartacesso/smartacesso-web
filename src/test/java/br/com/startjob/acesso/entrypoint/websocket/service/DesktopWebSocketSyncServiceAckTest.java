package br.com.startjob.acesso.entrypoint.websocket.service;

import br.com.startjob.acesso.core.domain.desktop.ResultadoComandoDesktop;
import br.com.startjob.acesso.entrypoint.websocket.dto.WebSocketComandoAckDTO;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class DesktopWebSocketSyncServiceAckTest {

    @Test
    void camerasDoAckIgnoramItensSemDevIndex() {
        WebSocketComandoAckDTO ack = new WebSocketComandoAckDTO();
        Map<String, Object> semIndice = new HashMap<>();
        semIndice.put("devName", "Sem índice");
        ack.setDevices(List.of(Map.of("devName", "Portão", "devIndex", "DEV1"), semIndice));

        assertThat(DesktopWebSocketSyncService.cameras(ack))
                .containsExactly(new ResultadoComandoDesktop.Camera("Portão", "DEV1"));
    }

    @Test
    void ackSemListaNaoMexeNoInventario() {
        assertThat(DesktopWebSocketSyncService.cameras(new WebSocketComandoAckDTO())).isNull();
    }
}

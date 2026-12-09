package br.com.startjob.acesso.entrypoint.websocket.session;

import br.com.startjob.acesso.core.gateway.CamerasEstacaoGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
public class CamerasEstacaoAdapter implements CamerasEstacaoGateway {

    private final InventarioHikvisionRegistry inventario;

    @Override
    public List<Camera> listar(Long idCliente) {
        return inventario.listar(String.valueOf(idCliente)).stream()
                .map(d -> new Camera(d.devName(), d.devIndex(), d.usuarioId()))
                .toList();
    }
}

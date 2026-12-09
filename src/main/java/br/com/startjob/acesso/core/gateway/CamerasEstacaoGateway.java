package br.com.startjob.acesso.core.gateway;

import java.util.List;

/** Câmeras Hikvision que as estações conectadas informaram (inventário em memória do canal de liberação). */
public interface CamerasEstacaoGateway {

    List<Camera> listar(Long idCliente);

    record Camera(String nome, String devIndex, Long idEstacao) {
    }
}

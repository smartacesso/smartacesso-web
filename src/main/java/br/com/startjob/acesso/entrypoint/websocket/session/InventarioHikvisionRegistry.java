package br.com.startjob.acesso.entrypoint.websocket.session;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Câmeras e terminais faciais Hikvision que cada estação informou (HikivisionEquipamentosRepository do
 * legado), em memória: cliente → estação (usuarioId) → devIndex. Serve para mandar a liberação à estação dona
 * da câmera quando há várias sedes no mesmo cliente. A estação reenvia a lista ao conectar; ao fechar o canal
 * de comando a lista dela sai.
 */
@Component
public class InventarioHikvisionRegistry {

    /** Item da lista que a estação manda (HikivisionDeviceSimplificadoTO). */
    public record Dispositivo(String devName, String devIndex, Long usuarioId) {
    }

    private final Map<String, Map<Long, Map<String, Dispositivo>>> porCliente = new ConcurrentHashMap<>();

    public void definir(String clienteId, Long usuarioId, List<Dispositivo> dispositivos) {
        if (vazio(clienteId) || usuarioId == null) {
            return;
        }
        Map<String, Dispositivo> mapa = new ConcurrentHashMap<>();
        if (dispositivos != null) {
            for (Dispositivo d : dispositivos) {
                if (d != null && d.devIndex() != null) {
                    mapa.put(d.devIndex(), new Dispositivo(d.devName(), d.devIndex(), usuarioId));
                }
            }
        }
        porCliente.computeIfAbsent(clienteId, k -> new ConcurrentHashMap<>()).put(usuarioId, mapa);
    }

    public void removerEstacao(String clienteId, Long usuarioId) {
        if (vazio(clienteId) || usuarioId == null) {
            return;
        }
        Map<Long, Map<String, Dispositivo>> estacoes = porCliente.get(clienteId);
        if (estacoes != null) {
            estacoes.remove(usuarioId);
            if (estacoes.isEmpty()) {
                porCliente.remove(clienteId);
            }
        }
    }

    public List<Dispositivo> listar(String clienteId) {
        List<Dispositivo> lista = new ArrayList<>();
        Map<Long, Map<String, Dispositivo>> estacoes = vazio(clienteId) ? null : porCliente.get(clienteId);
        if (estacoes != null) {
            estacoes.values().forEach(m -> lista.addAll(m.values()));
        }
        return lista;
    }

    /** Estação que informou esse devIndex; null se nenhuma. */
    public Long estacaoDoDispositivo(String clienteId, String devIndex) {
        if (vazio(clienteId) || vazio(devIndex)) {
            return null;
        }
        Map<Long, Map<String, Dispositivo>> estacoes = porCliente.get(clienteId);
        if (estacoes == null) {
            return null;
        }
        for (Map.Entry<Long, Map<String, Dispositivo>> e : estacoes.entrySet()) {
            if (e.getValue().containsKey(devIndex)) {
                return e.getKey();
            }
        }
        return null;
    }

    private static boolean vazio(String s) {
        return s == null || s.isBlank();
    }
}

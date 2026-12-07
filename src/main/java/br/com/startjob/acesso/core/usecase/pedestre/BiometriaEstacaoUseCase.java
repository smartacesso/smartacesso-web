package br.com.startjob.acesso.core.usecase.pedestre;

import br.com.startjob.acesso.core.gateway.BiometriaEstacaoGateway;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.gateway.PedestreGateway;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Digitais cadastradas ou apagadas na portaria (saveBiometry/deleteOneBiometry do legado). Depois de gravar,
 * o cadastro com as digitais vai para as estações conectadas do cliente.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BiometriaEstacaoUseCase {

    private final BiometriaEstacaoGateway gateway;
    private final PedestreGateway pedestreGateway;
    private final DesktopSyncGateway desktopSyncGateway;

    public record Digital(Long idPedestre, String uniqueId, String dedo, byte[] template, byte[] sample) {
    }

    /** Ignora a digital sem dedo reconhecido, sem template ou de pedestre que não é do cliente. */
    public int gravar(Long idCliente, List<Digital> digitais) {
        Set<Long> alterados = new LinkedHashSet<>();
        for (Digital d : digitais) {
            if (d.template() == null || d.template().length == 0 || d.dedo() == null || d.dedo().isBlank()) {
                continue;
            }
            Long idPedestre = gateway.localizarPedestre(idCliente, d.uniqueId(), d.idPedestre());
            if (idPedestre == null) {
                continue;
            }
            gateway.gravar(idPedestre, d.dedo(), d.template(), d.sample());
            alterados.add(idPedestre);
        }
        alterados.forEach(this::espalhar);
        return alterados.size();
    }

    public boolean apagar(Long idCliente, Long idPedestre, byte[] template) {
        if (!gateway.apagar(idCliente, idPedestre, template)) {
            return false;
        }
        espalhar(idPedestre);
        return true;
    }

    private void espalhar(Long idPedestre) {
        try {
            pedestreGateway.findById(idPedestre).ifPresent(p -> desktopSyncGateway.notificarFanOut(p, null, false));
        } catch (RuntimeException e) {
            log.warn("Falha ao espalhar digital do pedestre {}", idPedestre, e);
        }
    }
}

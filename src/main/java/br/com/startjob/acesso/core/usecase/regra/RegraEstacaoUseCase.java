package br.com.startjob.acesso.core.usecase.regra;

import br.com.startjob.acesso.core.domain.cliente.Cliente;
import br.com.startjob.acesso.core.domain.regra.Horario;
import br.com.startjob.acesso.core.domain.regra.Regra;
import br.com.startjob.acesso.core.domain.sincronismo.DadosSincronismo;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.gateway.RegraGateway;
import br.com.startjob.acesso.core.gateway.SincronismoEstacaoGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * Regras editadas pelo desktop da portaria (requestRegra/saveRegra/removeRegra do DesktopModulosApi do
 * legado). Grava com as mesmas validações da tela web, no cliente do JWT de estação, e pede às estações um
 * sincronismo imediato. A regra é achada pelo unique id ou, sem ele, pelo id.
 */
@Component
@RequiredArgsConstructor
public class RegraEstacaoUseCase {

    private final SincronismoEstacaoGateway sincronismoGateway;
    private final RegraGateway regraGateway;
    private final SalvarRegraUseCase salvarRegra;
    private final DesktopSyncGateway desktopSyncGateway;

    public Optional<DadosSincronismo.Regra> buscar(Long idCliente, Long id, String uniqueId) {
        return sincronismoGateway.regra(idCliente, id, uniqueId);
    }

    /**
     * {@code regra.getId()} e {@code uniqueId} dizem qual regra editar; com id que a web não conhece e sem unique
     * id, é 404. Sem nenhuma das duas, cria; a nova fica com o unique id da estação ou um novo.
     */
    public DadosSincronismo.Regra salvar(Long idCliente, Regra regra, String uniqueId) {
        Optional<DadosSincronismo.Regra> existente = buscar(idCliente, regra.getId(), uniqueId);
        if (existente.isEmpty() && regra.getId() != null && (uniqueId == null || uniqueId.isBlank())) {
            throw new NaoEncontrada("Regra não encontrada.");
        }
        regra.setId(existente.map(DadosSincronismo.Regra::id).orElse(null));
        // Horário que a estação só conhece pelo unique id: acha o id dele na regra gravada.
        existente.ifPresent(e -> {
            if (regra.getHorarios() == null || e.horarios() == null) {
                return;
            }
            for (Horario h : regra.getHorarios()) {
                if (h.getId() == null && h.getUniqueId() != null) {
                    e.horarios().stream().filter(x -> h.getUniqueId().toString().equalsIgnoreCase(x.uniqueId()))
                            .findFirst().ifPresent(x -> h.setId(x.id()));
                }
            }
        });
        String uniqueIdFinal = existente.map(DadosSincronismo.Regra::uniqueId)
                .orElse(uniqueId != null && !uniqueId.isBlank() ? uniqueId.trim() : UUID.randomUUID().toString());
        try {
            regra.setUniqueId(UUID.fromString(uniqueIdFinal));
        } catch (IllegalArgumentException e) {
            regra.setUniqueId(UUID.randomUUID());
        }
        Regra salva = salvarRegra.salvarNoCliente(regra, Cliente.builder().id(idCliente).build());
        desktopSyncGateway.notificarSyncImediato(idCliente);
        return buscar(idCliente, salva.getId(), null).orElseThrow(() -> new NaoEncontrada("Regra não encontrada."));
    }

    public void remover(Long idCliente, Long id, String uniqueId) {
        DadosSincronismo.Regra r = buscar(idCliente, id, uniqueId)
                .orElseThrow(() -> new NaoEncontrada("Regra não encontrada."));
        Regra regra = regraGateway.findById(r.id()).orElseThrow(() -> new NaoEncontrada("Regra não encontrada."));
        regra.setRemovido(true);
        regra.setDataRemovido(LocalDateTime.now());
        regraGateway.save(regra);
        desktopSyncGateway.notificarSyncImediato(idCliente);
    }

    public static class NaoEncontrada extends BusinessException {
        public NaoEncontrada(String mensagem) {
            super(mensagem);
        }
    }
}

package br.com.startjob.acesso.core.usecase.pedestre;

import br.com.startjob.acesso.core.domain.acesso.LogAcessoEstacao;
import br.com.startjob.acesso.core.domain.pedestre.CadastroDaEstacao;
import br.com.startjob.acesso.core.enumeration.ParametroCatalogo;
import br.com.startjob.acesso.core.gateway.CadastroDaEstacaoGateway;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.gateway.ParametroGateway;
import br.com.startjob.acesso.core.gateway.PedestreGateway;
import br.com.startjob.acesso.core.gateway.RegistroAcessoGateway;
import br.com.startjob.acesso.core.usecase.acesso.RegistrarAcessosEstacaoUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Cadastros criados ou editados na portaria (DesktopApiService.uploadVisitantes do legado). O cliente vem
 * do JWT: um cadastro que diz ser de outro cliente é contado como erro e não grava nada. Para cada cadastro
 * gravado:
 * <ul>
 *   <li>os acessos que vieram junto passam pela mesma gravação do registerlog (sem duplicar; INDEFINIDO
 *   não grava);</li>
 *   <li>o cadastro é espalhado às outras estações e, com facial, a face vai para a principal.</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ReceberCadastrosDaEstacaoUseCase {

    private final CadastroDaEstacaoGateway gateway;
    private final RegistroAcessoGateway registroAcessoGateway;
    private final PedestreGateway pedestreGateway;
    private final ParametroGateway parametroGateway;
    private final DesktopSyncGateway desktopSyncGateway;

    public record Resumo(int processados, int ignorados, int erros, long tempoTotalMs) {
    }

    public Resumo receber(Long idCliente, Long origemUsuarioId, List<CadastroDaEstacao> cadastros) {
        long inicio = System.currentTimeMillis();
        int processados = 0;
        int ignorados = 0;
        int erros = 0;
        boolean facial = envioFacial(idCliente);
        for (CadastroDaEstacao c : cadastros) {
            if (c == null || c.nome() == null || c.nome().isBlank()) {
                ignorados++;
                continue;
            }
            if (c.idCliente() != null && !c.idCliente().equals(idCliente)) {
                log.warn("[IDENTIDADE] uploadVisitantes: cadastro do cliente {} enviado com token do cliente {}. Ignorado.",
                        c.idCliente(), idCliente);
                erros++;
                continue;
            }
            try {
                CadastroDaEstacaoGateway.Resultado r = gateway.gravar(idCliente, c);
                if (r.situacao() == CadastroDaEstacaoGateway.Situacao.RECUSADO) {
                    erros++;
                    continue;
                }
                gravarAcessos(idCliente, r.idPedestre(), c, origemUsuarioId);
                processados++;
                pedestreGateway.findById(r.idPedestre()).ifPresent(p ->
                        desktopSyncGateway.espalharCadastroDaEstacao(p, facial, origemUsuarioId, c.reporAcessoVisitante()));
            } catch (RuntimeException e) {
                erros++;
                log.error("Erro gravando cadastro vindo da estação: nome={} id={}", c.nome(), c.id(), e);
            }
        }
        return new Resumo(processados, ignorados, erros, System.currentTimeMillis() - inicio);
    }

    private void gravarAcessos(Long idCliente, Long idPedestre, CadastroDaEstacao c, Long origem) {
        if (c.acessos() == null) {
            return;
        }
        for (CadastroDaEstacao.Acesso a : c.acessos()) {
            if (a.data() == null || LogAcessoEstacao.INDEFINIDO.equalsIgnoreCase(a.status())) {
                continue;
            }
            LogAcessoEstacao log = new LogAcessoEstacao(idPedestre, null, a.data(),
                    a.status() != null ? a.status() : "ATIVO", a.local(), a.razao(), a.sentido(), a.equipamento(),
                    null, null, origem);
            registroAcessoGateway.gravar(idCliente, log, idPedestre, RegistrarAcessosEstacaoUseCase.SEGUNDOS_INDEFINIDO);
        }
    }

    private boolean envioFacial(Long idCliente) {
        return parametroGateway.findByClienteAndNome(idCliente, ParametroCatalogo.ENVIO_FACIAL.getNomePersistido())
                .map(p -> Boolean.parseBoolean(p.getValor() == null ? null : p.getValor().trim()))
                .orElse(false);
    }
}

package br.com.startjob.acesso.core.usecase.pedestre;

import br.com.startjob.acesso.core.domain.BaseDomain;
import br.com.startjob.acesso.core.domain.empresa.Empresa;
import br.com.startjob.acesso.core.domain.pedestre.AlteracaoEmLote;
import br.com.startjob.acesso.core.domain.pedestre.PedestreRegra;
import br.com.startjob.acesso.core.domain.regra.Regra;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.core.gateway.EmpresaGateway;
import br.com.startjob.acesso.core.gateway.PedestreLoteGateway;
import br.com.startjob.acesso.core.gateway.RegraGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * Alteração em lote dos pedestres selecionados na lista: situação, empresa, regra e "sempre liberado".
 *
 * <p>Mesma permissão do legado (WEB_ALTERACAO_MASSA_EDITAR) e, além dela, a de editar o tipo. Empresa,
 * regra e "sempre liberado" só valem para pedestres, como no legado. Ao final as estações conectadas
 * recebem o pedido de sincronismo imediato, como o legado faz (WebSocketComandoHelper.notificarSyncImediato).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AlterarPedestresEmLoteUseCase {

    public static final int MAX_IDS = 5_000;

    private final PedestreLoteGateway loteGateway;
    private final EmpresaGateway empresaGateway;
    private final RegraGateway regraGateway;
    private final UsuarioGateway usuarioGateway;
    private final WebPermissaoUseCase webPermissaoUseCase;
    private final DesktopSyncGateway desktopSyncGateway;

    public int execute(TipoPedestre tipo, Collection<Long> idsInformados, AlteracaoEmLote alteracao) {
        if (tipo != TipoPedestre.PEDESTRE && tipo != TipoPedestre.VISITANTE) {
            throw new BusinessException("Informe se a alteração é de pedestres ou de visitantes.");
        }
        Usuario usuario = usuarioGateway.findLoggedUser()
                .orElseThrow(() -> new BusinessException("Usuário não está logado."));
        if (usuario.getCliente() == null || usuario.getCliente().getId() == null) {
            throw new BusinessException("Usuário logado não possui cliente associado.");
        }
        Long cliente = usuario.getCliente().getId();
        Set<String> permissoes = webPermissaoUseCase.resolverPermissoesWeb(usuario);
        WebPermissao editar = tipo == TipoPedestre.VISITANTE ? WebPermissao.VISITANTE_EDITAR : WebPermissao.PEDESTRE_EDITAR;
        if (!permissoes.contains(WebPermissao.ALTERACAO_MASSA_EDITAR.getCodigo())
                || !permissoes.contains(editar.getCodigo())) {
            throw new BusinessException("Você não possui permissão para alterar em lote.");
        }

        List<Long> ids = idsInformados == null ? List.of()
                : List.copyOf(new LinkedHashSet<>(idsInformados.stream().filter(Objects::nonNull).toList()));
        if (ids.isEmpty()) {
            throw new BusinessException("Selecione ao menos um cadastro.");
        }
        if (ids.size() > MAX_IDS) {
            throw new BusinessException("Selecione no máximo " + MAX_IDS + " cadastros por vez.");
        }
        if (alteracao == null || alteracao.vazia()) {
            throw new BusinessException("Escolha o que alterar.");
        }
        if (tipo == TipoPedestre.VISITANTE
                && (alteracao.trocarEmpresa() || alteracao.regra() != null || alteracao.sempreLiberado() != null)) {
            throw new BusinessException("Para visitantes, a alteração em lote só muda a situação.");
        }
        if (alteracao.trocarEmpresa()) {
            validarEmpresa(alteracao, cliente);
        }
        AlteracaoEmLote valida = alteracao.regra() == null ? alteracao
                : new AlteracaoEmLote(alteracao.status(), alteracao.trocarEmpresa(), alteracao.idEmpresa(),
                alteracao.idDepartamento(), alteracao.idCentroCusto(), alteracao.idCargo(),
                validarRegra(alteracao.regra(), cliente), alteracao.sempreLiberado());

        int alterados = loteGateway.alterar(cliente, tipo, ids, valida);
        log.info("Alteração em lote: cliente={} tipo={} selecionados={} alterados={}", cliente, tipo, ids.size(), alterados);
        if (alterados > 0) {
            desktopSyncGateway.notificarSyncImediato(cliente);
        }
        return alterados;
    }

    private void validarEmpresa(AlteracaoEmLote a, Long cliente) {
        if (a.idEmpresa() == null) {
            if (a.idDepartamento() != null || a.idCentroCusto() != null || a.idCargo() != null) {
                throw new BusinessException("Escolha a empresa do departamento, centro de custo ou cargo.");
            }
            return;
        }
        Empresa empresa = empresaGateway.findById(a.idEmpresa())
                .filter(e -> !Boolean.TRUE.equals(e.getRemovido()))
                .filter(e -> e.getCliente() != null && cliente.equals(e.getCliente().getId()))
                .orElseThrow(() -> new BusinessException("Empresa não encontrada."));
        exigirDaEmpresa(a.idDepartamento(), empresa.getDepartamentos(), d -> d.getId(), "Departamento");
        exigirDaEmpresa(a.idCentroCusto(), empresa.getCentros(), c -> c.getId(), "Centro de custo");
        exigirDaEmpresa(a.idCargo(), empresa.getCargos(), c -> c.getId(), "Cargo");
    }

    private static <T extends BaseDomain> void exigirDaEmpresa(Long id, List<T> itens, Function<T, Long> idDe,
                                                               String nome) {
        if (id == null) {
            return;
        }
        boolean existe = itens != null && itens.stream()
                .anyMatch(i -> id.equals(idDe.apply(i)) && !Boolean.TRUE.equals(i.getRemovido()));
        if (!existe) {
            throw new BusinessException(nome + " não encontrado na empresa escolhida.");
        }
    }

    private PedestreRegra validarRegra(PedestreRegra modelo, Long cliente) {
        if (modelo.getRegra() == null || modelo.getRegra().getId() == null) {
            throw new BusinessException("Escolha a regra.");
        }
        Regra regra = regraGateway.findById(modelo.getRegra().getId())
                .filter(r -> !Boolean.TRUE.equals(r.getRemovido()))
                .filter(r -> r.getCliente() != null && cliente.equals(r.getCliente().getId()))
                .orElseThrow(() -> new BusinessException("Regra de acesso não encontrada."));
        if (regra.getTipoPedestre() == TipoPedestre.VISITANTE) {
            throw new BusinessException("Essa regra é de visitantes.");
        }
        modelo.setRegra(regra);
        modelo.setRemovido(false);
        SalvarPedestreUseCase.aplicarEValidarCamposPedestreRegra(modelo, regra);
        return modelo;
    }
}

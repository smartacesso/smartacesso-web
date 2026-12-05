package br.com.startjob.acesso.core.usecase.pedestre;

import br.com.startjob.acesso.core.domain.pedestre.PedestreFiltro;
import br.com.startjob.acesso.core.domain.pedestre.PedestreResumo;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.function.Consumer;

/**
 * Todos os cadastros de um filtro, para selecionar o resultado inteiro na lista ou exportar.
 */
@Component
@RequiredArgsConstructor
public class ListarPedestresEmLoteUseCase {

    public static final int LIMITE_EXPORTACAO = 50_000;
    private static final int PAGINA = 1_000;

    private final ConsultaPedestreUseCase consulta;
    private final UsuarioGateway usuarioGateway;
    private final WebPermissaoUseCase webPermissaoUseCase;

    public record Selecao(List<Long> ids, long total, int limite) {
    }

    /** Ids do filtro, até o limite da alteração em lote. */
    public Selecao ids(PedestreFiltro filtro) {
        exigirVer(filtro);
        Page<PedestreResumo> page = consulta.execute(filtro,
                PageRequest.of(0, AlterarPedestresEmLoteUseCase.MAX_IDS, Sort.by("id")));
        return new Selecao(page.getContent().stream().map(PedestreResumo::getId).toList(), page.getTotalElements(),
                AlterarPedestresEmLoteUseCase.MAX_IDS);
    }

    /** Entrega os cadastros do filtro em ordem de nome, em páginas, para quem escreve o arquivo. */
    public long exportar(PedestreFiltro filtro, Consumer<PedestreResumo> destino) {
        exigirVer(filtro);
        Page<PedestreResumo> primeira = consulta.execute(filtro, PageRequest.of(0, PAGINA, Sort.by("nome", "id")));
        if (primeira.getTotalElements() > LIMITE_EXPORTACAO) {
            throw new BusinessException(String.format(
                    "O filtro tem %d cadastros. O limite para exportar é %d. Use mais filtros.",
                    primeira.getTotalElements(), LIMITE_EXPORTACAO));
        }
        long entregues = 0;
        Page<PedestreResumo> pagina = primeira;
        while (true) {
            pagina.getContent().forEach(destino);
            entregues += pagina.getNumberOfElements();
            if (!pagina.hasNext()) {
                return entregues;
            }
            pagina = consulta.execute(filtro, pagina.nextPageable());
        }
    }

    private void exigirVer(PedestreFiltro filtro) {
        if (filtro.getTipo() != TipoPedestre.PEDESTRE && filtro.getTipo() != TipoPedestre.VISITANTE) {
            throw new BusinessException("Informe se a lista é de pedestres ou de visitantes.");
        }
        Usuario usuario = usuarioGateway.findLoggedUser()
                .orElseThrow(() -> new BusinessException("Usuário não está logado."));
        WebPermissao ver = filtro.getTipo() == TipoPedestre.VISITANTE ? WebPermissao.VISITANTE_VER : WebPermissao.PEDESTRE_VER;
        if (!webPermissaoUseCase.resolverPermissoesWeb(usuario).contains(ver.getCodigo())) {
            throw new BusinessException("Você não possui permissão para ver estes cadastros.");
        }
    }
}

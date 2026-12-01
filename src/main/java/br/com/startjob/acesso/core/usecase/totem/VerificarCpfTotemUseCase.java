package br.com.startjob.acesso.core.usecase.totem;

import br.com.startjob.acesso.core.domain.pedestre.Pedestre;
import br.com.startjob.acesso.core.domain.totem.VerificacaoCpfTotem;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.PedestreGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.Set;

@RequiredArgsConstructor
@Component
public class VerificarCpfTotemUseCase {

    private final PedestreGateway pedestreGateway;
    private final UsuarioGateway usuarioGateway;
    private final WebPermissaoUseCase webPermissaoUseCase;

    @Transactional(readOnly = true)
    public VerificacaoCpfTotem execute(String cpf) {
        Usuario usuarioLogado = usuarioGateway.findLoggedUser()
                .orElseThrow(() -> new BusinessException("Usuário não está logado."));

        if (usuarioLogado.getCliente() == null || usuarioLogado.getCliente().getId() == null) {
            throw new BusinessException("Usuário logado não possui cliente associado.");
        }

        Set<String> permissoes = webPermissaoUseCase.resolverPermissoesWeb(usuarioLogado);
        if (!permissoes.contains(WebPermissao.TOTEM_AUTO_VER.getCodigo())) {
            throw new BusinessException("Você não possui permissão para acessar o totem de visitantes.");
        }

        String cpfLimpo = cpf != null ? cpf.replaceAll("\\D", "") : "";
        if (cpfLimpo.length() != 11) {
            throw new BusinessException("Informe um CPF válido.");
        }

        Optional<Pedestre> encontradoOpt = pedestreGateway.findByCpfAndCliente(
                cpfLimpo,
                usuarioLogado.getCliente().getId()
        );

        if (encontradoOpt.isEmpty()) {
            return VerificacaoCpfTotem.builder()
                    .existe(false)
                    .visitante(false)
                    .build();
        }

        Pedestre encontrado = encontradoOpt.get();
        if (encontrado.isPedestre()) {
            return VerificacaoCpfTotem.builder()
                    .existe(true)
                    .visitante(false)
                    .build();
        }

        return VerificacaoCpfTotem.builder()
                .existe(true)
                .visitante(true)
                .idPedestre(encontrado.getId())
                .nome(encontrado.getNome())
                .idEmpresa(encontrado.resolverIdEmpresaVisitada())
                .empresaVisitada(encontrado.getEmpresaVisitadaExibicao())
                .build();
    }
}

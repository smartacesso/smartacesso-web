package br.com.startjob.acesso.core.usecase.totem;

import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;
import br.com.startjob.acesso.core.domain.empresa.Empresa;
import br.com.startjob.acesso.core.domain.totem.ResultadoDecisaoTotem;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.StatusDecisaoTotem;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.CadastroExternoGateway;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Slf4j
@RequiredArgsConstructor
@Component
public class ProcessarRecusaTotemUseCase {

    static final String MENSAGEM_RECUSADO = "Solicitação recusada.";
    static final int MAX_MOTIVO_RECUSA = 500;

    private final CadastroExternoGateway cadastroExternoGateway;

    /**
     * Executa a recusa de uma solicitação pendente do totem, podendo ser chamada tanto pelo
     * fluxo autenticado quanto pelo fluxo público por token.
     */
    public ResultadoDecisaoTotem execute(CadastroExterno solicitacao, String motivoRecusa) {
        if (solicitacao == null
                || !StatusCadastroExterno.AGUARDANDO_APROVACAO.equals(solicitacao.getStatusCadastroExterno())) {
            throw new BusinessException("Solicitação não encontrada ou já decidida.");
        }

        String motivoLimpo = validarENormalizarMotivo(motivoRecusa);

        solicitacao.setStatusCadastroExterno(StatusCadastroExterno.RECUSADO);
        solicitacao.setMotivoRecusa(motivoLimpo);
        solicitacao.setDataDecisao(LocalDateTime.now());
        solicitacao.setToken(null);

        cadastroExternoGateway.save(solicitacao);

        Long idCliente = solicitacao.getCliente() != null ? solicitacao.getCliente().getId() : null;
        log.info("Solicitação totem recusada. idSolicitacao={}, idCliente={}", solicitacao.getId(), idCliente);

        Empresa empresa = solicitacao.getEmpresa();
        return ResultadoDecisaoTotem.builder()
                .status(StatusDecisaoTotem.RECUSADO)
                .mensagem(MENSAGEM_RECUSADO)
                .idSolicitacao(solicitacao.getId())
                .idPedestre(solicitacao.getPedestre() != null ? solicitacao.getPedestre().getId() : null)
                .nomeVisitante(solicitacao.getNomeVisitante())
                .cpfVisitante(solicitacao.getCpfVisitante())
                .idEmpresa(empresa != null ? empresa.getId() : null)
                .nomeEmpresa(empresa != null ? empresa.getNome() : null)
                .build();
    }

    public static String validarENormalizarMotivo(String motivoRecusa) {
        if (motivoRecusa == null || motivoRecusa.isBlank()) {
            throw new BusinessException("Informe o motivo da recusa.");
        }
        String motivoLimpo = motivoRecusa.trim();
        if (motivoLimpo.length() > MAX_MOTIVO_RECUSA) {
            throw new BusinessException("Motivo da recusa deve ter no máximo 500 caracteres.");
        }
        return motivoLimpo;
    }
}

package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;
import br.com.startjob.acesso.core.domain.empresa.Empresa;
import br.com.startjob.acesso.core.domain.pedestre.Pedestre;
import br.com.startjob.acesso.core.domain.totem.ResultadoDecisaoTotem;
import br.com.startjob.acesso.core.enumeration.StatusDecisaoTotem;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.usecase.totem.AprovarSolicitacaoTotemUseCase;
import br.com.startjob.acesso.core.usecase.totem.ContarAprovacoesTotemPendentesUseCase;
import br.com.startjob.acesso.core.usecase.totem.ListarAprovacoesTotemPendentesUseCase;
import br.com.startjob.acesso.core.usecase.totem.RecusarSolicitacaoTotemUseCase;
import br.com.startjob.acesso.entrypoint.api.handler.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AprovacaoTotemControllerTest {

    @Mock
    private ListarAprovacoesTotemPendentesUseCase listarAprovacoesTotemPendentesUseCase;

    @Mock
    private ContarAprovacoesTotemPendentesUseCase contarAprovacoesTotemPendentesUseCase;

    @Mock
    private AprovarSolicitacaoTotemUseCase aprovarSolicitacaoTotemUseCase;

    @Mock
    private RecusarSolicitacaoTotemUseCase recusarSolicitacaoTotemUseCase;

    @InjectMocks
    private AprovacaoTotemController controller;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver())
                .build();
    }

    @Test
    @DisplayName("GET /api/v1/aprovacoes-totem deve retornar 200 OK com solicitações pendentes paginadas")
    void deveListarPendentesPaginadas() throws Exception {
        byte[] fotoBytes = new byte[]{1, 2, 3, 4};
        String fotoBase64 = Base64.getEncoder().encodeToString(fotoBytes);

        CadastroExterno comFotoEPedestre = CadastroExterno.builder()
                .id(10L)
                .nomeVisitante("Maria Visitante")
                .cpfVisitante("12345678901")
                .empresa(Empresa.builder().id(5L).nome("Empresa Alfa").build())
                .observacaoTotem("[Facial pendente] Falha ao enviar")
                .dataCriacao(LocalDateTime.of(2026, 12, 1, 14, 30))
                .primeiraFoto(fotoBytes)
                .pedestre(Pedestre.builder().id(88L).build())
                .build();

        CadastroExterno semFoto = CadastroExterno.builder()
                .id(11L)
                .nomeVisitante("João Sem Foto")
                .cpfVisitante("XXX.XXX.XXX-XX")
                .empresa(Empresa.builder().id(6L).nome("Empresa Beta").build())
                .observacaoTotem("Entrega de documentos")
                .dataCriacao(LocalDateTime.of(2026, 12, 1, 14, 0))
                .build();

        Page<CadastroExterno> page = new PageImpl<>(
                List.of(comFotoEPedestre, semFoto),
                PageRequest.of(0, 15),
                2
        );
        when(listarAprovacoesTotemPendentesUseCase.execute(any())).thenReturn(page);

        mockMvc.perform(get("/api/v1/aprovacoes-totem")
                        .param("page", "0")
                        .param("size", "15"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(15))
                .andExpect(jsonPath("$.content[0].id").value(10))
                .andExpect(jsonPath("$.content[0].nomeVisitante").value("Maria Visitante"))
                .andExpect(jsonPath("$.content[0].cpfVisitante").value("12345678901"))
                .andExpect(jsonPath("$.content[0].idEmpresa").value(5))
                .andExpect(jsonPath("$.content[0].nomeEmpresa").value("Empresa Alfa"))
                .andExpect(jsonPath("$.content[0].observacaoTotem").value("[Facial pendente] Falha ao enviar"))
                .andExpect(jsonPath("$.content[0].fotoBase64").value(fotoBase64))
                .andExpect(jsonPath("$.content[0].possuiFoto").value(true))
                .andExpect(jsonPath("$.content[0].idPedestre").value(88))
                .andExpect(jsonPath("$.content[1].id").value(11))
                .andExpect(jsonPath("$.content[1].nomeVisitante").value("João Sem Foto"))
                .andExpect(jsonPath("$.content[1].cpfVisitante").value("XXX.XXX.XXX-XX"))
                .andExpect(jsonPath("$.content[1].fotoBase64").doesNotExist())
                .andExpect(jsonPath("$.content[1].possuiFoto").value(false))
                .andExpect(jsonPath("$.content[1].idPedestre").doesNotExist());

        verify(listarAprovacoesTotemPendentesUseCase, times(1)).execute(any());
    }

    @Test
    @DisplayName("GET /api/v1/aprovacoes-totem deve retornar 400 Bad Request quando BusinessException for lançada")
    void deveRetornar400QuandoSemPermissao() throws Exception {
        when(listarAprovacoesTotemPendentesUseCase.execute(any()))
                .thenThrow(new BusinessException("Você não possui permissão para visualizar aprovações pendentes do totem."));

        mockMvc.perform(get("/api/v1/aprovacoes-totem"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"))
                .andExpect(jsonPath("$.message").value("Você não possui permissão para visualizar aprovações pendentes do totem."));
    }

    @Test
    @DisplayName("GET /api/v1/aprovacoes-totem/pendentes/count deve retornar 200 OK com quantidadePendentes")
    void deveContarPendentesComSucesso() throws Exception {
        when(contarAprovacoesTotemPendentesUseCase.execute()).thenReturn(7L);

        mockMvc.perform(get("/api/v1/aprovacoes-totem/pendentes/count"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantidadePendentes").value(7));

        verify(contarAprovacoesTotemPendentesUseCase, times(1)).execute();
    }

    @Test
    @DisplayName("GET /api/v1/aprovacoes-totem/pendentes/count deve retornar 400 Bad Request quando BusinessException for lançada")
    void deveRetornar400AoContarQuandoSemPermissao() throws Exception {
        when(contarAprovacoesTotemPendentesUseCase.execute())
                .thenThrow(new BusinessException("Você não possui permissão para visualizar aprovações pendentes do totem."));

        mockMvc.perform(get("/api/v1/aprovacoes-totem/pendentes/count"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"))
                .andExpect(jsonPath("$.message").value("Você não possui permissão para visualizar aprovações pendentes do totem."));
    }

    @Test
    @DisplayName("POST /api/v1/aprovacoes-totem/{id}/aprovar deve retornar 200 OK com ResultadoDecisaoTotemResponse")
    void deveAprovarSolicitacaoComSucesso() throws Exception {
        ResultadoDecisaoTotem resultado = ResultadoDecisaoTotem.builder()
                .status(StatusDecisaoTotem.APROVADO)
                .mensagem("Visitante aprovado e liberado com sucesso.")
                .idSolicitacao(10L)
                .idPedestre(500L)
                .nomeVisitante("Maria Visitante")
                .cpfVisitante("12345678901")
                .idEmpresa(5L)
                .nomeEmpresa("Empresa Alfa")
                .build();

        when(aprovarSolicitacaoTotemUseCase.execute(10L)).thenReturn(resultado);

        mockMvc.perform(post("/api/v1/aprovacoes-totem/10/aprovar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APROVADO"))
                .andExpect(jsonPath("$.mensagem").value("Visitante aprovado e liberado com sucesso."))
                .andExpect(jsonPath("$.idSolicitacao").value(10))
                .andExpect(jsonPath("$.idPedestre").value(500))
                .andExpect(jsonPath("$.nomeVisitante").value("Maria Visitante"))
                .andExpect(jsonPath("$.cpfVisitante").value("12345678901"))
                .andExpect(jsonPath("$.idEmpresa").value(5))
                .andExpect(jsonPath("$.nomeEmpresa").value("Empresa Alfa"));

        verify(aprovarSolicitacaoTotemUseCase, times(1)).execute(10L);
    }

    @Test
    @DisplayName("POST /api/v1/aprovacoes-totem/{id}/aprovar deve retornar 200 OK com status PENDENTE_FACIAL quando facial falhar")
    void deveRetornarPendenteFacialQuandoEnvioFacialFalhar() throws Exception {
        ResultadoDecisaoTotem resultado = ResultadoDecisaoTotem.builder()
                .status(StatusDecisaoTotem.PENDENTE_FACIAL)
                .mensagem("Visitante gravado, mas o envio facial falhou. A solicitação permanece pendente.")
                .idSolicitacao(12L)
                .idPedestre(501L)
                .nomeVisitante("João Visitante")
                .cpfVisitante("22233344455")
                .idEmpresa(6L)
                .nomeEmpresa("Empresa Beta")
                .build();

        when(aprovarSolicitacaoTotemUseCase.execute(12L)).thenReturn(resultado);

        mockMvc.perform(post("/api/v1/aprovacoes-totem/12/aprovar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDENTE_FACIAL"))
                .andExpect(jsonPath("$.mensagem").value("Visitante gravado, mas o envio facial falhou. A solicitação permanece pendente."))
                .andExpect(jsonPath("$.idSolicitacao").value(12))
                .andExpect(jsonPath("$.idPedestre").value(501));

        verify(aprovarSolicitacaoTotemUseCase, times(1)).execute(12L);
    }

    @Test
    @DisplayName("POST /api/v1/aprovacoes-totem/{id}/aprovar deve retornar 400 Bad Request quando BusinessException for lançada")
    void deveRetornar400AoAprovarQuandoBusinessException() throws Exception {
        when(aprovarSolicitacaoTotemUseCase.execute(99L))
                .thenThrow(new BusinessException("Solicitação não encontrada ou já decidida."));

        mockMvc.perform(post("/api/v1/aprovacoes-totem/99/aprovar"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"))
                .andExpect(jsonPath("$.message").value("Solicitação não encontrada ou já decidida."));
    }

    @Test
    @DisplayName("POST /api/v1/aprovacoes-totem/{id}/recusar deve retornar 200 OK com ResultadoDecisaoTotemResponse")
    void deveRecusarSolicitacaoComSucesso() throws Exception {
        ResultadoDecisaoTotem resultado = ResultadoDecisaoTotem.builder()
                .status(StatusDecisaoTotem.RECUSADO)
                .mensagem("Solicitação recusada.")
                .idSolicitacao(10L)
                .idPedestre(null)
                .nomeVisitante("Maria Visitante")
                .cpfVisitante("12345678901")
                .idEmpresa(5L)
                .nomeEmpresa("Empresa Alfa")
                .build();

        when(recusarSolicitacaoTotemUseCase.execute(10L, "Visita não autorizada")).thenReturn(resultado);

        mockMvc.perform(post("/api/v1/aprovacoes-totem/10/recusar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "motivoRecusa": "Visita não autorizada"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECUSADO"))
                .andExpect(jsonPath("$.mensagem").value("Solicitação recusada."))
                .andExpect(jsonPath("$.idSolicitacao").value(10))
                .andExpect(jsonPath("$.idPedestre").doesNotExist())
                .andExpect(jsonPath("$.nomeVisitante").value("Maria Visitante"))
                .andExpect(jsonPath("$.cpfVisitante").value("12345678901"))
                .andExpect(jsonPath("$.idEmpresa").value(5))
                .andExpect(jsonPath("$.nomeEmpresa").value("Empresa Alfa"));

        verify(recusarSolicitacaoTotemUseCase, times(1)).execute(10L, "Visita não autorizada");
    }

    @Test
    @DisplayName("POST /api/v1/aprovacoes-totem/{id}/recusar deve retornar 400 VALIDATION_ERROR quando motivoRecusa for vazio")
    void deveRetornar400ValidationErrorAoRecusarComMotivoVazio() throws Exception {
        mockMvc.perform(post("/api/v1/aprovacoes-totem/10/recusar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "motivoRecusa": "   "
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        verifyNoInteractions(recusarSolicitacaoTotemUseCase);
    }

    @Test
    @DisplayName("POST /api/v1/aprovacoes-totem/{id}/recusar deve retornar 400 BUSINESS_ERROR quando BusinessException for lançada")
    void deveRetornar400BusinessErrorAoRecusar() throws Exception {
        when(recusarSolicitacaoTotemUseCase.execute(99L, "Motivo válido"))
                .thenThrow(new BusinessException("Solicitação não encontrada ou já decidida."));

        mockMvc.perform(post("/api/v1/aprovacoes-totem/99/recusar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "motivoRecusa": "Motivo válido"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"))
                .andExpect(jsonPath("$.message").value("Solicitação não encontrada ou já decidida."));
    }
}

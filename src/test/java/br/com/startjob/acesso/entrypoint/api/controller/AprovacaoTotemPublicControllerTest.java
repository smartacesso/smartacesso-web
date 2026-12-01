package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;
import br.com.startjob.acesso.core.domain.empresa.Empresa;
import br.com.startjob.acesso.core.domain.totem.ResultadoDecisaoTotem;
import br.com.startjob.acesso.core.enumeration.StatusDecisaoTotem;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.usecase.totem.AprovarSolicitacaoTotemPublicaUseCase;
import br.com.startjob.acesso.core.usecase.totem.ConsultarSolicitacaoTotemPublicaUseCase;
import br.com.startjob.acesso.core.usecase.totem.RecusarSolicitacaoTotemPublicaUseCase;
import br.com.startjob.acesso.entrypoint.api.handler.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.Base64;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AprovacaoTotemPublicControllerTest {

    @Mock
    private ConsultarSolicitacaoTotemPublicaUseCase consultarSolicitacaoTotemPublicaUseCase;

    @Mock
    private AprovarSolicitacaoTotemPublicaUseCase aprovarSolicitacaoTotemPublicaUseCase;

    @Mock
    private RecusarSolicitacaoTotemPublicaUseCase recusarSolicitacaoTotemPublicaUseCase;

    @InjectMocks
    private AprovacaoTotemPublicController controller;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("GET /api/v1/public/aprovacoes-totem deve retornar 200 OK com dados públicos e foto sem expor token")
    void deveConsultarSolicitacaoComFotoComSucesso() throws Exception {
        byte[] fotoBytes = new byte[]{1, 2, 3, 4};
        String fotoBase64 = Base64.getEncoder().encodeToString(fotoBytes);
        long token = 1893456000000L;

        CadastroExterno solicitacao = CadastroExterno.builder()
                .id(25L)
                .token(token)
                .nomeVisitante("Maria Visitante")
                .cpfVisitante("12345678901")
                .empresa(Empresa.builder().id(5L).nome("Empresa Alfa").build())
                .observacaoTotem("Reunião na sala 3")
                .dataCriacao(LocalDateTime.of(2026, 12, 1, 15, 0))
                .primeiraFoto(fotoBytes)
                .build();

        when(consultarSolicitacaoTotemPublicaUseCase.execute(1L, token)).thenReturn(solicitacao);

        mockMvc.perform(get("/api/v1/public/aprovacoes-totem")
                        .param("cliente", "1")
                        .param("token", String.valueOf(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(25))
                .andExpect(jsonPath("$.nomeVisitante").value("Maria Visitante"))
                .andExpect(jsonPath("$.cpfVisitante").value("12345678901"))
                .andExpect(jsonPath("$.nomeEmpresa").value("Empresa Alfa"))
                .andExpect(jsonPath("$.observacaoTotem").value("Reunião na sala 3"))
                .andExpect(jsonPath("$.dataCriacao").exists())
                .andExpect(jsonPath("$.fotoBase64").value(fotoBase64))
                .andExpect(jsonPath("$.possuiFoto").value(true))
                .andExpect(jsonPath("$.token").doesNotExist())
                .andExpect(jsonPath("$.idEmpresa").doesNotExist())
                .andExpect(jsonPath("$.idPedestre").doesNotExist());

        verify(consultarSolicitacaoTotemPublicaUseCase, times(1)).execute(1L, token);
    }

    @Test
    @DisplayName("GET /api/v1/public/aprovacoes-totem deve omitir fotoBase64 quando solicitação não possuir foto")
    void deveConsultarSolicitacaoSemFoto() throws Exception {
        long token = 1893456000001L;

        CadastroExterno solicitacao = CadastroExterno.builder()
                .id(26L)
                .token(token)
                .nomeVisitante("João Sem Foto")
                .cpfVisitante("98765432100")
                .empresa(Empresa.builder().id(6L).nome("Empresa Beta").build())
                .dataCriacao(LocalDateTime.of(2026, 12, 1, 15, 30))
                .build();

        when(consultarSolicitacaoTotemPublicaUseCase.execute(2L, token)).thenReturn(solicitacao);

        mockMvc.perform(get("/api/v1/public/aprovacoes-totem")
                        .param("cliente", "2")
                        .param("token", String.valueOf(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(26))
                .andExpect(jsonPath("$.nomeVisitante").value("João Sem Foto"))
                .andExpect(jsonPath("$.cpfVisitante").value("98765432100"))
                .andExpect(jsonPath("$.nomeEmpresa").value("Empresa Beta"))
                .andExpect(jsonPath("$.fotoBase64").doesNotExist())
                .andExpect(jsonPath("$.possuiFoto").value(false));

        verify(consultarSolicitacaoTotemPublicaUseCase, times(1)).execute(2L, token);
    }

    @Test
    @DisplayName("GET /api/v1/public/aprovacoes-totem deve retornar 400 BUSINESS_ERROR quando BusinessException for lançada")
    void deveRetornar400BusinessErrorQuandoLinkExpiradoOuDecidido() throws Exception {
        long token = 1000L;

        when(consultarSolicitacaoTotemPublicaUseCase.execute(1L, token))
                .thenThrow(new BusinessException("Link expirado ou solicitação já decidida."));

        mockMvc.perform(get("/api/v1/public/aprovacoes-totem")
                        .param("cliente", "1")
                        .param("token", String.valueOf(token)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"))
                .andExpect(jsonPath("$.message").value("Link expirado ou solicitação já decidida."));
    }

    @Test
    @DisplayName("POST /api/v1/public/aprovacoes-totem/aprovar deve retornar 200 OK com status APROVADO")
    void deveAprovarSolicitacaoPublicaComSucesso() throws Exception {
        long token = 1893456000000L;

        ResultadoDecisaoTotem resultado = ResultadoDecisaoTotem.builder()
                .status(StatusDecisaoTotem.APROVADO)
                .mensagem("Visitante aprovado e liberado com sucesso.")
                .idSolicitacao(25L)
                .idPedestre(500L)
                .nomeVisitante("Maria Visitante")
                .cpfVisitante("12345678901")
                .idEmpresa(5L)
                .nomeEmpresa("Empresa Alfa")
                .build();

        when(aprovarSolicitacaoTotemPublicaUseCase.execute(1L, token)).thenReturn(resultado);

        mockMvc.perform(post("/api/v1/public/aprovacoes-totem/aprovar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "cliente": 1,
                                    "token": 1893456000000
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APROVADO"))
                .andExpect(jsonPath("$.mensagem").value("Visitante aprovado e liberado com sucesso."))
                .andExpect(jsonPath("$.idSolicitacao").value(25))
                .andExpect(jsonPath("$.idPedestre").value(500))
                .andExpect(jsonPath("$.nomeVisitante").value("Maria Visitante"))
                .andExpect(jsonPath("$.cpfVisitante").value("12345678901"))
                .andExpect(jsonPath("$.idEmpresa").value(5))
                .andExpect(jsonPath("$.nomeEmpresa").value("Empresa Alfa"));

        verify(aprovarSolicitacaoTotemPublicaUseCase, times(1)).execute(1L, token);
    }

    @Test
    @DisplayName("POST /api/v1/public/aprovacoes-totem/aprovar deve retornar 200 OK com status PENDENTE_FACIAL")
    void deveRetornarPendenteFacialAoAprovarSolicitacaoPublica() throws Exception {
        long token = 1893456000001L;

        ResultadoDecisaoTotem resultado = ResultadoDecisaoTotem.builder()
                .status(StatusDecisaoTotem.PENDENTE_FACIAL)
                .mensagem("Visitante gravado, mas o envio facial falhou. A solicitação permanece pendente.")
                .idSolicitacao(26L)
                .idPedestre(501L)
                .nomeVisitante("João Visitante")
                .cpfVisitante("98765432100")
                .idEmpresa(6L)
                .nomeEmpresa("Empresa Beta")
                .build();

        when(aprovarSolicitacaoTotemPublicaUseCase.execute(2L, token)).thenReturn(resultado);

        mockMvc.perform(post("/api/v1/public/aprovacoes-totem/aprovar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "cliente": 2,
                                    "token": 1893456000001
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDENTE_FACIAL"))
                .andExpect(jsonPath("$.mensagem").value("Visitante gravado, mas o envio facial falhou. A solicitação permanece pendente."))
                .andExpect(jsonPath("$.idSolicitacao").value(26))
                .andExpect(jsonPath("$.idPedestre").value(501))
                .andExpect(jsonPath("$.nomeVisitante").value("João Visitante"))
                .andExpect(jsonPath("$.cpfVisitante").value("98765432100"));

        verify(aprovarSolicitacaoTotemPublicaUseCase, times(1)).execute(2L, token);
    }

    @Test
    @DisplayName("POST /api/v1/public/aprovacoes-totem/aprovar deve retornar 400 VALIDATION_ERROR quando cliente ou token forem nulos")
    void deveRetornar400ValidationErrorAoAprovarSemCamposObrigatorios() throws Exception {
        mockMvc.perform(post("/api/v1/public/aprovacoes-totem/aprovar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "cliente": 1
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        verifyNoInteractions(aprovarSolicitacaoTotemPublicaUseCase);
    }

    @Test
    @DisplayName("POST /api/v1/public/aprovacoes-totem/aprovar deve retornar 400 BUSINESS_ERROR quando BusinessException for lançada")
    void deveRetornar400BusinessErrorAoAprovarQuandoLinkExpiradoOuDecidido() throws Exception {
        long token = 1000L;

        when(aprovarSolicitacaoTotemPublicaUseCase.execute(1L, token))
                .thenThrow(new BusinessException("Link expirado ou solicitação já decidida."));

        mockMvc.perform(post("/api/v1/public/aprovacoes-totem/aprovar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "cliente": 1,
                                    "token": 1000
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"))
                .andExpect(jsonPath("$.message").value("Link expirado ou solicitação já decidida."));
    }

    @Test
    @DisplayName("POST /api/v1/public/aprovacoes-totem/recusar deve retornar 200 OK com status RECUSADO")
    void deveRecusarSolicitacaoPublicaComSucesso() throws Exception {
        long token = 1893456000000L;

        ResultadoDecisaoTotem resultado = ResultadoDecisaoTotem.builder()
                .status(StatusDecisaoTotem.RECUSADO)
                .mensagem("Solicitação recusada.")
                .idSolicitacao(25L)
                .nomeVisitante("Maria Visitante")
                .cpfVisitante("12345678901")
                .idEmpresa(5L)
                .nomeEmpresa("Empresa Alfa")
                .build();

        when(recusarSolicitacaoTotemPublicaUseCase.execute(1L, token, "Visita não agendada."))
                .thenReturn(resultado);

        mockMvc.perform(post("/api/v1/public/aprovacoes-totem/recusar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "cliente": 1,
                                    "token": 1893456000000,
                                    "motivoRecusa": "Visita não agendada."
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("RECUSADO"))
                .andExpect(jsonPath("$.mensagem").value("Solicitação recusada."))
                .andExpect(jsonPath("$.idSolicitacao").value(25))
                .andExpect(jsonPath("$.idPedestre").doesNotExist())
                .andExpect(jsonPath("$.nomeVisitante").value("Maria Visitante"))
                .andExpect(jsonPath("$.cpfVisitante").value("12345678901"))
                .andExpect(jsonPath("$.idEmpresa").value(5))
                .andExpect(jsonPath("$.nomeEmpresa").value("Empresa Alfa"));

        verify(recusarSolicitacaoTotemPublicaUseCase, times(1)).execute(1L, token, "Visita não agendada.");
    }

    @Test
    @DisplayName("POST /api/v1/public/aprovacoes-totem/recusar deve retornar 400 VALIDATION_ERROR quando payload for inválido")
    void deveRetornar400ValidationErrorAoRecusarComPayloadInvalido() throws Exception {
        mockMvc.perform(post("/api/v1/public/aprovacoes-totem/recusar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "cliente": 1,
                                    "token": 1893456000000,
                                    "motivoRecusa": "   "
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        String motivoLongo = "A".repeat(501);
        mockMvc.perform(post("/api/v1/public/aprovacoes-totem/recusar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "cliente": 1,
                                    "token": 1893456000000,
                                    "motivoRecusa": "%s"
                                }
                                """.formatted(motivoLongo)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        verifyNoInteractions(recusarSolicitacaoTotemPublicaUseCase);
    }

    @Test
    @DisplayName("POST /api/v1/public/aprovacoes-totem/recusar deve retornar 400 BUSINESS_ERROR quando BusinessException for lançada")
    void deveRetornar400BusinessErrorAoRecusarQuandoLinkExpiradoOuDecidido() throws Exception {
        long token = 1000L;

        when(recusarSolicitacaoTotemPublicaUseCase.execute(1L, token, "Sem autorização"))
                .thenThrow(new BusinessException("Link expirado ou solicitação já decidida."));

        mockMvc.perform(post("/api/v1/public/aprovacoes-totem/recusar")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "cliente": 1,
                                    "token": 1000,
                                    "motivoRecusa": "Sem autorização"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"))
                .andExpect(jsonPath("$.message").value("Link expirado ou solicitação já decidida."));
    }
}

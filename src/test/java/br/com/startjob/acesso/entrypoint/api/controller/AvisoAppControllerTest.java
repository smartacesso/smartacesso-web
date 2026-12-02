package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.domain.avisoapp.AvisoApp;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.usecase.avisoapp.ConsultaAvisoAppUseCase;
import br.com.startjob.acesso.core.usecase.avisoapp.SalvarAvisoAppUseCase;
import br.com.startjob.acesso.entrypoint.api.handler.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AvisoAppControllerTest {

    private static final byte[] PNG_BYTES = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A};

    @Mock
    private ConsultaAvisoAppUseCase consultaAvisoAppUseCase;

    @Mock
    private SalvarAvisoAppUseCase salvarAvisoAppUseCase;

    @InjectMocks
    private AvisoAppController controller;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("GET /api/v1/avisos-app/{id} deve retornar 200 OK com dados e imagem do aviso")
    void deveBuscarAvisoPorIdComSucesso() throws Exception {
        String pngBase64 = Base64.getEncoder().encodeToString(PNG_BYTES);
        AvisoApp aviso = AvisoApp.builder()
                .id(12L)
                .titulo("Aviso de manutenção")
                .descricao("Elevador social em manutenção.")
                .dataPublicacao(LocalDateTime.of(2026, 12, 1, 9, 0))
                .imagem(PNG_BYTES)
                .build();

        when(consultaAvisoAppUseCase.buscarPorId(12L)).thenReturn(aviso);

        mockMvc.perform(get("/api/v1/avisos-app/{id}", 12L))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(12))
                .andExpect(jsonPath("$.titulo").value("Aviso de manutenção"))
                .andExpect(jsonPath("$.descricao").value("Elevador social em manutenção."))
                .andExpect(jsonPath("$.possuiImagem").value(true))
                .andExpect(jsonPath("$.imagemBase64").value(pngBase64))
                .andExpect(jsonPath("$.imagemContentType").value("image/png"));

        verify(consultaAvisoAppUseCase, times(1)).buscarPorId(12L);
    }

    @Test
    @DisplayName("POST /api/v1/avisos-app deve decodificar Data URL Base64 e retornar 200 OK")
    void deveSalvarAvisoComDataUrlBase64() throws Exception {
        String pngBase64 = Base64.getEncoder().encodeToString(PNG_BYTES);
        AvisoApp salvo = AvisoApp.builder()
                .id(1L)
                .titulo("Festa junina")
                .descricao("Sábado às 18h")
                .dataPublicacao(LocalDateTime.of(2026, 12, 1, 18, 0))
                .imagem(PNG_BYTES)
                .build();

        when(salvarAvisoAppUseCase.execute(any(AvisoApp.class), eq(false))).thenReturn(salvo);

        String json = """
                {
                    "titulo": "Festa junina",
                    "descricao": "Sábado às 18h",
                    "dataPublicacao": "2026-12-01T18:00:00",
                    "imagemBase64": "data:image/png;base64,%s"
                }
                """.formatted(pngBase64);

        mockMvc.perform(post("/api/v1/avisos-app")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.titulo").value("Festa junina"))
                .andExpect(jsonPath("$.possuiImagem").value(true))
                .andExpect(jsonPath("$.imagemBase64").value(pngBase64))
                .andExpect(jsonPath("$.imagemContentType").value("image/png"));

        ArgumentCaptor<AvisoApp> captor = ArgumentCaptor.forClass(AvisoApp.class);
        verify(salvarAvisoAppUseCase).execute(captor.capture(), eq(false));
        assertArrayEquals(PNG_BYTES, captor.getValue().getImagem());
    }

    @Test
    @DisplayName("POST /api/v1/avisos-app deve retornar 400 VALIDATION_ERROR quando título estiver vazio")
    void deveRetornar400QuandoTituloVazio() throws Exception {
        String json = """
                {
                    "titulo": "   ",
                    "descricao": "Texto"
                }
                """;

        mockMvc.perform(post("/api/v1/avisos-app")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        verifyNoInteractions(salvarAvisoAppUseCase);
    }

    @Test
    @DisplayName("POST /api/v1/avisos-app deve retornar 400 BUSINESS_ERROR quando Base64 for inválido")
    void deveRetornar400QuandoBase64Invalido() throws Exception {
        String json = """
                {
                    "titulo": "Aviso",
                    "imagemBase64": "%%%base64-invalido%%%"
                }
                """;

        mockMvc.perform(post("/api/v1/avisos-app")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"))
                .andExpect(jsonPath("$.message").value("Formato de imagem em Base64 inválido."));

        verifyNoInteractions(salvarAvisoAppUseCase);
    }

    @Test
    @DisplayName("POST /api/v1/avisos-app deve retornar 400 BUSINESS_ERROR quando BusinessException for lançada")
    void deveRetornar400QuandoBusinessException() throws Exception {
        when(salvarAvisoAppUseCase.execute(any(AvisoApp.class), eq(false)))
                .thenThrow(new BusinessException("Você não possui permissão para salvar avisos do app."));

        String json = """
                {
                    "titulo": "Aviso"
                }
                """;

        mockMvc.perform(post("/api/v1/avisos-app")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"))
                .andExpect(jsonPath("$.message").value("Você não possui permissão para salvar avisos do app."));
    }
}

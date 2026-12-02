package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.domain.avisoapp.AvisoApp;
import br.com.startjob.acesso.core.domain.avisoapp.AvisoAppResumo;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.usecase.avisoapp.ConsultaAvisoAppUseCase;
import br.com.startjob.acesso.core.usecase.avisoapp.ExcluirAvisoAppUseCase;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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

    @Mock
    private ExcluirAvisoAppUseCase excluirAvisoAppUseCase;

    @InjectMocks
    private AvisoAppController controller;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new PageableHandlerMethodArgumentResolver())
                .build();
    }

    @Test
    @DisplayName("GET /api/v1/avisos-app deve retornar 200 OK com página de avisos filtrada por busca")
    void deveListarAvisosPaginadosComSucesso() throws Exception {
        AvisoAppResumo resumo = AvisoAppResumo.builder()
                .id(12L)
                .titulo("Aviso de manutenção")
                .descricao("Elevador social em manutenção.")
                .dataPublicacao(LocalDateTime.of(2026, 12, 1, 9, 0))
                .possuiImagem(true)
                .build();

        Page<AvisoAppResumo> page = new PageImpl<>(List.of(resumo), PageRequest.of(0, 10), 1);
        when(consultaAvisoAppUseCase.execute(eq("manutenção"), any())).thenReturn(page);

        mockMvc.perform(get("/api/v1/avisos-app")
                        .param("busca", "manutenção")
                        .param("page", "0")
                        .param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(12))
                .andExpect(jsonPath("$.content[0].titulo").value("Aviso de manutenção"))
                .andExpect(jsonPath("$.content[0].descricao").value("Elevador social em manutenção."))
                .andExpect(jsonPath("$.content[0].possuiImagem").value(true))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(10));

        verify(consultaAvisoAppUseCase, times(1)).execute(eq("manutenção"), any());
    }

    @Test
    @DisplayName("GET /api/v1/avisos-app deve aceitar parâmetro titulo como alias de busca")
    void deveListarAvisosComParametroTitulo() throws Exception {
        when(consultaAvisoAppUseCase.execute(eq("assembleia"), any()))
                .thenReturn(Page.empty(PageRequest.of(0, 10)));

        mockMvc.perform(get("/api/v1/avisos-app")
                        .param("titulo", "assembleia"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.totalElements").value(0));

        verify(consultaAvisoAppUseCase, times(1)).execute(eq("assembleia"), any());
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

    @Test
    @DisplayName("DELETE /api/v1/avisos-app/{id} deve retornar 204 No Content ao excluir aviso")
    void deveExcluirAvisoComSucesso() throws Exception {
        doNothing().when(excluirAvisoAppUseCase).execute(10L);

        mockMvc.perform(delete("/api/v1/avisos-app/{id}", 10L))
                .andExpect(status().isNoContent());

        verify(excluirAvisoAppUseCase, times(1)).execute(10L);
    }

    @Test
    @DisplayName("DELETE /api/v1/avisos-app/{id} deve retornar 400 BUSINESS_ERROR quando sem permissão")
    void deveRetornar400QuandoSemPermissaoAoExcluir() throws Exception {
        doThrow(new BusinessException("Você não possui permissão para excluir avisos do app."))
                .when(excluirAvisoAppUseCase).execute(10L);

        mockMvc.perform(delete("/api/v1/avisos-app/{id}", 10L))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"))
                .andExpect(jsonPath("$.message").value("Você não possui permissão para excluir avisos do app."));

        verify(excluirAvisoAppUseCase, times(1)).execute(10L);
    }
}

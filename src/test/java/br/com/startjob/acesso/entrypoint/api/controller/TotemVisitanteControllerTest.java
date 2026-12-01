package br.com.startjob.acesso.entrypoint.api.controller;

import br.com.startjob.acesso.core.domain.empresa.Empresa;
import br.com.startjob.acesso.core.domain.totem.CadastroTotemInput;
import br.com.startjob.acesso.core.domain.totem.ResultadoCadastroTotem;
import br.com.startjob.acesso.core.domain.totem.VerificacaoCpfTotem;
import br.com.startjob.acesso.core.enumeration.StatusResultadoTotem;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.usecase.totem.CadastrarVisitanteTotemUseCase;
import br.com.startjob.acesso.core.usecase.totem.ListarEmpresasTotemUseCase;
import br.com.startjob.acesso.core.usecase.totem.VerificarCpfTotemUseCase;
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

import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class TotemVisitanteControllerTest {

    @Mock
    private ListarEmpresasTotemUseCase listarEmpresasTotemUseCase;

    @Mock
    private VerificarCpfTotemUseCase verificarCpfTotemUseCase;

    @Mock
    private CadastrarVisitanteTotemUseCase cadastrarVisitanteTotemUseCase;

    @InjectMocks
    private TotemVisitanteController controller;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("GET /api/v1/totem-visitantes/empresas deve retornar 200 OK com lista de empresas")
    void deveListarEmpresas() throws Exception {
        when(listarEmpresasTotemUseCase.execute()).thenReturn(List.of(
                Empresa.builder().id(1L).nome("Empresa Alfa").autoAtendimentoLiberado(true).build(),
                Empresa.builder().id(2L).nome("Empresa Beta").autoAtendimentoLiberado(false).build()
        ));

        mockMvc.perform(get("/api/v1/totem-visitantes/empresas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].nome").value("Empresa Alfa"))
                .andExpect(jsonPath("$[0].autoAtendimentoLiberado").value(true))
                .andExpect(jsonPath("$[1].id").value(2))
                .andExpect(jsonPath("$[1].autoAtendimentoLiberado").value(false));
    }

    @Test
    @DisplayName("GET /api/v1/totem-visitantes/verificar-cpf deve retornar 200 OK com resultado da consulta")
    void deveVerificarCpf() throws Exception {
        when(verificarCpfTotemUseCase.execute("123.456.789-01")).thenReturn(
                VerificacaoCpfTotem.builder()
                        .existe(true)
                        .visitante(true)
                        .idPedestre(50L)
                        .nome("Maria Visitante")
                        .idEmpresa(7L)
                        .empresaVisitada("StartJob")
                        .build()
        );

        mockMvc.perform(get("/api/v1/totem-visitantes/verificar-cpf")
                        .param("cpf", "123.456.789-01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.existe").value(true))
                .andExpect(jsonPath("$.visitante").value(true))
                .andExpect(jsonPath("$.idPedestre").value(50))
                .andExpect(jsonPath("$.nome").value("Maria Visitante"))
                .andExpect(jsonPath("$.idEmpresa").value(7))
                .andExpect(jsonPath("$.empresaVisitada").value("StartJob"));
    }

    @Test
    @DisplayName("POST /api/v1/totem-visitantes deve decodificar data URL Base64 e retornar 200 OK")
    void deveCadastrarVisitanteComDataUrlBase64() throws Exception {
        byte[] fotoBytes = new byte[]{10, 20, 30};
        String dataUrl = "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(fotoBytes);

        when(cadastrarVisitanteTotemUseCase.execute(any(CadastroTotemInput.class))).thenReturn(
                ResultadoCadastroTotem.builder()
                        .status(StatusResultadoTotem.APROVADO_AUTOMATICAMENTE)
                        .mensagem("Cadastro concluído com sucesso!")
                        .idPedestre(100L)
                        .cpf("12345678901")
                        .nome("Maria Visitante")
                        .idEmpresa(5L)
                        .nomeEmpresa("StartJob")
                        .build()
        );

        String json = """
                {
                    "cpf": "123.456.789-01",
                    "nome": "Maria Visitante",
                    "idEmpresa": 5,
                    "observacoes": "Reunião",
                    "fotoBase64": "%s"
                }
                """.formatted(dataUrl);

        mockMvc.perform(post("/api/v1/totem-visitantes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APROVADO_AUTOMATICAMENTE"))
                .andExpect(jsonPath("$.mensagem").value("Cadastro concluído com sucesso!"))
                .andExpect(jsonPath("$.idPedestre").value(100))
                .andExpect(jsonPath("$.cpf").value("12345678901"));

        ArgumentCaptor<CadastroTotemInput> captor = ArgumentCaptor.forClass(CadastroTotemInput.class);
        verify(cadastrarVisitanteTotemUseCase).execute(captor.capture());
        assertEquals("123.456.789-01", captor.getValue().getCpf());
        assertEquals(5L, captor.getValue().getIdEmpresa());
        assertArrayEquals(fotoBytes, captor.getValue().getFoto());
    }

    @Test
    @DisplayName("POST /api/v1/totem-visitantes deve retornar 400 Bad Request quando campos obrigatórios faltarem")
    void deveRetornar400QuandoValidacaoFalhar() throws Exception {
        String jsonInvalido = """
                {
                    "cpf": "",
                    "nome": "",
                    "idEmpresa": null,
                    "fotoBase64": ""
                }
                """;

        mockMvc.perform(post("/api/v1/totem-visitantes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonInvalido))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        verifyNoInteractions(cadastrarVisitanteTotemUseCase);
    }

    @Test
    @DisplayName("POST /api/v1/totem-visitantes deve retornar 400 Bad Request quando BusinessException for lançada")
    void deveRetornar400QuandoBusinessException() throws Exception {
        when(cadastrarVisitanteTotemUseCase.execute(any()))
                .thenThrow(new BusinessException("Liberado apenas para visitantes."));

        String json = """
                {
                    "cpf": "12345678901",
                    "nome": "João",
                    "idEmpresa": 5,
                    "fotoBase64": "%s"
                }
                """.formatted(Base64.getEncoder().encodeToString(new byte[]{1, 2}));

        mockMvc.perform(post("/api/v1/totem-visitantes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BUSINESS_ERROR"))
                .andExpect(jsonPath("$.message").value("Liberado apenas para visitantes."));
    }
}

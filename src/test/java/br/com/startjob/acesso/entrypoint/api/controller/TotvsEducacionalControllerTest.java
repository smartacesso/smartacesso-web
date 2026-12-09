package br.com.startjob.acesso.entrypoint.api.controller;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = "smartacesso.totvs-educacional.token=token-de-teste-educacional")
class TotvsEducacionalControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    @DisplayName("Educacional: 201 com o token da integração, 401 sem ele ou com outro")
    void alunos() throws Exception {
        String corpo = "[{\"nome\":\"Aluno\",\"matricula\":\"1\",\"cpf\":\"123\"}]";
        mockMvc.perform(post("/restful-services/educacional/alunos").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo).header("Authorization", "Bearer token-de-teste-educacional"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value(201));
        mockMvc.perform(post("/restful-services/educacional/alunos").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo).header("Authorization", "Bearer outro"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.mensagem").value("Credenciais inválidas"));
        mockMvc.perform(post("/restful-services/educacional/alunos").contentType(MediaType.APPLICATION_JSON)
                        .content(corpo))
                .andExpect(status().isUnauthorized());
    }
}

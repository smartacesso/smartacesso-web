package br.com.startjob.acesso.entrypoint.api.publico;

import br.com.startjob.acesso.core.gateway.EmailGateway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ContatoPublicIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @MockitoBean
    private EmailGateway email;

    @BeforeEach
    void smtp() {
        when(email.configurado()).thenReturn(true);
    }

    @Test
    void semLoginMandaOContatoParaOEmailComercialComOsDadosEscapados() throws Exception {
        postar("10.0.0.1", "{\"nome\":\"Ana <b>Souza</b>\",\"telefone\":\"(31) 99999-0000\","
                + "\"email\":\"ana@exemplo.com\",\"mensagem\":\"Quero uma demonstração\\nno condomínio\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Recebemos seu contato. Retornaremos em breve."));

        ArgumentCaptor<String> html = ArgumentCaptor.forClass(String.class);
        verify(email).enviarHtml(eq("contato@smartempresarial.com.br"), eq("Contato pelo site - Ana <b>Souza</b>"),
                html.capture());
        assertThat(html.getValue())
                .contains("Ana &lt;b&gt;Souza&lt;/b&gt;", "(31) 99999-0000", "ana@exemplo.com",
                        "Quero uma demonstração<br/>no condomínio")
                .doesNotContain("<b>Souza</b>");
    }

    @Test
    void recusaSemNomeOuTelefoneEDescartaRoboSemAvisar() throws Exception {
        postar("10.0.0.2", "{\"nome\":\"Ana\",\"telefone\":\"123\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Informe um WhatsApp ou telefone com DDD."));
        postar("10.0.0.2", "{\"nome\":\"\",\"telefone\":\"31999990000\"}")
                .andExpect(status().isBadRequest());
        postar("10.0.0.2", "{\"nome\":\"Robo\",\"telefone\":\"31999990000\",\"site\":\"http://spam\"}")
                .andExpect(status().isOk());
        verify(email, never()).enviarHtml(anyString(), anyString(), anyString());
    }

    @Test
    void semSmtpConfiguradoIndicaOEmailParaEscreverDireto() throws Exception {
        when(email.configurado()).thenReturn(false);
        postar("10.0.0.3", "{\"nome\":\"Ana\",\"telefone\":\"31999990000\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(
                        "O envio está indisponível agora. Escreva para contato@smartempresarial.com.br."));
    }

    @Test
    void limitaCincoEnviosPorHoraDoMesmoEndereco() throws Exception {
        for (int i = 0; i < 5; i++) {
            postar("10.0.0.4", "{\"nome\":\"Ana\",\"telefone\":\"31999990000\"}").andExpect(status().isOk());
        }
        postar("10.0.0.4", "{\"nome\":\"Ana\",\"telefone\":\"31999990000\"}")
                .andExpect(status().isTooManyRequests());
        // Outro endereço segue livre; o X-Forwarded-For forjado pelo cliente (primeiro da lista) não conta.
        postar("1.2.3.4, 10.0.0.5", "{\"nome\":\"Bia\",\"telefone\":\"31999990000\"}").andExpect(status().isOk());
    }

    private ResultActions postar(String ip, String json) throws Exception {
        return mockMvc.perform(post("/api/v1/public/contato")
                .header("X-Forwarded-For", ip)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }
}

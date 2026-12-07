package br.com.startjob.acesso.entrypoint.api.estacao;

import br.com.startjob.acesso.core.domain.desktop.ComandoDesktop;
import br.com.startjob.acesso.core.domain.desktop.ResultadoComandoDesktop;
import br.com.startjob.acesso.core.enumeration.TipoResultadoComandoDesktop;
import br.com.startjob.acesso.core.gateway.DesktopSyncGateway;
import br.com.startjob.acesso.entrypoint.api.security.jwt.JwtService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LiberacaoEstacaoIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JwtService jwtService;
    @MockitoBean
    private DesktopSyncGateway desktopSyncGateway;

    @Test
    @DisplayName("RELEASE_TURNSTILE vai à principal do cliente do token; offline é 503; sem identifier é 400")
    void liberar() throws Exception {
        String token = jwtService.generateEstacaoToken(2L, 77L, "Secundária", "sec");
        when(desktopSyncGateway.enviarComandoPrincipal(eq(77L), any()))
                .thenReturn(ResultadoComandoDesktop.builder().tipo(TipoResultadoComandoDesktop.OK).build())
                .thenReturn(ResultadoComandoDesktop.builder().tipo(TipoResultadoComandoDesktop.DESCONECTADO).build());

        mockMvc.perform(post("/restful-services/access/releaseTurnstile").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"INNER_1\"}").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true));
        ArgumentCaptor<ComandoDesktop> comando = ArgumentCaptor.forClass(ComandoDesktop.class);
        verify(desktopSyncGateway).enviarComandoPrincipal(eq(77L), comando.capture());
        assertThat(comando.getValue().action()).isEqualTo("RELEASE_TURNSTILE");
        assertThat(comando.getValue().identifier()).isEqualTo("INNER_1");

        mockMvc.perform(post("/restful-services/access/releaseTurnstile").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"INNER_1\"}").header("Authorization", "Bearer " + token))
                .andExpect(status().isServiceUnavailable());
        mockMvc.perform(post("/restful-services/access/releaseTurnstile").contentType(MediaType.APPLICATION_JSON)
                        .content("{}").header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("releaseHikivision usa devIndex se não vier deviceId; sem estação no canal é 503")
    void liberarHikivision() throws Exception {
        String token = jwtService.generateEstacaoToken(2L, 78L, "Secundária", "sec");
        when(desktopSyncGateway.liberarHikivision(78L, "CAM-1")).thenReturn(true);

        mockMvc.perform(post("/restful-services/access/releaseHikivision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"devIndex\":\"CAM-1\"}").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true));
        mockMvc.perform(post("/restful-services/access/releaseHikivision").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deviceId\":\"CAM-2\"}").header("Authorization", "Bearer " + token))
                .andExpect(status().isServiceUnavailable());
        mockMvc.perform(post("/restful-services/access/releaseHikivision").contentType(MediaType.APPLICATION_JSON)
                        .content("{}").header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest());
    }
}

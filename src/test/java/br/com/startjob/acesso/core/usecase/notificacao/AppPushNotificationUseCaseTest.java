package br.com.startjob.acesso.core.usecase.notificacao;

import br.com.startjob.acesso.core.domain.avisoapp.AvisoApp;
import br.com.startjob.acesso.core.domain.cliente.Cliente;
import br.com.startjob.acesso.core.domain.notificacao.DeviceToken;
import br.com.startjob.acesso.core.domain.notificacao.PushSendResult;
import br.com.startjob.acesso.core.gateway.DeviceTokenGateway;
import br.com.startjob.acesso.core.gateway.PedestreGateway;
import br.com.startjob.acesso.core.gateway.PushNotificationClient;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AppPushNotificationUseCaseTest {

    @Mock
    private PedestreGateway pedestreGateway;

    @Mock
    private DeviceTokenGateway deviceTokenGateway;

    @Mock
    private PushNotificationClient pushNotificationClient;

    @InjectMocks
    private AppPushNotificationUseCase useCase;

    @Test
    @DisplayName("notificarAviso não deve disparar push quando aviso não for novo (edição)")
    void naoDeveNotificarNaEdicao() {
        AvisoApp aviso = AvisoApp.builder()
                .id(10L)
                .cliente(Cliente.builder().id(1L).build())
                .titulo("Aviso editado")
                .build();

        useCase.notificarAviso(aviso, false);

        verifyNoInteractions(pedestreGateway, deviceTokenGateway, pushNotificationClient);
    }

    @Test
    @DisplayName("notificarAviso deve enviar push para tokens ativos válidos, ignorar Expo e invalidar token inválido")
    void deveEnviarPushEInvalidarTokenInvalido() {
        String descricaoLonga = "A".repeat(200);
        AvisoApp aviso = AvisoApp.builder()
                .id(42L)
                .cliente(Cliente.builder().id(1L).build())
                .titulo("  Manutenção programada  ")
                .descricao(descricaoLonga)
                .build();

        when(pedestreGateway.findIdsNotificaveisAppByCliente(1L)).thenReturn(List.of(100L, 100L, 200L));
        when(deviceTokenGateway.findAtivosByPedestre(100L)).thenReturn(List.of(
                DeviceToken.builder().fcmToken("ExponentPushToken[abc123]").build(),
                DeviceToken.builder().fcmToken("fcm-valid-token-1").build()
        ));
        when(deviceTokenGateway.findAtivosByPedestre(200L)).thenReturn(List.of(
                DeviceToken.builder().fcmToken("fcm-expired-token-2").build()
        ));
        when(pushNotificationClient.send(eq("fcm-valid-token-1"), anyString(), anyString(), anyMap()))
                .thenReturn(PushSendResult.ok("msg-1"));
        when(pushNotificationClient.send(eq("fcm-expired-token-2"), anyString(), anyString(), anyMap()))
                .thenReturn(PushSendResult.failure("UNREGISTERED", true));

        useCase.notificarAviso(aviso, true);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, String>> dataCaptor = ArgumentCaptor.forClass(Map.class);
        ArgumentCaptor<String> bodyCaptor = ArgumentCaptor.forClass(String.class);

        verify(pushNotificationClient, times(1)).send(
                eq("fcm-valid-token-1"),
                eq("Manutenção programada"),
                bodyCaptor.capture(),
                dataCaptor.capture()
        );
        verify(pushNotificationClient, times(1)).send(
                eq("fcm-expired-token-2"),
                eq("Manutenção programada"),
                anyString(),
                anyMap()
        );
        verify(pushNotificationClient, never()).send(eq("ExponentPushToken[abc123]"), any(), any(), any());
        verify(deviceTokenGateway, times(1)).invalidarPorFcmToken("fcm-expired-token-2");
        verify(deviceTokenGateway, never()).invalidarPorFcmToken("fcm-valid-token-1");

        String bodyEnviado = bodyCaptor.getValue();
        assertEquals(180, bodyEnviado.length());
        assertTrue(bodyEnviado.endsWith("..."));

        Map<String, String> payload = dataCaptor.getValue();
        assertEquals("aviso", payload.get("type"));
        assertEquals("/avisos", payload.get("screen"));
        assertEquals("42", payload.get("id"));
        assertEquals("Manutenção programada", payload.get("title"));
        assertEquals(bodyEnviado, payload.get("body"));
    }

    @Test
    @DisplayName("notificarAviso deve usar fallback na descrição quando vazia e não propagar exceções")
    void deveUsarFallbackENaoPropagarExcecao() {
        AvisoApp aviso = AvisoApp.builder()
                .id(7L)
                .cliente(Cliente.builder().id(1L).build())
                .titulo("Comunicado")
                .descricao("   ")
                .build();

        when(pedestreGateway.findIdsNotificaveisAppByCliente(1L)).thenThrow(new RuntimeException("Erro inesperado"));

        assertDoesNotThrow(() -> useCase.notificarAviso(aviso, true));
    }
}

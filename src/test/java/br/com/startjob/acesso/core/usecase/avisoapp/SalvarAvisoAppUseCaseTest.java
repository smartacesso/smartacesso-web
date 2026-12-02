package br.com.startjob.acesso.core.usecase.avisoapp;

import br.com.startjob.acesso.core.domain.avisoapp.AvisoApp;
import br.com.startjob.acesso.core.domain.cliente.Cliente;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.AvisoAppGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import br.com.startjob.acesso.core.usecase.notificacao.AppPushNotificationUseCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SalvarAvisoAppUseCaseTest {

    private static final byte[] JPEG_BYTES = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00};
    private static final byte[] PNG_BYTES = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A};

    @Mock
    private AvisoAppGateway avisoAppGateway;

    @Mock
    private UsuarioGateway usuarioGateway;

    @Mock
    private WebPermissaoUseCase webPermissaoUseCase;

    @Mock
    private AppPushNotificationUseCase appPushNotificationUseCase;

    @InjectMocks
    private SalvarAvisoAppUseCase useCase;

    private Usuario usuarioLogado(Long clienteId) {
        return Usuario.builder()
                .id(10L)
                .nome("Gerente")
                .cliente(Cliente.builder().id(clienteId).nome("Condomínio A").build())
                .build();
    }

    private void mockUsuarioComPermissaoEditar(Usuario usuario) {
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuario));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuario))
                .thenReturn(Set.of(WebPermissao.AVISO_APP_VER.getCodigo(), WebPermissao.AVISO_APP_EDITAR.getCodigo()));
    }

    @Test
    @DisplayName("Deve criar novo aviso com imagem PNG, preencher dataPublicacao padrão e disparar push")
    void deveCriarNovoAvisoComSucesso() {
        Usuario user = usuarioLogado(1L);
        mockUsuarioComPermissaoEditar(user);

        AvisoApp entrada = AvisoApp.builder()
                .titulo("  Assembleia Geral  ")
                .descricao("  Compareça às 19h no salão de festas.  ")
                .imagem(PNG_BYTES)
                .build();

        when(avisoAppGateway.save(any(AvisoApp.class))).thenAnswer(inv -> {
            AvisoApp a = inv.getArgument(0);
            a.setId(100L);
            return a;
        });

        AvisoApp salvo = useCase.execute(entrada, false);

        assertNotNull(salvo);
        assertEquals(100L, salvo.getId());
        assertEquals("Assembleia Geral", salvo.getTitulo());
        assertEquals("Compareça às 19h no salão de festas.", salvo.getDescricao());
        assertNotNull(salvo.getDataPublicacao());
        assertEquals(1L, salvo.getCliente().getId());
        assertEquals(false, salvo.getRemovido());
        assertArrayEquals(PNG_BYTES, salvo.getImagem());
        assertEquals("image/png", salvo.detectarImagemContentType());

        verify(appPushNotificationUseCase, times(1)).notificarAviso(salvo, true);
    }

    @Test
    @DisplayName("Deve editar aviso preservando imagem existente quando nenhuma nova imagem for enviada e removerImagem=false")
    void deveEditarPreservandoImagemExistente() {
        Usuario user = usuarioLogado(1L);
        mockUsuarioComPermissaoEditar(user);

        LocalDateTime dataOriginal = LocalDateTime.of(2026, 11, 10, 8, 30);
        AvisoApp existente = AvisoApp.builder()
                .id(55L)
                .cliente(user.getCliente())
                .titulo("Antigo")
                .descricao("Desc antiga")
                .dataPublicacao(dataOriginal)
                .imagem(JPEG_BYTES)
                .removido(false)
                .build();

        when(avisoAppGateway.findById(55L)).thenReturn(Optional.of(existente));
        when(avisoAppGateway.save(any(AvisoApp.class))).thenAnswer(inv -> inv.getArgument(0));

        AvisoApp entrada = AvisoApp.builder()
                .id(55L)
                .titulo("Novo título")
                .descricao("   ")
                .build();

        AvisoApp salvo = useCase.execute(entrada, false);

        assertEquals("Novo título", salvo.getTitulo());
        assertNull(salvo.getDescricao());
        assertEquals(dataOriginal, salvo.getDataPublicacao());
        assertArrayEquals(JPEG_BYTES, salvo.getImagem());
        verify(appPushNotificationUseCase, times(1)).notificarAviso(salvo, false);
    }

    @Test
    @DisplayName("Deve remover imagem na edição quando removerImagem=true")
    void deveRemoverImagemNaEdicao() {
        Usuario user = usuarioLogado(1L);
        mockUsuarioComPermissaoEditar(user);

        AvisoApp existente = AvisoApp.builder()
                .id(55L)
                .cliente(user.getCliente())
                .titulo("Antigo")
                .dataPublicacao(LocalDateTime.of(2026, 11, 10, 8, 30))
                .imagem(JPEG_BYTES)
                .removido(false)
                .build();

        when(avisoAppGateway.findById(55L)).thenReturn(Optional.of(existente));
        when(avisoAppGateway.save(any(AvisoApp.class))).thenAnswer(inv -> inv.getArgument(0));

        AvisoApp entrada = AvisoApp.builder()
                .id(55L)
                .titulo("Sem imagem agora")
                .dataPublicacao(LocalDateTime.of(2026, 11, 11, 9, 0))
                .build();

        AvisoApp salvo = useCase.execute(entrada, true);

        assertNull(salvo.getImagem());
        assertFalse(salvo.possuiImagem());
    }

    @Test
    @DisplayName("Deve lançar BusinessException quando usuário não possui permissão AVISO_APP_EDITAR")
    void deveFalharSemPermissao() {
        Usuario user = usuarioLogado(1L);
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(user));
        when(webPermissaoUseCase.resolverPermissoesWeb(user))
                .thenReturn(Set.of(WebPermissao.AVISO_APP_VER.getCodigo()));

        AvisoApp entrada = AvisoApp.builder().titulo("Teste").build();

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute(entrada));
        assertEquals("Você não possui permissão para salvar avisos do app.", ex.getMessage());
        verifyNoInteractions(avisoAppGateway, appPushNotificationUseCase);
    }

    @Test
    @DisplayName("Deve lançar BusinessException quando imagem ultrapassar 3 MB")
    void deveFalharQuandoImagemMaiorQue3Mb() {
        Usuario user = usuarioLogado(1L);
        mockUsuarioComPermissaoEditar(user);

        byte[] grande = new byte[SalvarAvisoAppUseCase.MAX_IMAGEM_BYTES + 1];
        grande[0] = (byte) 0xFF;
        grande[1] = (byte) 0xD8;

        AvisoApp entrada = AvisoApp.builder()
                .titulo("Aviso")
                .imagem(grande)
                .build();

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute(entrada));
        assertEquals("A imagem deve ter no máximo 3 MB.", ex.getMessage());
        verifyNoInteractions(avisoAppGateway);
    }

    @Test
    @DisplayName("Deve lançar BusinessException quando imagem não for JPG nem PNG")
    void deveFalharQuandoImagemFormatoInvalido() {
        Usuario user = usuarioLogado(1L);
        mockUsuarioComPermissaoEditar(user);

        AvisoApp entrada = AvisoApp.builder()
                .titulo("Aviso")
                .imagem("nao-eh-imagem".getBytes())
                .build();

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute(entrada));
        assertEquals("Formato de imagem inválido. Utilize apenas JPG ou PNG.", ex.getMessage());
        verifyNoInteractions(avisoAppGateway);
    }

    @Test
    @DisplayName("Deve lançar BusinessException ao editar aviso de outro cliente")
    void deveFalharAoEditarAvisoDeOutroCliente() {
        Usuario user = usuarioLogado(1L);
        mockUsuarioComPermissaoEditar(user);

        AvisoApp existenteOutroCliente = AvisoApp.builder()
                .id(77L)
                .cliente(Cliente.builder().id(2L).build())
                .titulo("Outro")
                .removido(false)
                .build();

        when(avisoAppGateway.findById(77L)).thenReturn(Optional.of(existenteOutroCliente));

        AvisoApp entrada = AvisoApp.builder().id(77L).titulo("Tentativa").build();

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute(entrada));
        assertEquals("O aviso não pertence ao seu cliente.", ex.getMessage());
        verify(avisoAppGateway, never()).save(any());
    }
}

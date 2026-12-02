package br.com.startjob.acesso.core.usecase.avisoapp;

import br.com.startjob.acesso.core.domain.avisoapp.AvisoApp;
import br.com.startjob.acesso.core.domain.cliente.Cliente;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.AvisoAppGateway;
import br.com.startjob.acesso.core.gateway.UsuarioGateway;
import br.com.startjob.acesso.core.usecase.login.WebPermissaoUseCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ExcluirAvisoAppUseCaseTest {

    @Mock
    private AvisoAppGateway avisoAppGateway;

    @Mock
    private UsuarioGateway usuarioGateway;

    @Mock
    private WebPermissaoUseCase webPermissaoUseCase;

    @InjectMocks
    private ExcluirAvisoAppUseCase useCase;

    private Usuario usuarioLogado(Long clienteId) {
        return Usuario.builder()
                .id(10L)
                .cliente(Cliente.builder().id(clienteId).build())
                .build();
    }

    @Test
    @DisplayName("Deve realizar exclusão lógica marcando removido=true e dataRemovido")
    void deveExcluirAvisoComSucesso() {
        Usuario user = usuarioLogado(1L);
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(user));
        when(webPermissaoUseCase.resolverPermissoesWeb(user))
                .thenReturn(Set.of(WebPermissao.AVISO_APP_EDITAR.getCodigo()));

        AvisoApp existente = AvisoApp.builder()
                .id(15L)
                .cliente(user.getCliente())
                .titulo("Aviso antigo")
                .removido(false)
                .build();
        when(avisoAppGateway.findById(15L)).thenReturn(Optional.of(existente));

        useCase.execute(15L);

        ArgumentCaptor<AvisoApp> captor = ArgumentCaptor.forClass(AvisoApp.class);
        verify(avisoAppGateway, times(1)).save(captor.capture());
        assertEquals(true, captor.getValue().getRemovido());
        assertNotNull(captor.getValue().getDataRemovido());
    }

    @Test
    @DisplayName("Deve falhar quando usuário não possui permissão AVISO_APP_EDITAR")
    void deveFalharSemPermissao() {
        Usuario user = usuarioLogado(1L);
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(user));
        when(webPermissaoUseCase.resolverPermissoesWeb(user))
                .thenReturn(Set.of(WebPermissao.AVISO_APP_VER.getCodigo()));

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute(15L));
        assertEquals("Você não possui permissão para excluir avisos do app.", ex.getMessage());
        verifyNoInteractions(avisoAppGateway);
    }

    @Test
    @DisplayName("Deve falhar quando aviso não pertence ao cliente do usuário logado")
    void deveFalharQuandoOutroCliente() {
        Usuario user = usuarioLogado(1L);
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(user));
        when(webPermissaoUseCase.resolverPermissoesWeb(user))
                .thenReturn(Set.of(WebPermissao.AVISO_APP_EDITAR.getCodigo()));

        AvisoApp existenteOutroCliente = AvisoApp.builder()
                .id(15L)
                .cliente(Cliente.builder().id(2L).build())
                .removido(false)
                .build();
        when(avisoAppGateway.findById(15L)).thenReturn(Optional.of(existenteOutroCliente));

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute(15L));
        assertEquals("O aviso não pertence ao seu cliente.", ex.getMessage());
        verify(avisoAppGateway, never()).save(any());
    }

    @Test
    @DisplayName("Deve falhar quando aviso não for encontrado")
    void deveFalharQuandoNaoEncontrado() {
        Usuario user = usuarioLogado(1L);
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(user));
        when(webPermissaoUseCase.resolverPermissoesWeb(user))
                .thenReturn(Set.of(WebPermissao.AVISO_APP_EDITAR.getCodigo()));
        when(avisoAppGateway.findById(999L)).thenReturn(Optional.empty());

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute(999L));
        assertEquals("Aviso não encontrado.", ex.getMessage());
        verify(avisoAppGateway, never()).save(any());
    }
}

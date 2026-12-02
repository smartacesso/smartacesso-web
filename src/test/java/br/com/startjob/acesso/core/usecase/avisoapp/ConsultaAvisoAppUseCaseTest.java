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
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ConsultaAvisoAppUseCaseTest {

    @Mock
    private AvisoAppGateway avisoAppGateway;

    @Mock
    private UsuarioGateway usuarioGateway;

    @Mock
    private WebPermissaoUseCase webPermissaoUseCase;

    @InjectMocks
    private ConsultaAvisoAppUseCase useCase;

    private Usuario usuarioLogado(Long clienteId) {
        return Usuario.builder()
                .id(10L)
                .cliente(Cliente.builder().id(clienteId).build())
                .build();
    }

    @Test
    @DisplayName("buscarPorId deve retornar aviso quando usuário possui AVISO_APP_VER e aviso pertence ao cliente")
    void deveBuscarPorIdComSucesso() {
        Usuario user = usuarioLogado(1L);
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(user));
        when(webPermissaoUseCase.resolverPermissoesWeb(user))
                .thenReturn(Set.of(WebPermissao.AVISO_APP_VER.getCodigo()));

        AvisoApp aviso = AvisoApp.builder()
                .id(10L)
                .cliente(user.getCliente())
                .titulo("Aviso")
                .removido(false)
                .build();
        when(avisoAppGateway.findById(10L)).thenReturn(Optional.of(aviso));

        AvisoApp result = useCase.buscarPorId(10L);

        assertEquals(10L, result.getId());
        assertEquals("Aviso", result.getTitulo());
    }

    @Test
    @DisplayName("buscarPorId deve falhar quando usuário não possui permissão de visualização nem edição")
    void deveFalharSemPermissao() {
        Usuario user = usuarioLogado(1L);
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(user));
        when(webPermissaoUseCase.resolverPermissoesWeb(user)).thenReturn(Set.of());

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.buscarPorId(10L));
        assertEquals("Você não possui permissão para consultar avisos do app.", ex.getMessage());
        verifyNoInteractions(avisoAppGateway);
    }

    @Test
    @DisplayName("buscarPorId deve falhar quando aviso pertence a outro cliente")
    void deveFalharQuandoOutroCliente() {
        Usuario user = usuarioLogado(1L);
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(user));
        when(webPermissaoUseCase.resolverPermissoesWeb(user))
                .thenReturn(Set.of(WebPermissao.AVISO_APP_EDITAR.getCodigo()));

        AvisoApp aviso = AvisoApp.builder()
                .id(10L)
                .cliente(Cliente.builder().id(99L).build())
                .removido(false)
                .build();
        when(avisoAppGateway.findById(10L)).thenReturn(Optional.of(aviso));

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.buscarPorId(10L));
        assertEquals("O aviso não pertence ao seu cliente.", ex.getMessage());
    }
}

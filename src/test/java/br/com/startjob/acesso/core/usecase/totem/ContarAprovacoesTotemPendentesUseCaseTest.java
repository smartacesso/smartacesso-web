package br.com.startjob.acesso.core.usecase.totem;

import br.com.startjob.acesso.core.domain.cliente.Cliente;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.CadastroExternoGateway;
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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ContarAprovacoesTotemPendentesUseCaseTest {

    @Mock
    private CadastroExternoGateway cadastroExternoGateway;

    @Mock
    private UsuarioGateway usuarioGateway;

    @Mock
    private WebPermissaoUseCase webPermissaoUseCase;

    @InjectMocks
    private ContarAprovacoesTotemPendentesUseCase useCase;

    @Test
    @DisplayName("Deve retornar a contagem de solicitações pendentes do cliente quando usuário possui APROVACAO_TOTEM_VER")
    void deveContarPendentesComSucesso() {
        Usuario usuario = criarUsuario(10L);
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuario));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuario)).thenReturn(Set.of(
                WebPermissao.APROVACAO_TOTEM_VER.getCodigo()
        ));
        when(cadastroExternoGateway.countTotemPendentesByCliente(10L)).thenReturn(5L);

        long resultado = useCase.execute();

        assertEquals(5L, resultado);
        verify(cadastroExternoGateway, times(1)).countTotemPendentesByCliente(10L);
    }

    @Test
    @DisplayName("Deve lançar BusinessException quando usuário não está logado")
    void deveLancarExcecaoQuandoUsuarioNaoLogado() {
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.empty());

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute());

        assertEquals("Usuário não está logado.", ex.getMessage());
        verifyNoInteractions(webPermissaoUseCase, cadastroExternoGateway);
    }

    @Test
    @DisplayName("Deve lançar BusinessException quando usuário logado não possui cliente associado")
    void deveLancarExcecaoQuandoUsuarioSemCliente() {
        Usuario usuarioSemCliente = Usuario.builder().id(1L).nome("Sem Cliente").build();
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuarioSemCliente));

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute());

        assertEquals("Usuário logado não possui cliente associado.", ex.getMessage());
        verifyNoInteractions(webPermissaoUseCase, cadastroExternoGateway);
    }

    @Test
    @DisplayName("Deve lançar BusinessException quando usuário logado possui cliente sem ID")
    void deveLancarExcecaoQuandoClienteSemId() {
        Usuario usuarioClienteSemId = Usuario.builder()
                .id(1L)
                .nome("Cliente Sem ID")
                .cliente(Cliente.builder().nome("Cliente Teste").build())
                .build();
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuarioClienteSemId));

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute());

        assertEquals("Usuário logado não possui cliente associado.", ex.getMessage());
        verifyNoInteractions(webPermissaoUseCase, cadastroExternoGateway);
    }

    @Test
    @DisplayName("Deve lançar BusinessException quando usuário não possui permissão APROVACAO_TOTEM_VER")
    void deveLancarExcecaoQuandoSemPermissaoAprovacaoTotemVer() {
        Usuario usuario = criarUsuario(10L);
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuario));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuario)).thenReturn(Set.of(
                WebPermissao.PEDESTRE_DADOS_SENSIVEIS_VER.getCodigo()
        ));

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute());

        assertEquals("Você não possui permissão para visualizar aprovações pendentes do totem.", ex.getMessage());
        verifyNoInteractions(cadastroExternoGateway);
    }

    private Usuario criarUsuario(Long idCliente) {
        return Usuario.builder()
                .id(1L)
                .nome("Gerente Totem")
                .cliente(Cliente.builder().id(idCliente).nome("Cliente Teste").build())
                .build();
    }
}

package br.com.startjob.acesso.core.usecase.totem;

import br.com.startjob.acesso.core.domain.cliente.Cliente;
import br.com.startjob.acesso.core.domain.empresa.Empresa;
import br.com.startjob.acesso.core.domain.pedestre.Pedestre;
import br.com.startjob.acesso.core.domain.totem.VerificacaoCpfTotem;
import br.com.startjob.acesso.core.domain.usuario.Usuario;
import br.com.startjob.acesso.core.enumeration.TipoPedestre;
import br.com.startjob.acesso.core.enumeration.WebPermissao;
import br.com.startjob.acesso.core.exception.BusinessException;
import br.com.startjob.acesso.core.gateway.PedestreGateway;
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
class VerificarCpfTotemUseCaseTest {

    @Mock
    private PedestreGateway pedestreGateway;

    @Mock
    private UsuarioGateway usuarioGateway;

    @Mock
    private WebPermissaoUseCase webPermissaoUseCase;

    @InjectMocks
    private VerificarCpfTotemUseCase useCase;

    @Test
    @DisplayName("Deve retornar dados de pré-preenchimento quando CPF pertence a visitante com empresaVisitadaRef")
    void deveRetornarVisitanteExistenteComEmpresaVisitadaRef() {
        Usuario usuario = criarUsuario(10L);
        Pedestre visitante = Pedestre.builder()
                .id(50L)
                .nome("Carlos Visitante")
                .cpf("12345678901")
                .tipo(TipoPedestre.VISITANTE)
                .empresaVisitadaRef(Empresa.builder().id(7L).nome("StartJob").build())
                .empresaVisitada("StartJob")
                .build();

        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuario));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuario))
                .thenReturn(Set.of(WebPermissao.TOTEM_AUTO_VER.getCodigo()));
        when(pedestreGateway.findByCpfAndCliente("12345678901", 10L)).thenReturn(Optional.of(visitante));

        VerificacaoCpfTotem resultado = useCase.execute("123.456.789-01");

        assertTrue(resultado.isExiste());
        assertTrue(resultado.isVisitante());
        assertEquals(50L, resultado.getIdPedestre());
        assertEquals("Carlos Visitante", resultado.getNome());
        assertEquals(7L, resultado.getIdEmpresa());
        assertEquals("StartJob", resultado.getEmpresaVisitada());
    }

    @Test
    @DisplayName("Deve resolver empresa legada vinculada em empresa quando visitante não tem empresaVisitadaRef")
    void deveResolverEmpresaLegadaParaVisitante() {
        Usuario usuario = criarUsuario(10L);
        Pedestre visitante = Pedestre.builder()
                .id(51L)
                .nome("Ana Visitante")
                .cpf("12345678901")
                .tipo(TipoPedestre.VISITANTE)
                .empresa(Empresa.builder().id(8L).nome("Empresa Legada").build())
                .build();

        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuario));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuario))
                .thenReturn(Set.of(WebPermissao.TOTEM_AUTO_VER.getCodigo()));
        when(pedestreGateway.findByCpfAndCliente("12345678901", 10L)).thenReturn(Optional.of(visitante));

        VerificacaoCpfTotem resultado = useCase.execute("12345678901");

        assertTrue(resultado.isExiste());
        assertTrue(resultado.isVisitante());
        assertEquals(8L, resultado.getIdEmpresa());
        assertEquals("Empresa Legada", resultado.getEmpresaVisitada());
    }

    @Test
    @DisplayName("Deve sinalizar existe=true e visitante=false quando CPF pertence a colaborador")
    void deveSinalizarColaboradorComoNaoVisitante() {
        Usuario usuario = criarUsuario(10L);
        Pedestre colaborador = Pedestre.builder()
                .id(60L)
                .nome("João Colaborador")
                .cpf("12345678901")
                .tipo(TipoPedestre.PEDESTRE)
                .build();

        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuario));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuario))
                .thenReturn(Set.of(WebPermissao.TOTEM_AUTO_VER.getCodigo()));
        when(pedestreGateway.findByCpfAndCliente("12345678901", 10L)).thenReturn(Optional.of(colaborador));

        VerificacaoCpfTotem resultado = useCase.execute("123.456.789-01");

        assertTrue(resultado.isExiste());
        assertFalse(resultado.isVisitante());
        assertNull(resultado.getNome());
        assertNull(resultado.getIdEmpresa());
    }

    @Test
    @DisplayName("Deve retornar existe=false quando CPF não existe no cliente")
    void deveRetornarNaoEncontradoQuandoCpfInexistente() {
        Usuario usuario = criarUsuario(10L);
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuario));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuario))
                .thenReturn(Set.of(WebPermissao.TOTEM_AUTO_VER.getCodigo()));
        when(pedestreGateway.findByCpfAndCliente("12345678901", 10L)).thenReturn(Optional.empty());

        VerificacaoCpfTotem resultado = useCase.execute("12345678901");

        assertFalse(resultado.isExiste());
        assertFalse(resultado.isVisitante());
    }

    @Test
    @DisplayName("Deve lançar BusinessException quando CPF tem menos de 11 dígitos")
    void deveLancarExcecaoQuandoCpfInvalido() {
        Usuario usuario = criarUsuario(10L);
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuario));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuario))
                .thenReturn(Set.of(WebPermissao.TOTEM_AUTO_VER.getCodigo()));

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute("123.456"));
        assertEquals("Informe um CPF válido.", ex.getMessage());
        verifyNoInteractions(pedestreGateway);
    }

    @Test
    @DisplayName("Deve lançar BusinessException quando usuário não possui permissão TOTEM_AUTO_VER")
    void deveLancarExcecaoQuandoSemPermissao() {
        Usuario usuario = criarUsuario(10L);
        when(usuarioGateway.findLoggedUser()).thenReturn(Optional.of(usuario));
        when(webPermissaoUseCase.resolverPermissoesWeb(usuario)).thenReturn(Set.of());

        BusinessException ex = assertThrows(BusinessException.class, () -> useCase.execute("12345678901"));
        assertEquals("Você não possui permissão para acessar o totem de visitantes.", ex.getMessage());
        verifyNoInteractions(pedestreGateway);
    }

    private Usuario criarUsuario(Long idCliente) {
        return Usuario.builder()
                .id(1L)
                .nome("Operador Totem")
                .cliente(Cliente.builder().id(idCliente).nome("Cliente Teste").build())
                .build();
    }
}

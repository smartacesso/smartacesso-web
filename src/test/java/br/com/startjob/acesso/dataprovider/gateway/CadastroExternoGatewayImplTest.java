package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.cadastroexterno.CadastroExterno;
import br.com.startjob.acesso.core.domain.cliente.Cliente;
import br.com.startjob.acesso.core.domain.empresa.Empresa;
import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoCadastroExterno;
import br.com.startjob.acesso.dataprovider.entity.CadastroExternoEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.entity.EmpresaEntity;
import br.com.startjob.acesso.dataprovider.mapper.CadastroExternoMapper;
import br.com.startjob.acesso.dataprovider.repository.CadastroExternoRepository;
import br.com.startjob.acesso.dataprovider.repository.ClienteRepository;
import br.com.startjob.acesso.dataprovider.repository.EmpresaRepository;
import br.com.startjob.acesso.dataprovider.repository.PedestreRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CadastroExternoGatewayImplTest {

    @Mock
    private CadastroExternoRepository cadastroExternoRepository;

    @Mock
    private ClienteRepository clienteRepository;

    @Mock
    private EmpresaRepository empresaRepository;

    @Mock
    private PedestreRepository pedestreRepository;

    @Mock
    private CadastroExternoMapper cadastroExternoMapper;

    @InjectMocks
    private CadastroExternoGatewayImpl gateway;

    @Test
    @DisplayName("save deve persistir novo CadastroExterno associando referências de cliente e empresa")
    void deveSalvarNovoCadastroExterno() {
        Cliente cliente = Cliente.builder().id(1L).nome("Cliente 1").build();
        Empresa empresa = Empresa.builder().id(5L).nome("Empresa 5").build();

        CadastroExterno domain = CadastroExterno.builder()
                .cliente(cliente)
                .empresa(empresa)
                .tipo(TipoCadastroExterno.TOTEM_VISITANTE)
                .statusCadastroExterno(StatusCadastroExterno.AGUARDANDO_APROVACAO)
                .cpfVisitante("12345678901")
                .nomeVisitante("Maria Visitante")
                .token(999999L)
                .build();

        CadastroExternoEntity entity = new CadastroExternoEntity();
        ClienteEntity cliRef = new ClienteEntity();
        cliRef.setId(1L);
        EmpresaEntity empRef = new EmpresaEntity();
        empRef.setId(5L);

        when(cadastroExternoMapper.toEntity(eq(domain), any())).thenReturn(entity);
        when(clienteRepository.getReferenceById(1L)).thenReturn(cliRef);
        when(empresaRepository.getReferenceById(5L)).thenReturn(empRef);
        when(cadastroExternoRepository.save(entity)).thenReturn(entity);
        when(cadastroExternoMapper.toDomain(eq(entity), any())).thenReturn(
                CadastroExterno.builder().id(42L).cpfVisitante("12345678901").build()
        );

        CadastroExterno salvo = gateway.save(domain);

        assertNotNull(salvo);
        assertEquals(42L, salvo.getId());
        assertSame(cliRef, entity.getCliente());
        assertSame(empRef, entity.getEmpresa());
        assertEquals(Boolean.FALSE, entity.getRemovido());
        assertEquals("Empresa 5", salvo.getEmpresa().getNome());
        verify(cadastroExternoRepository).save(entity);
    }

    @Test
    @DisplayName("countTotemPendentesByCliente deve delegar para repositório com tipo TOTEM_VISITANTE e status AGUARDANDO_APROVACAO")
    void deveContarPendentesTotem() {
        when(cadastroExternoRepository.countByClienteAndTipoAndStatus(
                1L, TipoCadastroExterno.TOTEM_VISITANTE, StatusCadastroExterno.AGUARDANDO_APROVACAO
        )).thenReturn(3L);

        long total = gateway.countTotemPendentesByCliente(1L);

        assertEquals(3L, total);
    }

    @Test
    @DisplayName("findById deve buscar via findByIdComplete e mapear para domínio")
    void deveBuscarPorId() {
        CadastroExternoEntity entity = new CadastroExternoEntity();
        entity.setId(42L);
        when(cadastroExternoRepository.findByIdComplete(42L)).thenReturn(Optional.of(entity));
        when(cadastroExternoMapper.toDomain(eq(entity), any()))
                .thenReturn(CadastroExterno.builder().id(42L).build());

        Optional<CadastroExterno> resultado = gateway.findById(42L);

        assertTrue(resultado.isPresent());
        assertEquals(42L, resultado.get().getId());
    }

    @Test
    @DisplayName("findTotemPendentesByCliente deve aplicar ordenação padrão dataCriacao DESC, id DESC quando pageable não tiver sort")
    void deveListarTotemPendentesComOrdenacaoPadrao() {
        CadastroExternoEntity entity = new CadastroExternoEntity();
        entity.setId(77L);
        Pageable pageableSemSort = PageRequest.of(0, 10);

        when(cadastroExternoRepository.findByClienteAndTipoAndStatus(
                eq(1L),
                eq(TipoCadastroExterno.TOTEM_VISITANTE),
                eq(StatusCadastroExterno.AGUARDANDO_APROVACAO),
                any(Pageable.class)
        )).thenReturn(new PageImpl<>(List.of(entity), pageableSemSort, 1));
        when(cadastroExternoMapper.toDomain(eq(entity), any()))
                .thenReturn(CadastroExterno.builder().id(77L).nomeVisitante("Maria").build());

        Page<CadastroExterno> resultado = gateway.findTotemPendentesByCliente(1L, pageableSemSort);

        assertEquals(1, resultado.getTotalElements());
        assertEquals(77L, resultado.getContent().get(0).getId());

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(cadastroExternoRepository).findByClienteAndTipoAndStatus(
                eq(1L),
                eq(TipoCadastroExterno.TOTEM_VISITANTE),
                eq(StatusCadastroExterno.AGUARDANDO_APROVACAO),
                captor.capture()
        );
        Pageable usado = captor.getValue();
        assertEquals(0, usado.getPageNumber());
        assertEquals(10, usado.getPageSize());
        assertEquals(Sort.by(Sort.Order.desc("dataCriacao"), Sort.Order.desc("id")), usado.getSort());
    }

    @Test
    @DisplayName("findTotemPendentesByCliente deve preservar ordenação explícita informada no pageable")
    void deveListarTotemPendentesPreservandoSortExplicito() {
        Pageable pageableOrdenado = PageRequest.of(1, 5, Sort.by(Sort.Order.asc("nomeVisitante")));

        when(cadastroExternoRepository.findByClienteAndTipoAndStatus(
                eq(2L),
                eq(TipoCadastroExterno.TOTEM_VISITANTE),
                eq(StatusCadastroExterno.AGUARDANDO_APROVACAO),
                eq(pageableOrdenado)
        )).thenReturn(Page.empty(pageableOrdenado));

        Page<CadastroExterno> resultado = gateway.findTotemPendentesByCliente(2L, pageableOrdenado);

        assertTrue(resultado.isEmpty());
        verify(cadastroExternoRepository).findByClienteAndTipoAndStatus(
                2L,
                TipoCadastroExterno.TOTEM_VISITANTE,
                StatusCadastroExterno.AGUARDANDO_APROVACAO,
                pageableOrdenado
        );
    }

    @Test
    @DisplayName("findTotemByIdAndCliente deve delegar para repositório com tipo TOTEM_VISITANTE e mapear para domínio")
    void deveBuscarTotemPorIdECliente() {
        CadastroExternoEntity entity = new CadastroExternoEntity();
        entity.setId(88L);

        when(cadastroExternoRepository.findByIdAndClienteAndTipo(88L, 1L, TipoCadastroExterno.TOTEM_VISITANTE))
                .thenReturn(Optional.of(entity));
        when(cadastroExternoMapper.toDomain(eq(entity), any()))
                .thenReturn(CadastroExterno.builder().id(88L).nomeVisitante("Carlos Totem").build());

        Optional<CadastroExterno> resultado = gateway.findTotemByIdAndCliente(88L, 1L);

        assertTrue(resultado.isPresent());
        assertEquals(88L, resultado.get().getId());
        assertEquals("Carlos Totem", resultado.get().getNomeVisitante());
        verify(cadastroExternoRepository).findByIdAndClienteAndTipo(88L, 1L, TipoCadastroExterno.TOTEM_VISITANTE);
    }

    @Test
    @DisplayName("findTotemPendenteByClienteAndToken deve delegar para repositório e retornar o primeiro registro mapeado")
    void deveBuscarTotemPendentePorClienteETokenRetornandoPrimeiro() {
        CadastroExternoEntity primeiro = new CadastroExternoEntity();
        primeiro.setId(91L);
        CadastroExternoEntity segundo = new CadastroExternoEntity();
        segundo.setId(92L);

        when(cadastroExternoRepository.findByClienteAndTipoAndTokenAndStatus(
                1L,
                TipoCadastroExterno.TOTEM_VISITANTE,
                999888777L,
                StatusCadastroExterno.AGUARDANDO_APROVACAO
        )).thenReturn(List.of(primeiro, segundo));
        when(cadastroExternoMapper.toDomain(same(primeiro), any()))
                .thenReturn(CadastroExterno.builder().id(91L).nomeVisitante("Primeiro Totem").build());

        Optional<CadastroExterno> resultado = gateway.findTotemPendenteByClienteAndToken(1L, 999888777L);

        assertTrue(resultado.isPresent());
        assertEquals(91L, resultado.get().getId());
        assertEquals("Primeiro Totem", resultado.get().getNomeVisitante());
        verify(cadastroExternoRepository).findByClienteAndTipoAndTokenAndStatus(
                1L,
                TipoCadastroExterno.TOTEM_VISITANTE,
                999888777L,
                StatusCadastroExterno.AGUARDANDO_APROVACAO
        );
        verify(cadastroExternoMapper, times(1)).toDomain(same(primeiro), any());
        verify(cadastroExternoMapper, never()).toDomain(same(segundo), any());
    }

    @Test
    @DisplayName("findTotemPendenteByClienteAndToken deve retornar Optional.empty quando repositório não encontrar registros")
    void deveRetornarEmptyQuandoNaoEncontrarTotemPendentePorToken() {
        when(cadastroExternoRepository.findByClienteAndTipoAndTokenAndStatus(
                1L,
                TipoCadastroExterno.TOTEM_VISITANTE,
                111222333L,
                StatusCadastroExterno.AGUARDANDO_APROVACAO
        )).thenReturn(List.of());

        Optional<CadastroExterno> resultado = gateway.findTotemPendenteByClienteAndToken(1L, 111222333L);

        assertTrue(resultado.isEmpty());
        verifyNoInteractions(cadastroExternoMapper);
    }
}

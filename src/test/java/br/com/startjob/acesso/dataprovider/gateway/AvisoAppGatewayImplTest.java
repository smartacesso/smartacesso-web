package br.com.startjob.acesso.dataprovider.gateway;

import br.com.startjob.acesso.core.domain.avisoapp.AvisoApp;
import br.com.startjob.acesso.core.domain.avisoapp.AvisoAppResumo;
import br.com.startjob.acesso.core.domain.cliente.Cliente;
import br.com.startjob.acesso.dataprovider.entity.AvisoAppEntity;
import br.com.startjob.acesso.dataprovider.entity.ClienteEntity;
import br.com.startjob.acesso.dataprovider.mapper.AvisoAppMapper;
import br.com.startjob.acesso.dataprovider.repository.AvisoAppRepository;
import br.com.startjob.acesso.dataprovider.repository.ClienteRepository;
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

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AvisoAppGatewayImplTest {

    @Mock
    private AvisoAppRepository avisoAppRepository;

    @Mock
    private ClienteRepository clienteRepository;

    @Mock
    private AvisoAppMapper avisoAppMapper;

    @InjectMocks
    private AvisoAppGatewayImpl gateway;

    @Test
    @DisplayName("buscarAvisos deve aplicar ordenação padrão dataPublicacao DESC, id DESC quando pageable não estiver ordenado")
    void deveBuscarAvisosComOrdenacaoPadrao() {
        AvisoAppResumo resumo = AvisoAppResumo.builder().id(10L).titulo("Aviso").possuiImagem(true).build();
        Page<AvisoAppResumo> page = new PageImpl<>(List.of(resumo));

        when(avisoAppRepository.buscarAvisos(eq(1L), eq("manutenção"), any(Pageable.class))).thenReturn(page);

        Page<AvisoAppResumo> result = gateway.buscarAvisos(1L, "manutenção", PageRequest.of(0, 10));

        assertEquals(1, result.getTotalElements());
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(avisoAppRepository).buscarAvisos(eq(1L), eq("manutenção"), pageableCaptor.capture());

        Sort sort = pageableCaptor.getValue().getSort();
        assertEquals(Sort.Direction.DESC, sort.getOrderFor("dataPublicacao").getDirection());
        assertEquals(Sort.Direction.DESC, sort.getOrderFor("id").getDirection());
    }

    @Test
    @DisplayName("findById deve delegar para findByIdComplete e mapear para domínio")
    void deveBuscarPorId() {
        AvisoAppEntity entity = new AvisoAppEntity();
        entity.setId(5L);
        entity.setTitulo("Comunicado");

        AvisoApp domain = AvisoApp.builder().id(5L).titulo("Comunicado").build();

        when(avisoAppRepository.findByIdComplete(5L)).thenReturn(Optional.of(entity));
        when(avisoAppMapper.toDomain(eq(entity), any())).thenReturn(domain);

        Optional<AvisoApp> result = gateway.findById(5L);

        assertTrue(result.isPresent());
        assertEquals(5L, result.get().getId());
    }

    @Test
    @DisplayName("save deve criar nova entidade associando referência do cliente")
    void deveSalvarNovoAviso() {
        byte[] img = new byte[]{(byte) 0xFF, (byte) 0xD8};
        AvisoApp input = AvisoApp.builder()
                .cliente(Cliente.builder().id(1L).build())
                .titulo("Novo")
                .descricao("Desc")
                .dataPublicacao(LocalDateTime.of(2026, 12, 1, 10, 0))
                .imagem(img)
                .build();

        AvisoAppEntity mapped = new AvisoAppEntity();
        mapped.setTitulo("Novo");
        ClienteEntity clienteRef = new ClienteEntity();
        clienteRef.setId(1L);

        AvisoAppEntity saved = new AvisoAppEntity();
        saved.setId(99L);
        saved.setTitulo("Novo");

        AvisoApp expected = AvisoApp.builder().id(99L).titulo("Novo").imagem(img).build();

        when(avisoAppMapper.toEntity(eq(input), any())).thenReturn(mapped);
        when(clienteRepository.getReferenceById(1L)).thenReturn(clienteRef);
        when(avisoAppRepository.save(mapped)).thenReturn(saved);
        when(avisoAppMapper.toDomain(eq(saved), any())).thenReturn(expected);

        AvisoApp result = gateway.save(input);

        assertEquals(99L, result.getId());
        assertSame(clienteRef, mapped.getCliente());
        assertEquals(false, mapped.getRemovido());
        verify(avisoAppRepository, never()).findByIdComplete(any());
    }

    @Test
    @DisplayName("save deve atualizar entidade gerenciada existente preservando atualização do LOB")
    void deveAtualizarAvisoExistente() {
        byte[] novaImg = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47};
        LocalDateTime novaData = LocalDateTime.of(2026, 12, 2, 14, 0);

        AvisoApp input = AvisoApp.builder()
                .id(50L)
                .titulo("Atualizado")
                .descricao("Nova desc")
                .dataPublicacao(novaData)
                .imagem(novaImg)
                .removido(false)
                .build();

        AvisoAppEntity existing = new AvisoAppEntity();
        existing.setId(50L);
        existing.setTitulo("Antigo");

        AvisoApp expected = AvisoApp.builder().id(50L).titulo("Atualizado").imagem(novaImg).build();

        when(avisoAppRepository.findByIdComplete(50L)).thenReturn(Optional.of(existing));
        when(avisoAppRepository.save(existing)).thenReturn(existing);
        when(avisoAppMapper.toDomain(eq(existing), any())).thenReturn(expected);

        AvisoApp result = gateway.save(input);

        assertEquals(50L, result.getId());
        assertEquals("Atualizado", existing.getTitulo());
        assertEquals("Nova desc", existing.getDescricao());
        assertEquals(novaData, existing.getDataPublicacao());
        assertArrayEquals(novaImg, existing.getImagem());
    }
}

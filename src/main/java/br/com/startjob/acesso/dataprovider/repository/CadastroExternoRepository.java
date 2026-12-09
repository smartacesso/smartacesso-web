package br.com.startjob.acesso.dataprovider.repository;

import br.com.startjob.acesso.core.enumeration.StatusCadastroExterno;
import br.com.startjob.acesso.core.enumeration.TipoCadastroExterno;
import br.com.startjob.acesso.dataprovider.entity.CadastroExternoEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CadastroExternoRepository extends JpaRepository<CadastroExternoEntity, Long> {

    @Query("""
            select c from CadastroExternoEntity c
            left join fetch c.cliente
            left join fetch c.empresa
            left join fetch c.pedestre
            left join fetch c.pedestreGerador
            where c.id = :id
            """)
    Optional<CadastroExternoEntity> findByIdComplete(@Param("id") Long id);

    @Query("""
            select count(c.id) from CadastroExternoEntity c
            where c.cliente.id = :idCliente
              and c.tipo = :tipo
              and c.statusCadastroExterno = :status
              and (c.removido = false or c.removido is null)
            """)
    long countByClienteAndTipoAndStatus(
            @Param("idCliente") Long idCliente,
            @Param("tipo") TipoCadastroExterno tipo,
            @Param("status") StatusCadastroExterno status
    );

    @Query(value = """
            select c from CadastroExternoEntity c
            left join fetch c.cliente
            left join fetch c.empresa
            left join fetch c.pedestre
            where c.cliente.id = :idCliente
              and c.tipo = :tipo
              and c.statusCadastroExterno = :status
              and (c.removido = false or c.removido is null)
            """,
            countQuery = """
            select count(c.id) from CadastroExternoEntity c
            where c.cliente.id = :idCliente
              and c.tipo = :tipo
              and c.statusCadastroExterno = :status
              and (c.removido = false or c.removido is null)
            """)
    Page<CadastroExternoEntity> findByClienteAndTipoAndStatus(
            @Param("idCliente") Long idCliente,
            @Param("tipo") TipoCadastroExterno tipo,
            @Param("status") StatusCadastroExterno status,
            Pageable pageable
    );

    @Query("""
            select c from CadastroExternoEntity c
            left join fetch c.cliente
            left join fetch c.empresa
            left join fetch c.pedestre
            where c.id = :id
              and c.cliente.id = :idCliente
              and c.tipo = :tipo
              and (c.removido = false or c.removido is null)
            """)
    Optional<CadastroExternoEntity> findByIdAndClienteAndTipo(
            @Param("id") Long id,
            @Param("idCliente") Long idCliente,
            @Param("tipo") TipoCadastroExterno tipo
    );

    @Query("""
            select c from CadastroExternoEntity c
            left join fetch c.cliente
            left join fetch c.empresa
            left join fetch c.pedestre
            where c.cliente.id = :idCliente
              and c.tipo = :tipo
              and c.token = :token
              and c.statusCadastroExterno = :status
              and (c.removido = false or c.removido is null)
            order by c.id asc
            """)
    List<CadastroExternoEntity> findByClienteAndTipoAndTokenAndStatus(
            @Param("idCliente") Long idCliente,
            @Param("tipo") TipoCadastroExterno tipo,
            @Param("token") Long token,
            @Param("status") StatusCadastroExterno status
    );

    /** Cadastros internos (completo ou simplificado) que falharam, como o CadastroErroService do legado. */
    @Query("""
            select c from CadastroExternoEntity c
            left join fetch c.pedestre
            left join fetch c.empresa
            where c.cliente.id = :idCliente
              and c.statusCadastroExterno = :status
              and c.tipo in :tipos
              and (c.removido = false or c.removido is null)
            order by c.dataCriacao desc, c.id desc
            """)
    List<CadastroExternoEntity> findErrosInternos(@Param("idCliente") Long idCliente,
                                                  @Param("status") StatusCadastroExterno status,
                                                  @Param("tipos") List<TipoCadastroExterno> tipos);

    @Query("""
            select distinct c.cliente.id from CadastroExternoEntity c
            where c.statusCadastroExterno = :status
              and c.tipo in :tipos
              and c.pedestre is not null
              and (c.removido = false or c.removido is null)
            """)
    List<Long> findClientesComErrosInternos(@Param("status") StatusCadastroExterno status,
                                            @Param("tipos") List<TipoCadastroExterno> tipos);
}

package br.com.startjob.acesso.dataprovider.repository;

import br.com.startjob.acesso.core.domain.avisoapp.AvisoAppResumo;
import br.com.startjob.acesso.dataprovider.entity.AvisoAppEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface AvisoAppRepository extends JpaRepository<AvisoAppEntity, Long> {

    @Query("""
            SELECT a FROM AvisoAppEntity a
            LEFT JOIN FETCH a.cliente
            WHERE a.id = :id
              AND (a.removido = false OR a.removido IS NULL)
            """)
    Optional<AvisoAppEntity> findByIdComplete(@Param("id") Long id);

    @Query(value = """
            SELECT new br.com.startjob.acesso.core.domain.avisoapp.AvisoAppResumo(
                a.id,
                a.titulo,
                a.descricao,
                a.dataPublicacao,
                CASE WHEN a.imagem IS NOT NULL THEN true ELSE false END,
                a.dataCriacao,
                a.dataAlteracao
            )
            FROM AvisoAppEntity a
            WHERE a.cliente.id = :idCliente
              AND (a.removido = false OR a.removido IS NULL)
              AND (:busca IS NULL
                   OR LOWER(a.titulo) LIKE LOWER(CONCAT('%', :busca, '%'))
                   OR LOWER(a.descricao) LIKE LOWER(CONCAT('%', :busca, '%')))
            """,
            countQuery = """
            SELECT COUNT(a)
            FROM AvisoAppEntity a
            WHERE a.cliente.id = :idCliente
              AND (a.removido = false OR a.removido IS NULL)
              AND (:busca IS NULL
                   OR LOWER(a.titulo) LIKE LOWER(CONCAT('%', :busca, '%'))
                   OR LOWER(a.descricao) LIKE LOWER(CONCAT('%', :busca, '%')))
            """)
    Page<AvisoAppResumo> buscarAvisos(
            @Param("idCliente") Long idCliente,
            @Param("busca") String busca,
            Pageable pageable
    );
}

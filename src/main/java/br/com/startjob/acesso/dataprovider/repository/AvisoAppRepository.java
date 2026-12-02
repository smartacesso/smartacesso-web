package br.com.startjob.acesso.dataprovider.repository;

import br.com.startjob.acesso.dataprovider.entity.AvisoAppEntity;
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
}

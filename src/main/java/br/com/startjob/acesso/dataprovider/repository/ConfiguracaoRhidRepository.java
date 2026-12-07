package br.com.startjob.acesso.dataprovider.repository;

import br.com.startjob.acesso.dataprovider.entity.ConfiguracaoRhidEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ConfiguracaoRhidRepository extends JpaRepository<ConfiguracaoRhidEntity, Long> {

    @Query("""
            SELECT c FROM ConfiguracaoRhidEntity c
            WHERE c.cliente.id = :idCliente
              AND (c.removido = false OR c.removido IS NULL)
            ORDER BY c.id
            """)
    List<ConfiguracaoRhidEntity> doCliente(@Param("idCliente") Long idCliente);

    @Query("""
            SELECT c FROM ConfiguracaoRhidEntity c
            WHERE c.id = :id AND c.cliente.id = :idCliente
            """)
    Optional<ConfiguracaoRhidEntity> doCliente(@Param("idCliente") Long idCliente, @Param("id") Long id);
}

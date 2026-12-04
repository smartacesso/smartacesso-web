package br.com.startjob.acesso.dataprovider.repository;

import br.com.startjob.acesso.dataprovider.entity.PedestreRegraEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface PedestreRegraRepository extends JpaRepository<PedestreRegraEntity, Long> {

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update PedestreRegraEntity pr
            set pr.removido = true,
                pr.dataRemovido = :agora,
                pr.dataAlteracao = :agora,
                pr.versao = coalesce(pr.versao, 0) + 1
            where pr.pedestre.id in :idsPedestres
              and (pr.removido = false or pr.removido is null)
            """)
    int desativarRegrasAtivasPorPedestres(
            @Param("idsPedestres") List<Long> idsPedestres,
            @Param("agora") LocalDateTime agora
    );
}

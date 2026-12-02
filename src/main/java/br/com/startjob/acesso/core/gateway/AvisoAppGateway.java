package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.avisoapp.AvisoApp;
import br.com.startjob.acesso.core.domain.avisoapp.AvisoAppResumo;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Optional;

public interface AvisoAppGateway {

    Page<AvisoAppResumo> buscarAvisos(Long idCliente, String busca, Pageable pageable);

    Optional<AvisoApp> findById(Long id);

    AvisoApp save(AvisoApp avisoApp);
}

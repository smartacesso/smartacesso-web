package br.com.startjob.acesso.core.gateway;

import br.com.startjob.acesso.core.domain.avisoapp.AvisoApp;

import java.util.Optional;

public interface AvisoAppGateway {

    Optional<AvisoApp> findById(Long id);

    AvisoApp save(AvisoApp avisoApp);
}

package org.example.architecture;

import com.meridian.server.architecture.controllerfixture.mapper.MeridianMapper;
import org.example.mapper.ThirdPartyMapper;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ControllerWithMapperDependencies {
    private final MeridianMapper meridianMapper;
    private final ThirdPartyMapper thirdPartyMapper;

    public ControllerWithMapperDependencies(
            MeridianMapper meridianMapper,
            ThirdPartyMapper thirdPartyMapper
    ) {
        this.meridianMapper = meridianMapper;
        this.thirdPartyMapper = thirdPartyMapper;
    }
}

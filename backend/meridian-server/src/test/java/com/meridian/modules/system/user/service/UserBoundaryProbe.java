package com.meridian.modules.system.user.service;

import com.meridian.modules.system.profile.aspect.ProfileInternalComponent;
import com.meridian.modules.system.profile.mapper.ProfileProbeMapper;
import com.meridian.modules.system.profile.model.ProfilePublicModel;
import com.meridian.modules.system.profile.service.ProfileApiService;

public class UserBoundaryProbe {
    private final ProfileApiService apiService;
    private final ProfilePublicModel publicModel;
    private final ProfileInternalComponent internalComponent;
    private final ProfileProbeMapper probeMapper;

    public UserBoundaryProbe(
            ProfileApiService apiService,
            ProfilePublicModel publicModel,
            ProfileInternalComponent internalComponent,
            ProfileProbeMapper probeMapper
    ) {
        this.apiService = apiService;
        this.publicModel = publicModel;
        this.internalComponent = internalComponent;
        this.probeMapper = probeMapper;
    }

    public void useDependencies() {
        apiService.invoke();
        publicModel.value();
        internalComponent.touch();
        probeMapper.revoke();
    }
}

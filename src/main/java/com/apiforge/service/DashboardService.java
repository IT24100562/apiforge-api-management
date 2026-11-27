package com.apiforge.service;

import com.apiforge.dto.DashboardResponse;
import com.apiforge.repository.ApiRepository;
import com.apiforge.repository.ApiUserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class DashboardService {

    private final ApiRepository apiRepository;
    private final ApiUserRepository userRepository;
    private final ApiRequestLogService requestLogService;

    public DashboardService(ApiRepository apiRepository,
                            ApiUserRepository userRepository,
                            ApiRequestLogService requestLogService) {
        this.apiRepository = apiRepository;
        this.userRepository = userRepository;
        this.requestLogService = requestLogService;
    }

    @Transactional(readOnly = true)
    public DashboardResponse getSummary() {
        LocalDateTime generatedAt = LocalDateTime.now();
        LocalDateTime since = generatedAt.minusHours(24);
        return new DashboardResponse(
                apiRepository.count(),
                apiRepository.countByStatusIgnoreCase("ACTIVE"),
                userRepository.count(),
                userRepository.countByEnabledTrue(),
                requestLogService.countSince(since),
                requestLogService.countFailuresSince(since),
                generatedAt);
    }
}

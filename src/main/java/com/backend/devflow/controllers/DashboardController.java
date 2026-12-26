package com.backend.devflow.controllers;

import com.backend.devflow.dtos.DashboardDto;
import com.backend.devflow.interfaces.IDashboardController;
import com.backend.devflow.services.DashboardService;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
public class DashboardController extends BaseController implements IDashboardController {
    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @Override
    public DashboardDto getDashboard(UUID workspaceId) {
        UserDetails currentUser = getCurrentUser();
        return dashboardService.getDashboard(workspaceId, currentUser);
    }
}

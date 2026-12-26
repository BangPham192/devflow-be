package com.backend.devflow.interfaces;

import com.backend.devflow.dtos.DashboardDto;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}")
public interface IDashboardController {
    @GetMapping("/dashboard")
    DashboardDto getDashboard(@PathVariable("workspaceId") UUID workspaceId);

}

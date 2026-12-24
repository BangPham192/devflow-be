package com.backend.devflow;

import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Getter
@Component
public class ConfigReader {

    @Value("${app.frontend.url}")
    private String frontendUrl;

    @Value("${app.invitation.log-link}")
    private boolean logInvitationLink;
}

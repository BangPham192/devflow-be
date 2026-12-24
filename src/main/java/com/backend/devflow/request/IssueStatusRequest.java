package com.backend.devflow.request;

import com.backend.devflow.models.IssueStatus;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class IssueStatusRequest {
    @NotNull
    private IssueStatus status;
}

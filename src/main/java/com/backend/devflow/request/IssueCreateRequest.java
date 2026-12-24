package com.backend.devflow.request;

import com.backend.devflow.models.IssuePriority;
import com.backend.devflow.models.IssueType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class IssueCreateRequest {
    @NotBlank
    @Size(max = 255)
    private String title;

    @Size(max = 10000)
    private String description;

    @NotNull
    private IssueType type;

    @NotNull
    private IssuePriority priority;
}

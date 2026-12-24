package com.backend.devflow.request;

import com.backend.devflow.models.IssuePriority;
import com.backend.devflow.models.IssueType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Partial update: a null field is left unchanged. */
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class IssueUpdateRequest {
    /** The version the caller edited; a stale one is rejected with 409. */
    @NotNull
    private Long version;

    @Size(max = 255)
    @Pattern(regexp = ".*\\S.*", message = "Title must not be blank")
    private String title;

    @Size(max = 10000)
    private String description;

    private IssueType type;

    private IssuePriority priority;
}

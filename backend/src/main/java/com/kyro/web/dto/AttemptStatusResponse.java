package com.kyro.web.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class AttemptStatusResponse {
    private String status;

    @JsonProperty("deadline_at")
    private String deadlineAt;

    @JsonProperty("server_time")
    private String serverTime;
}

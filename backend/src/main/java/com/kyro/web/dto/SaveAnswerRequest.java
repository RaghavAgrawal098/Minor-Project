package com.kyro.web.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SaveAnswerRequest {

    @JsonProperty("question_id")
    @JsonAlias({"questionId"})
    private Object questionId;

    @JsonProperty("option_id")
    @JsonAlias({"optionId"})
    private Object optionId;

    public Long getParsedQuestionId() { return questionId == null ? null : Long.valueOf(questionId.toString()); }
    public Long getParsedOptionId() { return optionId == null ? null : Long.valueOf(optionId.toString()); }
}

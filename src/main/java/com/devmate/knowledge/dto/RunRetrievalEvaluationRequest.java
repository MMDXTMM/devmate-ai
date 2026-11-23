package com.devmate.knowledge.dto;

import com.devmate.knowledge.retrieval.RetrievalMode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import io.swagger.v3.oas.annotations.media.Schema;

public record RunRetrievalEvaluationRequest(
        @NotBlank(message = "评测集版本不能为空")
        @Size(max = 64, message = "评测集版本不能超过64个字符")
        String datasetVersion,
        RetrievalMode retrievalMode,
        @Schema(description = "每题检索上下文预算；省略时使用服务器默认值", minimum = "100", maximum = "12000")
        @Min(value = 100, message = "Token预算不能小于100")
        @Max(value = 12000, message = "Token预算不能超过12000")
        Integer tokenBudget
) {
}

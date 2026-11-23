package com.devmate.knowledge.controller;

import com.devmate.common.api.ApiResponse;
import com.devmate.common.api.PageResponse;
import com.devmate.knowledge.dto.RetrievalEvaluationRunSummaryResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import com.devmate.knowledge.dto.CreateRetrievalEvaluationCaseRequest;
import com.devmate.knowledge.dto.RetrievalEvaluationCaseResponse;
import com.devmate.knowledge.dto.RetrievalEvaluationRunResponse;
import com.devmate.knowledge.dto.RunRetrievalEvaluationRequest;
import com.devmate.knowledge.service.RetrievalEvaluationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/projects/{projectId}/retrieval")
@Validated
@Tag(name = "检索评测", description = "管理固定检索样本并计算 Recall、Precision、HitRate 和 MRR")
public class RetrievalEvaluationController {

    private final RetrievalEvaluationService evaluationService;

    public RetrievalEvaluationController(RetrievalEvaluationService evaluationService) {
        this.evaluationService = evaluationService;
    }

    @PostMapping("/evaluation-cases")
    @Operation(summary = "创建检索评测用例")
    public ApiResponse<RetrievalEvaluationCaseResponse> createCase(
            @Positive(message = "项目ID必须大于0") @PathVariable Long projectId,
            @Valid @RequestBody CreateRetrievalEvaluationCaseRequest request
    ) {
        return ApiResponse.success(evaluationService.createCase(projectId, request));
    }

    @GetMapping("/evaluation-cases")
    @Operation(summary = "查询指定版本的检索评测用例")
    public ApiResponse<List<RetrievalEvaluationCaseResponse>> listCases(
            @Positive(message = "项目ID必须大于0") @PathVariable Long projectId,
            @NotBlank(message = "评测集版本不能为空")
            @Size(max = 64, message = "评测集版本不能超过64个字符")
            @RequestParam String datasetVersion
    ) {
        return ApiResponse.success(evaluationService.listCases(projectId, datasetVersion));
    }

    @PostMapping("/evaluation-runs")
    @Operation(summary = "执行检索评测", description = "固定当前源码版本和每题预算，保存逐题排名及环境快照；不生成问答。向量模式未就绪返回400，不以降级结果冒充成功。")
    public ApiResponse<RetrievalEvaluationRunResponse> run(
            @Positive(message = "项目ID必须大于0") @PathVariable Long projectId,
            @Valid @RequestBody RunRetrievalEvaluationRequest request
    ) {
        return ApiResponse.success(evaluationService.run(
                projectId,
                request.datasetVersion(),
                request.retrievalMode(),
                request.tokenBudget()
        ));
    }

    @GetMapping("/evaluation-runs")
    @Operation(summary = "分页查询检索评测历史", description = "按创建时间和ID倒序，仅返回摘要；不执行检索或调用模型。")
    public ApiResponse<PageResponse<RetrievalEvaluationRunSummaryResponse>> history(
            @Positive(message = "项目ID必须大于0") @PathVariable Long projectId,
            @NotBlank(message = "评测集版本不能为空") @Size(max = 64) @RequestParam String datasetVersion,
            @Min(1) @RequestParam(defaultValue = "1") int page,
            @Min(1) @Max(50) @RequestParam(defaultValue = "10") int size
    ) {
        return ApiResponse.success(evaluationService.history(projectId, datasetVersion, page, size));
    }

    @GetMapping("/evaluation-runs/{runId}")
    @Operation(summary = "读取指定检索评测快照", description = "先检查项目权限，再读取该项目下的历史；不根据当前题集重算。缺失或跨项目记录返回404。")
    public ApiResponse<RetrievalEvaluationRunResponse> detail(
            @Positive(message = "项目ID必须大于0") @PathVariable Long projectId,
            @Positive(message = "运行ID必须大于0") @PathVariable Long runId
    ) {
        return ApiResponse.success(evaluationService.detail(projectId, runId));
    }

    @GetMapping("/evaluation-runs/latest")
    @Operation(summary = "查询最近一次检索评测结果")
    public ApiResponse<RetrievalEvaluationRunResponse> latest(
            @Positive(message = "项目ID必须大于0") @PathVariable Long projectId,
            @NotBlank(message = "评测集版本不能为空")
            @Size(max = 64, message = "评测集版本不能超过64个字符")
            @RequestParam String datasetVersion
    ) {
        return ApiResponse.success(evaluationService.latest(projectId, datasetVersion));
    }
}

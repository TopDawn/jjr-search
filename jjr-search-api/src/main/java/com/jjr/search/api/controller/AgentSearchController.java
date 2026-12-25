package com.jjr.search.api.controller;

import com.jjr.search.api.service.AgentSearchService;
import com.jjr.search.common.enums.BusinessType;
import com.jjr.search.common.model.dto.AgentSearchRequest;
import com.jjr.search.common.model.vo.AgentSearchResponse;
import com.jjr.search.common.model.vo.AgentVO;
import com.jjr.search.common.model.vo.ApiResult;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/agent")
public class AgentSearchController {

    @Autowired
    private AgentSearchService agentSearchService;

    /** 经纪人组合检索 */
    @PostMapping("/search")
    public ApiResult<AgentSearchResponse> search(@Valid @RequestBody AgentSearchRequest request) {
        return ApiResult.success(agentSearchService.search(request));
    }

    /** 经纪人详情 */
    @GetMapping("/{agentId}")
    public ApiResult<AgentVO> getById(@PathVariable String agentId) {
        return ApiResult.success(agentSearchService.getById(agentId));
    }

    /** 按区域聚合经纪人数量 */
    @GetMapping("/aggregate/area")
    public ApiResult<Map<String, Long>> aggregateByArea(
            @RequestParam(required = false) List<BusinessType> businessTypes) {
        return ApiResult.success(agentSearchService.aggregateByArea(businessTypes));
    }
}

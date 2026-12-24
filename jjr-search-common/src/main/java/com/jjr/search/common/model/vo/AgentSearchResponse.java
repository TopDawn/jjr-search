package com.jjr.search.common.model.vo;

import lombok.Data;

import java.util.List;

@Data
public class AgentSearchResponse {
    private Long total;
    private Integer pageNum;
    private Integer pageSize;
    private List<AgentVO> list;
}

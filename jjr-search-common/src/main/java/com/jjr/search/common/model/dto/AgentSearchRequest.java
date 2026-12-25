package com.jjr.search.common.model.dto;

import com.jjr.search.common.enums.BusinessType;
import com.jjr.search.common.enums.SortField;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import java.util.List;

/**
 * 经纪人检索请求 DTO。
 * 关键词/板块/楼盘走文本检索（match），业务类型走精确过滤（terms），
 * 指标门槛走范围过滤（range），排序走白名单字段。
 */
public class AgentSearchRequest {

    /** 关键词：模糊匹配 name / name.pinyin / store_name / area_list / house_project_list */
    private String keyword;

    /** 板块/区域模糊 */
    private String areaKeyword;

    /** 楼盘名称模糊 */
    private String projectKeyword;

    /** 业务类型多选 */
    private List<BusinessType> businessTypes;

    @Min(0)
    private Integer minDealCount;

    @Min(0)
    private Integer minLookCount;

    @Min(0)
    @Max(5)
    private Float minScore;

    @Min(0)
    private Integer minWorkYears;

    /** 排序字段，null 走默认 deal_count desc */
    private SortField sortField;

    /** 是否升序，默认 false（降序） */
    private Boolean asc = false;

    @Min(1)
    private Integer pageNum = 1;

    @Min(1)
    @Max(50)
    private Integer pageSize = 20;

    /** 是否需要高亮，默认 true */
    private Boolean highlight = true;

    public String getKeyword() { return keyword; }
    public void setKeyword(String keyword) { this.keyword = keyword; }

    public String getAreaKeyword() { return areaKeyword; }
    public void setAreaKeyword(String areaKeyword) { this.areaKeyword = areaKeyword; }

    public String getProjectKeyword() { return projectKeyword; }
    public void setProjectKeyword(String projectKeyword) { this.projectKeyword = projectKeyword; }

    public List<BusinessType> getBusinessTypes() { return businessTypes; }
    public void setBusinessTypes(List<BusinessType> businessTypes) { this.businessTypes = businessTypes; }

    public Integer getMinDealCount() { return minDealCount; }
    public void setMinDealCount(Integer minDealCount) { this.minDealCount = minDealCount; }

    public Integer getMinLookCount() { return minLookCount; }
    public void setMinLookCount(Integer minLookCount) { this.minLookCount = minLookCount; }

    public Float getMinScore() { return minScore; }
    public void setMinScore(Float minScore) { this.minScore = minScore; }

    public Integer getMinWorkYears() { return minWorkYears; }
    public void setMinWorkYears(Integer minWorkYears) { this.minWorkYears = minWorkYears; }

    public SortField getSortField() { return sortField; }
    public void setSortField(SortField sortField) { this.sortField = sortField; }

    public Boolean getAsc() { return asc; }
    public void setAsc(Boolean asc) { this.asc = asc; }

    public Integer getPageNum() { return pageNum; }
    public void setPageNum(Integer pageNum) { this.pageNum = pageNum; }

    public Integer getPageSize() { return pageSize; }
    public void setPageSize(Integer pageSize) { this.pageSize = pageSize; }

    public Boolean getHighlight() { return highlight; }
    public void setHighlight(Boolean highlight) { this.highlight = highlight; }
}

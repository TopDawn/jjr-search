package com.jjr.search.common.es;

/**
 * agent_index 字段常量集中管理，避免 magic string。
 * 索引对外通过 alias {@link #ALIAS} 访问，物理索引可带版本后缀热切换。
 */
public final class AgentIndexConstants {

    private AgentIndexConstants() {}

    /** 对外别名，检索/写入都走这个 alias */
    public static final String ALIAS = "agent_index";

    public static final String F_AGENT_ID    = "agent_id";
    public static final String F_NAME        = "name";
    public static final String F_PHONE       = "phone";
    public static final String F_STORE       = "store_name";
    public static final String F_AREA        = "area_list";
    public static final String F_PROJECT     = "house_project_list";
    public static final String F_LOOK30D     = "look_count_30d";
    public static final String F_TRANSFER    = "transfer_call_count";
    public static final String F_DEAL        = "deal_count";
    public static final String F_BIZ_TYPE    = "business_type";
    public static final String F_SCORE       = "score";
    public static final String F_WORK_YEARS  = "work_years";
    public static final String F_TAG         = "tag_list";
    public static final String F_UPDATE_TIME = "update_time";
}

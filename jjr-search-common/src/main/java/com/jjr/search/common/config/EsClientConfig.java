package com.jjr.search.common.config;

import org.apache.http.HttpHost;
import org.elasticsearch.client.RestClient;
import org.elasticsearch.client.RestHighLevelClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Arrays;

/**
 * ES High Level REST Client 配置（对应 ES 7.6.2）。
 * dump 与 api 各自部署，可用不同 application.yml 覆写超时/hosts。
 *
 * 标注：该客户端在 7.17+ 标记废弃、8.x 移除，但 7.6.2 仍是推荐方案，
 * 不要提前换用新的 Java Client API（与 7.6.2 不兼容）。
 */
@Configuration
public class EsClientConfig {

    @Value("${es.hosts:127.0.0.1:9200}")
    private String hosts;

    @Value("${es.connect-timeout-ms:3000}")
    private int connectTimeoutMs;

    @Value("${es.socket-timeout-ms:15000}")
    private int socketTimeoutMs;

    @Bean(destroyMethod = "close")
    public RestHighLevelClient restHighLevelClient() {
        HttpHost[] httpHosts = Arrays.stream(hosts.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(h -> h.split(":"))
                .map(arr -> new HttpHost(arr[0], Integer.parseInt(arr[1]), "http"))
                .toArray(HttpHost[]::new);
        return new RestHighLevelClient(
                RestClient.builder(httpHosts)
                        .setRequestConfigCallback(b -> b
                                .setConnectTimeout(connectTimeoutMs)
                                .setSocketTimeout(socketTimeoutMs))
        );
    }
}

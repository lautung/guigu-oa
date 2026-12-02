package com.lautung.lingshu.oa.support;

import com.lautung.lingshu.oa.process.approval.FlowableApprovalEngine;
import com.lautung.lingshu.oa.process.approval.TestApprovalEngine;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 合同测试共用的引擎探针（#301）：把 {@link TestApprovalEngine} 放在真实适配器前面，
 * 让写路径的引擎读次数与次序可断言。只加探针，不改变任何生产行为。
 *
 * <p>用 {@code @Import(TestApprovalEngineConfig.class)} 引入，与同包的
 * {@code ContractFixtures}、{@code InMemoryRedisTemplate} 一样是可被多个合同测试
 * 共享的独立夹具（区别于测试类内部内嵌的 {@code static @TestConfiguration}）。
 */
@TestConfiguration
public class TestApprovalEngineConfig {

    @Bean
    @Primary
    public TestApprovalEngine testApprovalEngine(
            FlowableApprovalEngine delegate, JdbcTemplate jdbcTemplate) {
        return new TestApprovalEngine(delegate, jdbcTemplate);
    }
}

package com.lautung.lingshu.oa.support;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.connection.RedisClusterConnection;
import org.springframework.data.redis.connection.RedisConnection;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.connection.RedisSentinelConnection;
import org.springframework.data.redis.core.RedisTemplate;

/**
 * 为 {@code test} profile 提供内存 {@link RedisConnectionFactory}，使 {@code SaTokenDaoForRedisTemplate}
 * 与测试上下文中注入的 {@link InMemoryRedisTemplate} 共享同一份内存存储，无需外部 Redis。
 */
@Configuration
@Profile("test")
public class TestSaTokenRedisConfig {

    @Bean
    @Primary
    public RedisConnectionFactory inMemoryRedisConnectionFactory(
            ObjectProvider<RedisTemplate<String, String>> redisTemplates
    ) {
        return new LazyInMemoryRedisConnectionFactory(redisTemplates);
    }

    private static final class LazyInMemoryRedisConnectionFactory implements RedisConnectionFactory {

        private final ObjectProvider<RedisTemplate<String, String>> redisTemplates;
        private volatile InMemoryRedisTemplate resolved;

        private LazyInMemoryRedisConnectionFactory(ObjectProvider<RedisTemplate<String, String>> redisTemplates) {
            this.redisTemplates = redisTemplates;
        }

        private InMemoryRedisTemplate delegate() {
            InMemoryRedisTemplate current = resolved;
            if (current != null) {
                return current;
            }
            synchronized (this) {
                if (resolved != null) {
                    return resolved;
                }
                for (RedisTemplate<String, String> candidate : redisTemplates) {
                    if (candidate instanceof InMemoryRedisTemplate inMemory) {
                        resolved = inMemory;
                        return resolved;
                    }
                }
                resolved = new InMemoryRedisTemplate();
                return resolved;
            }
        }

        @Override
        public RedisConnection getConnection() {
            return delegate().newConnectionProxy();
        }

        @Override
        public RedisClusterConnection getClusterConnection() {
            throw new UnsupportedOperationException("Cluster not supported");
        }

        @Override
        public boolean getConvertPipelineAndTxResults() {
            return false;
        }

        @Override
        public RedisSentinelConnection getSentinelConnection() {
            throw new UnsupportedOperationException("Sentinel not supported");
        }

        @Override
        public DataAccessException translateExceptionIfPossible(RuntimeException ex) {
            return null;
        }
    }
}

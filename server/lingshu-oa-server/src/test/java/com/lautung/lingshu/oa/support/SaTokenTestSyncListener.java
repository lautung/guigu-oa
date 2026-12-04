package com.lautung.lingshu.oa.support;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.config.SaTokenConfig;
import cn.dev33.satoken.context.SaTokenContext;
import cn.dev33.satoken.dao.SaTokenDao;
import cn.dev33.satoken.listener.SaTokenEventCenter;
import cn.dev33.satoken.listener.SaTokenListener;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.test.context.TestContext;
import org.springframework.test.context.support.AbstractTestExecutionListener;

import java.util.ArrayList;
import java.util.Collection;

/**
 * 多上下文 {@code @SpringBootTest} 复用同一个 JVM 时，Sa-Token 的 {@link SaManager} 与
 * {@link SaTokenEventCenter} 为静态全局状态；每次切换到已缓存或新建的测试上下文前将其重新对齐
 * 到当前上下文的 bean，避免前序测试上下文（如 {@code PermissionCacheAfterCommitFailureTest}）
 * 的失效 Redis 配置串入后续测试。
 */
public class SaTokenTestSyncListener extends AbstractTestExecutionListener {

    @Override
    public int getOrder() {
        return LOWEST_PRECEDENCE;
    }

    @Override
    public void beforeTestClass(TestContext testContext) {
        syncIfSpringBootTest(testContext);
    }

    @Override
    public void beforeTestMethod(TestContext testContext) {
        syncIfSpringBootTest(testContext);
    }

    private void syncIfSpringBootTest(TestContext testContext) {
        if (!AnnotatedElementUtils.hasAnnotation(testContext.getTestClass(), SpringBootTest.class)) {
            return;
        }
        ApplicationContext ctx = testContext.getApplicationContext();
        if (ctx.getBeanNamesForType(SaTokenDao.class).length > 0) {
            SaManager.setSaTokenDao(ctx.getBean(SaTokenDao.class));
        }
        if (ctx.getBeanNamesForType(SaTokenConfig.class).length > 0) {
            SaManager.setConfig(ctx.getBean(SaTokenConfig.class));
        }
        if (ctx.getBeanNamesForType(SaTokenContext.class).length > 0) {
            SaManager.setSaTokenContext(ctx.getBean(SaTokenContext.class));
        }
        Collection<SaTokenListener> listeners = ctx.getBeansOfType(SaTokenListener.class).values();
        SaTokenEventCenter.setListenerList(new ArrayList<>(listeners));
    }
}

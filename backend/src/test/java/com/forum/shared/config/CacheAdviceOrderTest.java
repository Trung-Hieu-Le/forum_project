package com.forum.shared.config;

import com.forum.support.IntegrationTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.interceptor.BeanFactoryCacheOperationSourceAdvisor;
import org.springframework.transaction.interceptor.BeanFactoryTransactionAttributeSourceAdvisor;

import static org.assertj.core.api.Assertions.assertThat;

/** {@code @CacheEvict} must run after the transaction commits, so the cache advice has to be the outer one. */
class CacheAdviceOrderTest extends IntegrationTestBase {

    @Autowired BeanFactoryCacheOperationSourceAdvisor cacheAdvisor;
    @Autowired BeanFactoryTransactionAttributeSourceAdvisor transactionAdvisor;

    @Test
    void cacheAdviceWrapsTransactionAdvice() {
        assertThat(cacheAdvisor.getOrder()).isLessThan(transactionAdvisor.getOrder());
    }
}

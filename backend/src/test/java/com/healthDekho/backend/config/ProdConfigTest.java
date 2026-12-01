package com.healthDekho.backend.config;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;

import java.io.IOException;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

/** Guards for the shared production database: these settings must never drift. */
class ProdConfigTest {

    private static Properties load(String name) throws IOException {
        return PropertiesLoaderUtils.loadProperties(new ClassPathResource(name));
    }

    @Test
    void schemaScriptsNeverRunOutsideDev() throws IOException {
        assertThat(load("application.properties").getProperty("spring.sql.init.mode")).isEqualTo("never");
        assertThat(load("application-prod.properties").getProperty("spring.sql.init.mode")).isEqualTo("never");
        assertThat(load("application-dev.properties").getProperty("spring.sql.init.mode")).isEqualTo("always");
    }

    @Test
    void prodReadsDatabaseCredentialsFromSecretsManager() throws IOException {
        Properties prod = load("application-prod.properties");
        assertThat(prod.getProperty("spring.config.import")).isEqualTo("aws-secretsmanager:${SECRET_NAME}");
        assertThat(prod.getProperty("spring.cloud.aws.secretsmanager.enabled")).isEqualTo("true");
        assertThat(load("application.properties").getProperty("spring.cloud.aws.secretsmanager.enabled")).isEqualTo("false");
    }

    @Test
    void noAwsKeysAreConfigured() throws IOException {
        Properties base = load("application.properties");
        // empty defaults mean the AWS default credential chain, i.e. the instance role on Beanstalk
        assertThat(base.getProperty("spring.ai.bedrock.aws.access-key")).isEqualTo("${AWS_ACCESS_KEY_ID:}");
        assertThat(base.getProperty("spring.ai.bedrock.aws.secret-key")).isEqualTo("${AWS_SECRET_ACCESS_KEY:}");
    }
}

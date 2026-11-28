package boets.be.nbts;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.mongodb.autoconfigure.MongoProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class MongoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(MongoTestConfiguration.class)
            .withPropertyValues(
                    "spring.config.location=" + NbtsApplication.class.getProtectionDomain().getCodeSource()
                            .getLocation().toExternalForm() + "application.yaml",
                    "MONGO_USERNAME=testuser",
                    "MONGO_PASSWORD=testpassword");

    @Test
    void configuresLocalMongoConnection() {
        contextRunner.run(context -> {
            MongoProperties properties = context.getBean(MongoProperties.class);
            assertThat(properties.getHost()).isEqualTo("localhost");
            assertThat(properties.getPort()).isEqualTo(27017);
            assertThat(properties.getDatabase()).isEqualTo("nbts");
            assertThat(properties.getAuthenticationDatabase()).isEqualTo("admin");
            assertThat(properties.getUsername()).isEqualTo("testuser");
            assertThat(properties.getPassword()).isEqualTo("testpassword".toCharArray());
        });
    }

    @Test
    void allowsContainerHostToOverrideLocalHost() {
        contextRunner.withPropertyValues("spring.mongodb.host=mongo")
                .run(context -> assertThat(context.getBean(MongoProperties.class).getHost()).isEqualTo("mongo"));
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableConfigurationProperties(MongoProperties.class)
    static class MongoTestConfiguration {
    }
}

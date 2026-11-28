package boets.be.nbts;

import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.data.mongodb.autoconfigure.DataMongoAutoConfiguration;
import org.springframework.boot.mongodb.autoconfigure.MongoAutoConfiguration;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
class MongoConnectionIntegrationTest {

    @Container
    static final GenericContainer<?> mongo = new GenericContainer<>(DockerImageName.parse("mongo:8.0"))
            .withEnv("MONGO_INITDB_ROOT_USERNAME", "testuser")
            .withEnv("MONGO_INITDB_ROOT_PASSWORD", "testpassword")
            .withExposedPorts(27017);

    @Test
    void authenticatesAndReadsAndWritesToConfiguredDatabase() {
        new ApplicationContextRunner()
                .withInitializer(new ConfigDataApplicationContextInitializer())
                .withConfiguration(AutoConfigurations.of(MongoAutoConfiguration.class, DataMongoAutoConfiguration.class))
                .withPropertyValues(
                        "spring.config.location=" + NbtsApplication.class.getProtectionDomain().getCodeSource()
                                .getLocation().toExternalForm() + "application.yaml",
                        "spring.mongodb.host=" + mongo.getHost(),
                        "spring.mongodb.port=" + mongo.getMappedPort(27017),
                        "MONGO_USERNAME=testuser",
                        "MONGO_PASSWORD=testpassword")
                .run(context -> {
                    MongoTemplate template = context.getBean(MongoTemplate.class);
                    assertThat(template.getDb().getName()).isEqualTo("nbts");
                    template.insert(new Document("value", 42), "connection_test");
                    Document document = template.findOne(new Query(), Document.class, "connection_test");
                    assertThat(document).isNotNull();
                    assertThat(document.getInteger("value")).isEqualTo(42);
                });
    }
}

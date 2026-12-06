package boets.be.nbts;

import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * One MongoDB container per test JVM, shared by all integration tests that need MongoDB.
 * Tests must not depend on an empty database: give each test class its own database
 * (see {@link #uriForDatabase(String)}) or clean up the collections it uses.
 */
public class SharedMongoContainer extends MongoDBContainer {

    private static final DockerImageName IMAGE_NAME = DockerImageName.parse("mongo:8.0");

    private static volatile SharedMongoContainer sharedMongoContainer;

    private SharedMongoContainer(DockerImageName dockerImageName) {
        super(dockerImageName);
        this.withReuse(false);
    }

    public static SharedMongoContainer getInstance() {
        SharedMongoContainer container = sharedMongoContainer;
        if (container == null) {
            synchronized (SharedMongoContainer.class) {
                container = sharedMongoContainer;
                if (container == null) {
                    container = new SharedMongoContainer(IMAGE_NAME);
                    container.start();
                    sharedMongoContainer = container;
                }
            }
        }
        return container;
    }

    /**
     * Connection string to the shared container for the given database, for {@code spring.mongodb.uri}.
     */
    public static String uriForDatabase(String database) {
        return getInstance().getReplicaSetUrl(database);
    }
}

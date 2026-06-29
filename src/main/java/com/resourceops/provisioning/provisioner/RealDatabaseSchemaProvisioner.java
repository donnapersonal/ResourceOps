package com.resourceops.provisioning.provisioner;

import com.resourceops.common.enums.ResourceType;
import com.resourceops.resource.entity.ResourceInstance;
import com.resourceops.resource.entity.ResourceRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

@Component
@ConditionalOnProperty(prefix = "resourceops.provisioning", name = "mode", havingValue = "real")
public class RealDatabaseSchemaProvisioner implements ResourceProvisioner {

    private final DataSource dataSource;
    private final String adminJdbcUrl;
    private final String adminUsername;
    private final String adminPassword;

    public RealDatabaseSchemaProvisioner(
            DataSource dataSource,
            @Value("${resourceops.provisioning.database.admin-jdbc-url:}") String adminJdbcUrl,
            @Value("${resourceops.provisioning.database.admin-username:}") String adminUsername,
            @Value("${resourceops.provisioning.database.admin-password:}") String adminPassword
    ) {
        this.dataSource = dataSource;
        this.adminJdbcUrl = adminJdbcUrl;
        this.adminUsername = adminUsername;
        this.adminPassword = adminPassword;
    }

    @Override
    public ResourceType getType() {
        return ResourceType.DATABASE_SCHEMA;
    }

    @Override
    public ProvisionResult provision(ResourceRequest request, String idempotencyKey) {
        String schema = quoteIdentifier(request.getResourceName());
        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            statement.execute("CREATE SCHEMA IF NOT EXISTS " + schema);
            statement.execute("COMMENT ON SCHEMA " + schema + " IS 'Managed by ResourceOps request " + request.getId() + "'");
            return ProvisionResult.of(databaseEndpoint(request.getResourceName()));
        } catch (SQLException ex) {
            throw new IllegalStateException("Database schema provisioning failed", ex);
        }
    }

    @Override
    public ProvisionResult deprovision(ResourceInstance resource, String idempotencyKey) {
        try (Connection connection = connection(); Statement statement = connection.createStatement()) {
            statement.execute("DROP SCHEMA IF EXISTS " + quoteIdentifier(resource.getResourceName()) + " CASCADE");
            return ProvisionResult.of(resource.getEndpoint());
        } catch (SQLException ex) {
            throw new IllegalStateException("Database schema deprovisioning failed", ex);
        }
    }

    private Connection connection() throws SQLException {
        if (adminJdbcUrl == null || adminJdbcUrl.isBlank()) {
            return dataSource.getConnection();
        }
        return DriverManager.getConnection(adminJdbcUrl, adminUsername, adminPassword);
    }

    private String quoteIdentifier(String identifier) {
        return "\"" + identifier.replace("\"", "\"\"") + "\"";
    }

    private String databaseEndpoint(String schemaName) {
        if (adminJdbcUrl == null || adminJdbcUrl.isBlank()) {
            return "jdbc:managed-database?schema=" + schemaName;
        }
        return adminJdbcUrl + "?schema=" + schemaName;
    }
}
